package com.javablocks.desktop;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.javablocks.core.node.Node;
import com.javablocks.editor.EditorModel;
import com.javablocks.editor.ModelSceneInstaller;
import com.javablocks.editor.StudioApplication;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.opencode.AiStreamEvent;
import com.javablocks.modelcreator.opencode.OpenCodeClient;
import com.javablocks.modelcreator.opencode.OpenCodeOptions;
import com.javablocks.modelcreator.opencode.OpenCodeResult;
import com.javablocks.modelcreator.workspace.ModelBuild;
import com.javablocks.modelcreator.workspace.ModelWorkspace;

/**
 * Scripted end-to-end UI journey for JavaBlocks Studio. Runs the real application under a display
 * (for example {@code xvfb-run -a ./gradlew :client-desktop:uiJourney}) and drives it through real
 * Scene2D mouse/key events: tree selection and keyboard navigation, collapse/expand chevrons,
 * command palette typing/execution, material chips + Apply, collapsible inspector cards, runtime
 * light/dark theme switching, console input, play/pause/stop and the AI window. Every step is
 * asserted and key states are captured as screenshots for visual inspection.
 */
public final class StudioUiJourney extends StudioApplication {
    private final String outDir;
    private final List<String> lines = new ArrayList<>();
    private int failures;
    private int frame;
    private int step;
    private int nextFrame;
    private boolean finished;
    private Path workspaceRoot;
    private BooleanSupplier waitCondition;
    private int waitDeadlineFrame;

    private StudioUiJourney() {
        this.outDir = System.getProperty("javablocks.ui.journey.out", "/tmp/opencode/ui_journey");
    }

