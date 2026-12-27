package com.javablocks.desktop;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.javablocks.core.node.Node;
import com.javablocks.editor.EditorModel;
import com.javablocks.editor.StudioApplication;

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
        super.create();
        if (toastHost != null) toastHost.dismissAll();
        log("JavaBlocks Studio UI journey starting (theme=" + themeKey + ")");
    }

    @Override
    public void render() {
        if (finished) return;
        super.render();
        if (finished) return;
        frame++;
        if (frame < nextFrame) return;
        nextFrame = frame + 1;
        tick();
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
}