    public static void main(String[] args) {
        new File(System.getProperty("javablocks.ui.journey.out", "/tmp/opencode/ui_journey")).mkdirs();
        StudioUiJourney journey = new StudioUiJourney();
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("JavaBlocks Studio - UI Journey");
        config.setWindowedMode(1440, 900);
        config.setResizable(false);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.disableAudio(true);
        config.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3);
        new Lwjgl3Application(journey, config);
        System.exit(journey.failures == 0 ? 0 : 1);
    }

    @Override
    public void create() {
        prepareModelWorkspace();
        super.create();
        if (toastHost != null) toastHost.dismissAll();
        log("JavaBlocks Studio UI journey starting (theme=" + themeKey + ", models=" + workspaceRoot + ")");
    }

    /** Creates a clean model workspace with one pre-exported bundle to verify startup asset registration. */
    private void prepareModelWorkspace() {
        workspaceRoot = Path.of(outDir, "workspace").toAbsolutePath().normalize();
        try {
            if (Files.exists(workspaceRoot)) {
                try (Stream<Path> walk = Files.walk(workspaceRoot)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (Exception ignored) {
                        }
                    });
                }
            }
            Files.createDirectories(workspaceRoot);
            ModelWorkspace workspace = new ModelWorkspace(workspaceRoot);
            ModelRecipe starter = StarterRecipes.starter("Starter Beacon");
            workspace.saveRecipe("starter-beacon", starter);
            ModelBuild build = workspace.buildRecipe("starter-beacon", starter);
            workspace.exportBuild(build);
        } catch (Exception e) {
            throw new IllegalStateException("Could not prepare model workspace", e);
        }
        System.setProperty("javablocks.modelWorkspace", workspaceRoot.toString());
    }

    @Override
    protected OpenCodeClient createModelCreatorClient(OpenCodeOptions options) {
        return new FakeStreamingModelClient(workspaceRoot);
    }

    @Override
    public void render() {
        if (finished) return;
        super.render();
        if (finished) return;
        frame++;
        if (waitCondition != null) {
            boolean met = false;
            try {
                met = waitCondition.getAsBoolean();
            } catch (RuntimeException ignored) {
            }
            if (!met && frame < waitDeadlineFrame) return;
            waitCondition = null;
            nextFrame = frame + 1;
        }
        if (frame < nextFrame) return;
        nextFrame = frame + 1;
        tick();
    }

    private void waitUntil(BooleanSupplier condition, int timeoutFrames) {
        waitCondition = condition;
        waitDeadlineFrame = frame + timeoutFrames;
    }

    private void tick() {
        try {
            switch (step++) {
                case 0 -> {
                    check(model.stats().nodes() == 10, "initial scene has 10 nodes");
                    check(themeKey.equals("dark") && theme.dark, "default theme is Studio Dark");
                    check(treeView.visibleRowCount() == 10, "scene tree renders 10 visible rows");
                    check(model.mode() == EditorModel.Mode.EDIT, "starts in edit mode");
                    check(statusBar != null, "status bar exists");
                    check(!nodeSection.isExpanded() && transformSection.isExpanded() && appearanceSection.isExpanded(),
                            "inspector cards use the compact default expansion");
                    float zoomBefore = orbitDistance;
                    scrollOverViewport(1f);
                    check(orbitDistance > zoomBefore, "mouse wheel scroll zooms the viewport camera out (" + zoomBefore + " -> " + orbitDistance + ")");
                    scrollOverViewport(-1f);
                    check(Math.abs(orbitDistance - zoomBefore) < 0.01f, "mouse wheel scroll back zooms the viewport camera in (" + orbitDistance + ")");
                    float zoomBeforeInspector = orbitDistance;
                    stage.mouseMoved(Gdx.graphics.getWidth() - 60, 320);
                    stage.scrolled(0f, -1f);
                    check(Math.abs(orbitDistance - zoomBeforeInspector) < 0.001f,
                            "scrolling over the inspector does not zoom the viewport camera");
                    clickTreeRow(model.findNodeByName("GoldOrb"), 120f);
                    wait(2);
                }
                case 1 -> {
                    check("GoldOrb".equals(selectedName()), "clicking a tree row selects GoldOrb (got " + selectedName() + ")");
                    check("GoldOrb".equals(selectionLabel.getText().toString()), "inspector header shows GoldOrb");
                    check("0".equals(pxField.getText()) && "2".equals(pyField.getText()), "inspector position fields populated for GoldOrb");
                    stage.keyDown(Input.Keys.DOWN);
                    wait(2);
                }
                case 2 -> {
                    check("Pedestal".equals(selectedName()), "Down arrow moves tree selection to Pedestal (got " + selectedName() + ")");
                    stage.keyDown(Input.Keys.UP);
                    wait(2);
                }
                case 3 -> {
                    check("GoldOrb".equals(selectedName()), "Up arrow returns tree selection to GoldOrb");
                    clickTreeRow(model.findNodeByName("Environment"), 18f); // collapse chevron
                    wait(2);
                }
                case 4 -> {
                    check(treeView.visibleRowCount() == 2, "collapsing Environment hides its children (rows=" + treeView.visibleRowCount() + ")");
                    capture("journey_01_tree_collapsed");
                    clickTreeRow(model.findNodeByName("Environment"), 18f); // expand again
                    wait(2);
                }
                case 5 -> {
                    check(treeView.visibleRowCount() == 10, "expanding Environment restores all rows");
                    clickActor(paletteButton);
                    wait(2);
                }
                case 6 -> {
                    check(commandPalette.isOpen() && paletteOverlay.isOpen(), "command palette opens from the toolbar");
                    check(stage.getKeyboardFocus() == paletteOverlay.searchField(), "palette search field receives keyboard focus");
                    stage.mouseMoved(100, 500); // move off the toolbar so the hover tooltip hides
                    typeText("add cube");
                    wait(2);
                }
                case 7 -> {
                    check("add-cube".equals(commandPalette.selected() == null ? null : commandPalette.selected().id()),
                            "typing 'add cube' ranks Add Cube first (got " + (commandPalette.selected() == null ? null : commandPalette.selected().id()) + ")");
                    check(commandPalette.filtered().size() == 1, "filter narrows palette to one command");
                    capture("journey_02_palette_filtered");
                    stage.keyDown(Input.Keys.ENTER);
                    wait(3);
                }
                case 8 -> {
                    check(model.findNodeByName("Cube") != null, "Enter executes Add Cube command");
                    check(!paletteOverlay.isOpen(), "palette closes after running the command");
                    check("Cube".equals(selectedName()), "new Cube becomes the selected node");
                    check(model.stats().nodes() == 11 && treeView.visibleRowCount() == 11, "tree refreshes with the new Cube (nodes=" + model.stats().nodes() + ", rows=" + treeView.visibleRowCount() + ")");
                    check("Cube".equals(selectionLabel.getText().toString()), "inspector switches to the new Cube");
                    check(toastHost.visibleCardCount() >= 1, "command shows a confirmation toast");
                    capture("journey_03_cube_added");
                    clickActor(undoButton);
                    wait(3);
                }
                case 9 -> {
                    check(model.findNodeByName("Cube") == null, "toolbar Undo removes the added Cube");
                    check(model.stats().nodes() == 10 && treeView.visibleRowCount() == 10, "undo refreshes tree back to 10 nodes");
                    clickTreeRow(model.findNodeByName("GoldOrb"), 120f);
                    wait(2);
                }
                case 10 -> {
                    check("GoldOrb".equals(selectedName()), "GoldOrb selected for material editing");
                    MaterialChip brushed = materialChips.stream().filter(c -> c.id().equals("brushed_steel")).findFirst().orElse(null);
                    check(brushed != null, "Brushed Steel material chip exists");
                    if (brushed != null) clickActor(brushed.button());
                    wait(2);
                }
                case 11 -> {
                    check("brushed_steel".equals(materialField.getText()), "clicking Brushed Steel chip fills material field (got " + materialField.getText() + ")");
                    check(materialChips.stream().anyMatch(c -> c.id().equals("brushed_steel") && c.button().isChecked()), "Brushed Steel chip shows checked state");
                    check("gold".equals(model.findNodeByName("GoldOrb").getString("material", "")), "chip does not apply until Apply Changes is clicked");
                    capture("journey_04_chip_selected");
                    clickActor(applyButton);
                    wait(3);
                }
                case 12 -> {
                    check("brushed_steel".equals(model.findNodeByName("GoldOrb").getString("material", "")), "Apply Changes applies the material to the model");
                    check(toastHost.visibleCardCount() >= 1 && statusBar.message().startsWith("Applied changes"), "apply reports status and toast");
                    check(!nodeSection.isExpanded(), "Node section stays compact while editing materials");
                    capture("journey_05_applied");
                    clickActor(nodeSection.header());
                    wait(2);
                }
                case 13 -> {
                    check(nodeSection.isExpanded(), "clicking the Node section header expands it");
                    check("GoldOrb".equals(nameField.getText()) && !nameField.isDisabled(), "expanded Node card exposes editable name field");
                    capture("journey_06_node_expanded");
                    clickActor(nodeSection.header());
                    wait(2);
                }
                case 14 -> {
                    check(!nodeSection.isExpanded(), "clicking the header again collapses the Node section");
                    clickActor(themeButton);
                    wait(4);
                }
                case 15 -> {
                    check("light".equals(themeKey) && !theme.dark, "theme button switches Studio to light mode at runtime");
                    check("GoldOrb".equals(selectedName()), "selection survives the runtime theme rebuild");
                    check("brushed_steel".equals(model.findNodeByName("GoldOrb").getString("material", "")), "edited material survives theme rebuild");
                    check(treeView.visibleRowCount() == 10, "scene tree rebuilt with all rows in light theme");
                    check(toastHost.visibleCardCount() >= 1, "theme switch shows a toast");
                    capture("journey_07_light_theme");
                    clickActor(themeButton);
                    wait(4);
                }
                case 16 -> {
                    check("dark".equals(themeKey) && theme.dark, "theme button switches back to dark mode");
                    clickActor(consoleInput);
                    wait(1);
                }
                case 17 -> {
                    check(stage.getKeyboardFocus() == consoleInput, "clicking console input focuses it");
                    typeText("spawn Crate cube gold");
                    stage.keyTyped('\r');
                    wait(3);
                }
                case 18 -> {
                    check(model.findNodeByName("Crate") != null, "console command 'spawn Crate cube gold' creates Crate");
                    check("Crate".equals(selectedName()), "console-spawned Crate is selected");
                    capture("journey_08_console");
                    clickActor(playButton);
                    wait(4);
                }
                case 19 -> {
                    check(model.mode() == EditorModel.Mode.PLAY, "Play button enters PLAY mode");
                    check(playButton.isDisabled() && !pauseButton.isDisabled() && !stopButton.isDisabled(), "playback buttons reflect PLAY state");
                    capture("journey_09_playing");
                    clickActor(pauseButton);
                    wait(3);
                }
                case 20 -> {
                    check(model.mode() == EditorModel.Mode.PAUSED, "Pause button pauses play mode");
                    clickActor(stopButton);
                    wait(3);
                }
                case 21 -> {
                    check(model.mode() == EditorModel.Mode.EDIT, "Stop button returns to EDIT mode");
                    check(!playButton.isDisabled() && pauseButton.isDisabled(), "playback buttons return to edit state");
                    clickActor(aiButton);
                    wait(3);
                }
                case 22 -> {
                    check(aiWindow.isVisible(), "AI Help button opens the AI Game Builder window");
                    check(stage.getKeyboardFocus() == aiPromptField, "AI prompt field receives focus");
                    typeText("Make the orb spin");
                    wait(2);
                }
                case 23 -> {
                    check("Make the orb spin".equals(aiPromptField.getText()), "typing fills the AI prompt field");
                    check(!aiPromptPlaceholder.isVisible(), "AI prompt placeholder hides once text is entered");
                    capture("journey_10_ai_window");
                    stage.keyDown(Input.Keys.ESCAPE);
                    wait(2);
                }
                case 24 -> {
                    check(!aiWindow.isVisible(), "Escape closes the AI window");
                    check(helpDialog == null, "no dialog left open");
                    capture("journey_11_final_dark");
                    check(handleShortcut(Input.Keys.F1, false, false), "F1 shortcut is handled");
                    wait(2);
                }
                case 25 -> {
                    check(helpDialog != null && helpDialog.getParent() != null, "F1 opens the modal shortcut dialog");
                    capture("journey_12_help_dialog");
                    stage.keyDown(Input.Keys.ESCAPE);
                    wait(2);
                }
                case 26 -> {
                    check(helpDialog == null, "Escape closes the shortcut dialog");
                    check(model.findNodeByName("Crate") != null, "Crate exists before shortcut undo");
                    check(handleShortcut(Input.Keys.Z, true, false), "Ctrl+Z shortcut is handled");
                    wait(3);
                }
                case 27 -> {
                    check(model.findNodeByName("Crate") == null, "Ctrl+Z undoes the console spawn");
                    check(handleShortcut(Input.Keys.Y, true, false), "Ctrl+Y shortcut is handled");
                    wait(3);
                }
                case 28 -> {
                    check(model.findNodeByName("Crate") != null, "Ctrl+Y restores the Crate node");
                    check(handleShortcut(Input.Keys.K, true, false) && paletteOverlay.isOpen(), "Ctrl+K opens the command palette");
                    wait(1);
                    check(handleShortcut(Input.Keys.K, true, false) && !paletteOverlay.isOpen(), "Ctrl+K toggles the palette closed");
                    check(handleShortcut(Input.Keys.S, true, false), "Ctrl+S shortcut is handled");
                    wait(3);
                }
                case 29 -> {
                    check(model.getSceneFile() != null && model.getSceneFile().toFile().exists(), "Ctrl+S saves the scene to disk");
                    check(handleShortcut(Input.Keys.N, true, false), "Ctrl+N shortcut is handled");
                    wait(3);
                }
                case 30 -> {
                    check("Scene".equals(model.getSceneName()) && model.stats().nodes() == 1, "Ctrl+N creates a new empty scene");
                    capture("journey_13_new_scene");
                    // Pre-exported model bundle in the workspace must have been registered at Studio startup.
                    List<ModelSceneInstaller.ModelBundle> preloaded = ModelSceneInstaller.loadExportedBundles(modelWorkspace.exportsDir());
                    check(preloaded.size() == 1, "pre-exported starter bundle is present in the workspace exports");
                    boolean preRegistered = !preloaded.isEmpty() && preloaded.stream()
                            .flatMap(bundle -> bundle.groups().stream())
                            .allMatch(group -> renderer.meshes().has(group.meshId()));
                    check(preRegistered, "startup registered exported starter model meshes in the renderer");
                    check(modelPanel != null && !modelPanel.isOpen(), "Model AI window starts hidden");
                    clickActor(modelAiButton);
                    wait(2);
                }
                case 31 -> {
                    check(modelPanel != null && modelPanel.isOpen(), "toolbar Model AI button opens the AI Model Creator window");
                    check(modelPanel.libraryEntryCount() == 1, "model library lists the pre-exported starter model (count=" + (modelPanel == null ? -1 : modelPanel.libraryEntryCount()) + ")");
                    check(modelPanel.logText().contains("OpenCode CLI ready"), "Model AI log reports OpenCode readiness");
                    check(modelPanel.logLineCount() >= 1, "activity log is populated before the first run");
                    clickActor(modelPanel.promptArea());
                    wait(1);
                }
                case 32 -> {
                    check(stage.getKeyboardFocus() == modelPanel.promptArea(), "clicking the prompt focuses the prompt editor");
                    typeText("arcane lantern hero prop");
                    wait(2);
                    check("arcane lantern hero prop".equals(modelPanel.promptArea().getText()), "typing fills the model prompt");
                    clickActor(modelPanel.generateButton());
                    wait(1);
                }
                case 33 -> {
                    check(modelPanel.isGenerating(), "Generate starts an AI model generation run");
                    check(modelPanel.generateButton().isDisabled() && modelPanel.promptArea().isDisabled(), "controls lock while generating");
                    check(!modelPanel.cancelButton().isDisabled() && modelPanel.cancelButton().isVisible(), "Cancel button is enabled while generating");
                    check(modelPanel.runningHost().getChildren().size > 0, "RUNNING pill is shown in the activity header");
                    check(modelRunChip != null && modelRunChip.isVisible(), "viewport MODEL AI running chip becomes visible");
                    check(statusBar.message().startsWith("Model AI:"), "status bar shows Model AI progress: " + statusBar.message());
                    waitUntil(() -> modelPanel.logText().contains("Drafting the Arcane Lantern ")
                            && modelPanel.logText().contains("Still waiting for OpenCode... 20s elapsed")
                            && modelPanel.isGenerating(), 900);
                }
                case 34 -> {
                    check(modelPanel.isGenerating(), "generation is still running while the streamed text is inspected");
                    check(modelPanel.logText().contains("AI step started"), "step_start event is logged live");
                    check(modelPanel.logText().contains("Drafting "), "first streamed AI text chunk is logged live");
                    check(modelPanel.logText().contains("Drafting the Arcane Lantern "), "streamed text delta updates the same log line");
                    check(modelPanel.logText().contains("Still waiting for OpenCode... 20s elapsed"), "heartbeat row updates while the model is quiet");
                    check(!modelPanel.logText().contains("Still waiting for OpenCode... 10s elapsed"), "heartbeat updates in place instead of appending duplicates");
                    check(modelPanel.progressValue() > 0.05f, "progress bar advances during generation (" + modelPanel.progressValue() + ")");
                    check(modelPanel.statusSpinner().isVisible(), "running spinner is visible in the status card");
                    check(modelRunChip.isVisible() && modelRunLabel.getText().toString().contains("MODEL AI"), "viewport chip shows running activity: " + modelRunLabel.getText());
                    check(modelPanel.statusLabel().getText().toString().toLowerCase().contains("designing")
                            || modelPanel.statusLabel().getText().toString().toLowerCase().contains("validating")
                            || modelPanel.statusLabel().getText().toString().toLowerCase().contains("refining")
                            || modelPanel.statusLabel().getText().toString().toLowerCase().contains("pass"),
                            "phase status label is shown: " + modelPanel.statusLabel().getText());
                    capture("journey_14_model_streaming");
                    waitUntil(() -> !modelPanel.isGenerating(), 900);
                }
                case 35 -> {
                    check(!modelPanel.isGenerating(), "model generation finished after both passes");
                    String modelLog = modelPanel.logText();
                    check(modelLog.contains("Art-director review: adding layered gold filigree"), "refine-pass AI text was streamed into the log");
                    check(modelLog.contains("Tool write [completed]"), "tool_use activity is logged");
                    check(modelLog.contains("Step finished (stop)  |  tokens in 120, out 45, reasoning 30"), "draft step tokens/cost are logged");
                    check(modelLog.contains("(run total $0.0330)"), "token/cost totals aggregate across both passes");
                    check(modelLog.contains("Quality report (draft):"), "draft quality report is logged");
                    check(modelLog.contains("Quality report (final):"), "final quality report is logged");
                    check(modelLog.contains("MODEL READY: Arcane Lantern"), "model-ready milestone is logged");
                    check(modelLog.contains("Exported JavaBlocks bundle to"), "bundle export is logged");
                    check(modelLog.contains("Added 'Arcane Lantern' to the Studio scene"), "automatic scene insertion is logged");
                    Node generated = model.findNodeByName("Arcane Lantern");
                    check(generated != null, "generated model root node was added to the edited scene");
                    check("Arcane Lantern".equals(selectedName()), "inserted model root is selected");
                    check(generated != null && generated.getChildCount() > 0, "generated model has material-group child meshes");
                    check(generated != null && "modelcreator".equals(generated.getString("modelSource", "")), "generated model root carries modelcreator provenance");
                    boolean childMeshesRegistered = generated != null;
                    if (generated != null) {
                        for (int i = 0; i < generated.getChildCount(); i++) {
                            Node child = generated.getChild(i);
                            String meshId = child.getString("mesh", "");
                            if (meshId.isEmpty() || !renderer.meshes().has(meshId)) {
                                childMeshesRegistered = false;
                                break;
                            }
                        }
                    }
                    check(childMeshesRegistered, "every generated material mesh group is registered in the renderer");
                    check(generated != null && renderer.meshes().has("arcane-lantern__glow"), "expected generated mesh id arcane-lantern__glow exists");
                    Path exportDir = workspaceRoot.resolve("exports/arcane-lantern");
                    check(Files.isRegularFile(exportDir.resolve("arcane-lantern.obj")), "exported OBJ exists");
                    check(Files.isRegularFile(exportDir.resolve("arcane-lantern.mtl")), "exported MTL exists");
                    check(Files.isRegularFile(exportDir.resolve("arcane-lantern.jbmodel.json")), "exported .jbmodel.json exists");
                    check(Files.isRegularFile(exportDir.resolve("arcane-lantern.jbs")), "exported .jbs preview exists");
                    check(Files.isRegularFile(workspaceRoot.resolve("models/arcane-lantern.model.json")), "generated recipe saved under its final slug");
                    check(!Files.exists(workspaceRoot.resolve("models/arcane-lantern-hero-prop.model.json")), "temporary prompt-slug recipe was cleaned up after auto-rename");
                    check(modelPanel.libraryEntryCount() == 2, "library refreshed with starter + generated model (count=" + modelPanel.libraryEntryCount() + ")");
                    check(modelPanel.qualityText().contains("Quality score:"), "quality report panel is populated");
                    check(modelPanel.selectedSlug() != null && modelPanel.selectedSlug().equals("arcane-lantern"), "generated model selected in library");
                    check(!modelRunChip.isVisible(), "viewport running chip hides after completion");
                    check(!modelPanel.generateButton().isDisabled() && !modelPanel.promptArea().isDisabled(), "controls re-enable after completion");
                    check(modelPanel.cancelButton().isDisabled(), "Cancel button disables after completion");
                    check(modelPanel.statusLabel().getText().toString().startsWith("Done -"), "status card shows completion: " + modelPanel.statusLabel().getText());
                    check(toastHost.visibleCardCount() >= 1, "completion toast is shown");
                    capture("journey_15_model_done");
                    modelPanel.close();
                    wait(2);
                }
                case 36 -> {
                    check(!modelPanel.isOpen(), "Model AI window closes cleanly");
                    check("Arcane Lantern".equals(selectedName()), "generated model remains selected after closing the panel");
                    check(treeView.visibleRowCount() >= 1 + 1 + 2, "scene tree expanded the generated model path (rows=" + treeView.visibleRowCount() + ")");
                    capture("journey_16_model_in_scene");
                    finish();
                }
                default -> finish();
            }
        } catch (Throwable error) {
            failures++;
            log("FAIL exception in step " + (step - 1) + ": " + error);
            error.printStackTrace();
            finish();
        }
    }

    private String selectedName() {
        Node selected = model.getSelectedNode();
        return selected == null ? null : selected.getName();
    }

    private void scrollOverViewport(float amountY) {
        com.badlogic.gdx.math.Vector2 point = viewportHole.localToStageCoordinates(
                new com.badlogic.gdx.math.Vector2(viewportHole.getWidth() * 0.5f, viewportHole.getHeight() * 0.5f));
        stage.mouseMoved(Math.round(point.x), Math.round(Gdx.graphics.getHeight() - point.y));
        stage.scrolled(0f, amountY);
    }

    private void click(int x, int y) {
        stage.mouseMoved(x, y);
        stage.touchDown(x, y, 0, Input.Buttons.LEFT);
        stage.touchUp(x, y, 0, Input.Buttons.LEFT);
    }

    private void clickActor(com.badlogic.gdx.scenes.scene2d.Actor actor) {
        clickActor(actor, actor.getWidth() * 0.5f, actor.getHeight() * 0.5f);
    }

    private void clickActor(com.badlogic.gdx.scenes.scene2d.Actor actor, float localX, float localY) {
        if (actor == null) {
            check(false, "click target actor is missing");
            return;
        }
        com.badlogic.gdx.math.Vector2 point = actor.localToStageCoordinates(
                new com.badlogic.gdx.math.Vector2(localX, localY));
        click(Math.round(point.x), Math.round(Gdx.graphics.getHeight() - point.y));
    }

    private void clickTreeRow(Node node, float localX) {
        int index = -1;
        for (int i = 0; i < treeView.visibleRowCount(); i++) {
            com.javablocks.ui.UiTreeModel.Row row = treeView.row(i);
            if (row != null && row.entry().key() == node) {
                index = i;
                break;
            }
        }
        check(index >= 0, "visible tree row exists for " + (node == null ? "null" : node.getName()));
        com.badlogic.gdx.scenes.scene2d.ui.Table rowActor = index >= 0 ? treeView.rowActor(index) : null;
        if (rowActor != null) clickActor(rowActor, localX, rowActor.getHeight() * 0.5f);
    }

    private void typeText(String text) {
        for (int i = 0; i < text.length(); i++) stage.keyTyped(text.charAt(i));
    }

    private void wait(int frames) {
        nextFrame = frame + 1 + frames;
    }

    private void capture(String name) {
        captureScreenshot(outDir + "/" + name + ".png");
    }

    private void check(boolean condition, String message) {
        if (condition) log("PASS " + message);
        else {
            failures++;
            log("FAIL " + message);
        }
    }

    private void log(String line) {
        lines.add(line);
        System.out.println("[UI-JOURNEY] " + line);
    }

    private void finish() {
        if (finished) return;
        finished = true;
        log(failures == 0 ? "UI journey PASSED" : "UI journey FAILED with " + failures + " failure(s)");
        try (PrintWriter writer = new PrintWriter(new File(outDir, "journey-report.txt"))) {
            for (String line : lines) writer.println(line);
        } catch (Exception ignored) {
        }
        Gdx.app.exit();
    }

    /**
     * In-process fake OpenCode client for the AI Model Creator journey. It streams incremental AI
     * text snapshots, a tool_use event and token/cost step metadata over several seconds while
     * writing a draft recipe and then a richer refined recipe to the requested target path, so the
     * journey can observe live log updates and running indicators mid-generation.
     */
    static final class FakeStreamingModelClient implements OpenCodeClient {
        private final Path workspaceRoot;
        private final Pattern targetPattern;
        private int pass;
        private String session = "";

        FakeStreamingModelClient(Path workspaceRoot) {
            this.workspaceRoot = workspaceRoot;
            this.targetPattern = Pattern.compile("(" + Pattern.quote(workspaceRoot.toString()) + "[^\\s]+\\.model\\.json)");
        }

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public void resetSession() {
            session = "";
        }

        @Override
        public String sessionId() {
            return session;
        }

        @Override
        public OpenCodeResult ask(String prompt) throws IOException, InterruptedException {
            return ask(prompt, null);
        }

        @Override
        public OpenCodeResult ask(String prompt, Consumer<AiStreamEvent> listener) throws IOException, InterruptedException {
            Consumer<AiStreamEvent> sink = listener == null ? event -> { } : listener;
            pass++;
            session = "ses_fake_model_ui";
            long start = System.nanoTime();
            Path target = extractTarget(prompt);
            sink.accept(AiStreamEvent.stepStart(session));
            if (pass == 1) {
                Thread.sleep(250);
                sink.accept(AiStreamEvent.text(AiStreamEvent.Type.TEXT, "draft-1", "Drafting ", "Drafting ", session));
                Thread.sleep(700);
                sink.accept(AiStreamEvent.text(AiStreamEvent.Type.TEXT_DELTA, "draft-1",
                        "Drafting the Arcane Lantern ", "the Arcane Lantern ", session));
                // Hold the partial stream long enough for the journey to inspect the live log and capture a screenshot.
                Thread.sleep(700);
                sink.accept(AiStreamEvent.heartbeat("Still waiting for OpenCode... 10s elapsed (no new output for 10s; the model is still working)", session));
                Thread.sleep(1200);
                sink.accept(AiStreamEvent.heartbeat("Still waiting for OpenCode... 20s elapsed (no new output for 20s; the model is still working)", session));
                Thread.sleep(1200);
                writeRecipe(target, draftRecipe());
                sink.accept(AiStreamEvent.text(AiStreamEvent.Type.TEXT_DELTA, "draft-1",
                        "Drafting the Arcane Lantern hero prop with layered runes and a glowing core.",
                        "hero prop with layered runes and a glowing core.", session));
                sink.accept(AiStreamEvent.tool("tool-1", "write", "completed", "write - " + target, session));
                sink.accept(AiStreamEvent.stepFinish(session, "stop", 120, 45, 30, 0.012));
                return new OpenCodeResult(true,
                        "Drafting the Arcane Lantern hero prop with layered runes and a glowing core.",
                        "fake-draft", session, null, elapsedMs(start), 0.012, 0);
            }
            Thread.sleep(400);
            sink.accept(AiStreamEvent.text(AiStreamEvent.Type.TEXT, "refine-1", "Art-director review: ",
                    "Art-director review: ", session));
            Thread.sleep(1500);
            sink.accept(AiStreamEvent.text(AiStreamEvent.Type.TEXT_DELTA, "refine-1",
                    "Art-director review: adding layered gold filigree, brighter crystal glow and extra trim.",
                    "adding layered gold filigree, brighter crystal glow and extra trim.", session));
            writeRecipe(target, StarterRecipes.showcase("Arcane Lantern"));
            sink.accept(AiStreamEvent.tool("tool-2", "write", "completed", "write - " + target, session));
            sink.accept(AiStreamEvent.stepFinish(session, "stop", 240, 60, 20, 0.021));
            return new OpenCodeResult(true,
                    "Art-director review: adding layered gold filigree, brighter crystal glow and extra trim.",
                    "fake-refine", session, null, elapsedMs(start), 0.021, 0);
        }

        private ModelRecipe draftRecipe() {
            return new ModelRecipe("Arcane Lantern", "Draft lantern with base and glowing core.", java.util.Map.of(),
                    List.of(
                            Part.of("base", new Shape.Cylinder(0.35f, 0.42f, 0.18f, 24), "gold").at(0f, 0.09f, 0f),
                            Part.of("core", new Shape.Sphere(0.22f, 16, 24), "neon_cyan").at(0f, 0.55f, 0f)));
        }

        private Path extractTarget(String prompt) {
            Matcher matcher = targetPattern.matcher(prompt);
            if (matcher.find()) return Path.of(matcher.group(1));
            throw new IllegalStateException("Could not find target recipe path in prompt");
        }

        private static void writeRecipe(Path target, ModelRecipe recipe) throws IOException {
            Files.createDirectories(target.getParent());
            Files.writeString(target, ModelRecipeJson.writePretty(recipe), StandardCharsets.UTF_8);
        }

        private static long elapsedMs(long startNanos) {
            return (System.nanoTime() - startNanos) / 1_000_000L;
        }
    }
}
