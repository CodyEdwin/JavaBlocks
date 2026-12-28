package com.javablocks.editor;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.ImageTextButton;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.javablocks.core.input.ControllerManager;
import com.javablocks.core.input.Gamepad;
import com.javablocks.core.input.InputBinding;
import com.javablocks.core.input.InputManager;
import com.javablocks.core.input.InputMap;
import com.javablocks.core.node.Node;
import com.javablocks.core.render.LibGdxSceneRenderer;
import com.javablocks.core.render.LightingEnvironment;
import com.javablocks.core.render.MaterialLibrary;
import com.javablocks.core.render.PbrMaterial;
import com.javablocks.core.render.QualitySettings;
import com.javablocks.core.render.QualityTier;
import com.javablocks.core.scene.NodeRegistry;
import com.javablocks.editor.input.Lwjgl3GamepadBackend;
import com.javablocks.modelcreator.javablocks.ExportResult;
import com.javablocks.modelcreator.opencode.ModelGenerationResult;
import com.javablocks.modelcreator.workspace.ModelBuild;
import com.javablocks.modelcreator.workspace.ModelWorkspace;
import com.javablocks.opencode.OpenCodeCliClient;
import com.javablocks.opencode.OpenCodeClient;
import com.javablocks.opencode.OpenCodeOptions;
import com.javablocks.opencode.OpenCodePromptBuilder;
import com.javablocks.opencode.OpenCodeResult;
import com.javablocks.ui.UiCollapsibleSection;
import com.javablocks.ui.UiCommandPalette;
import com.javablocks.ui.UiCommandPaletteOverlay;
import com.javablocks.ui.UiComponents;
import com.javablocks.ui.UiDialogs;
import com.javablocks.ui.UiSkinBuilder;
import com.javablocks.ui.UiStatusBar;
import com.javablocks.ui.UiTheme;
import com.javablocks.ui.UiToastHost;
import com.javablocks.ui.UiToastQueue;
import com.javablocks.ui.UiTreeModel;
import com.javablocks.ui.UiTreeView;

/**
 * JavaBlocks Studio desktop editor rebuilt on the in-house {@code ui} module. The live 3D preview
 * renders behind a dark-by-default design-system skin (light and high-contrast themes are available
 * from {@link UiTheme}), with a branded toolbar, searchable icon scene tree, collapsible inspector
 * cards with material chips, coloured console, status bar, toast notifications, command palette and
 * themed AI assistant window. All editing behaviour still delegates to {@link EditorModel}.
 */
public class StudioApplication extends ApplicationAdapter {
    protected static final String[][] MATERIAL_PRESETS = {
            {"gold", "Gold"},
            {"brushed_steel", "Brushed Steel"},
            {"cobalt_plastic", "Cobalt Plastic"},
            {"concrete", "Concrete"},
            {"neon_cyan", "Neon Cyan"},
            {"neon_magenta", "Neon Magenta"},
            {"glass", "Glass"},
            {"rubber_dark", "Dark Rubber"}
    };

    protected record MaterialChip(String id, String label, TextButton button) {
    }

    // ---- Model, skin and layout -----------------------------------------------------------------
    protected EditorModel model;
    protected Stage stage;
    protected Skin skin;
    protected BitmapFont font;
    protected UiTheme theme;
    protected String themeKey = "dark";
    protected Table root;

    // Toolbar controls
    protected Label sceneTitle;
    protected ImageTextButton playButton;
    protected ImageTextButton pauseButton;
    protected ImageTextButton stopButton;
    protected ImageButton undoButton;
    protected ImageButton redoButton;
    protected ImageTextButton aiButton;
    protected ImageTextButton modelAiButton;
    protected ImageButton themeButton;
    protected ImageButton paletteButton;
    protected ImageButton helpButton;

    // Scene tree
    protected UiTreeModel treeModel;
    protected UiTreeView treeView;
    protected Label treeCountLabel;
    protected final Map<Node, UiTreeModel.Entry> treeEntries = new IdentityHashMap<>();
    private Map<Node, Boolean> restoredTreeExpansion;

    // Viewport
    protected Table viewportHole;
    protected Table viewportOverlay;
    protected Table viewportModeHost;
    protected Table modelRunChip;
    protected Label modelRunLabel;

    // AI Model Creator
    protected ModelWorkspace modelWorkspace;
    protected ModelCreatorPanel modelPanel;
    private String lastModelRunChipText = "";
    private String lastModelRunPhase = "";
    private int lastModelRunSecond = -1;
    private boolean lastModelRunVisible;

    // Inspector
    protected Label selectionLabel;
    protected Label selectedMetaLabel;
    protected Label statsLabel;
    protected TextField nameField, pxField, pyField, pzField, rotYField, sxField, syField, szField, materialField;
    protected CheckBox visibleBox;
    protected ImageTextButton applyButton;
    protected ImageButton revertButton;
    protected UiCollapsibleSection nodeSection, transformSection, appearanceSection, detailsSection;
    protected Table materialChipsTable;
    protected final List<MaterialChip> materialChips = new ArrayList<>();

    // Console
    protected Table consoleLines;
    protected ScrollPane consoleScroll;
    protected TextField consoleInput;
    protected TextField consoleFilterField;
    protected final List<String> consoleHistory = new ArrayList<>();
    protected int consoleHistoryIndex = -1;

    // Status, toasts and command palette
    protected UiStatusBar statusBar;
    protected String statusMessage = "Ready";
    protected UiStatusBar.Tone statusTone = UiStatusBar.Tone.NEUTRAL;
    protected UiToastHost toastHost;
    protected UiCommandPalette commandPalette;
    protected UiCommandPaletteOverlay paletteOverlay;
    protected Window helpDialog;

    // AI assistant
    protected OpenCodeClient openCode;
    protected ExecutorService aiExecutor;
    protected Window aiWindow;
    protected TextField aiPromptField;
    protected Table aiPromptPlaceholder;
    protected Label aiResponseLabel;
    protected Label aiStatusLabel;
    protected CheckBox aiAutoApproveBox;
    protected ImageTextButton aiSendButton;
    protected volatile boolean aiBusy;
    protected boolean aiWindowPositioned;
    protected volatile boolean disposed;

    // Controller
    protected ControllerManager controllers;
    protected InputManager controllerInput;

    // 3D viewport
    protected PerspectiveCamera camera;
    protected LibGdxSceneRenderer renderer;
    protected LightingEnvironment environment;
    protected MaterialLibrary materials;
    protected float orbitYaw = 36f;
    protected float orbitElevation = 24f;
    protected float orbitDistance = 12f;
    protected boolean orbiting;
    protected boolean viewportDragging;
    protected boolean starterScene = true;

    // Cached view state
    private long lastUiRevision = Long.MIN_VALUE;
    private long lastSelectedId = Long.MIN_VALUE;
    private long lastModeSignature = Long.MIN_VALUE;
    private long lastConsoleVersion = Long.MIN_VALUE;
    private String lastConsoleFilter = null;
    private String lastStatsText = "";
    private String lastSceneTitle = "";
    private String lastAiPromptText = null;
    private int lastFps = -1;
    private int totalFrames;
    private float consolePanelHeight = 168f;

    // Smoke / verification hooks
    private int studioMaxFrames;
    private String studioScreenshotPath;
    private int studioScreenshotFrame;
    private int studioFrames;
    private boolean studioScreenshotSaved;
    private String pendingStartupAction;

    public StudioApplication() {
        this(new OpenCodeCliClient(OpenCodeOptions.defaults(Path.of("").toAbsolutePath())));
    }

    /** Allows tests/custom builds to inject a stub or configured AI client. */
    public StudioApplication(OpenCodeClient openCodeClient) {
        this.openCode = openCodeClient;
    }

    protected static String normalizeThemeKey(String key) {
        if (key == null) return "dark";
        String normalized = key.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("light") || normalized.equals("light-mode")) return "light";
        if (normalized.equals("contrast") || normalized.equals("high-contrast") || normalized.equals("highcontrast")) return "contrast";
        return "dark";
    }

    protected static UiTheme themeFor(String key) {
        return switch (normalizeThemeKey(key)) {
            case "light" -> UiTheme.light();
            case "contrast" -> UiTheme.studioDarkHighContrast();
            default -> UiTheme.studioDark();
        };
    }

    // ---- Lifecycle ------------------------------------------------------------------------------

    @Override
    public void create() {
        themeKey = normalizeThemeKey(System.getProperty("javablocks.studio.theme", "dark"));
        model = new EditorModel(NodeRegistry.defaultRegistry());
        if (starterScene) populateStarterScene();
        model.loadDiscoveredPlugins();
        modelWorkspace = createModelWorkspace();
        Gdx.input.setInputProcessor(null);
        buildSkin();
        buildUi();
        Gdx.input.setInputProcessor(stage);
        initRenderer();
        registerExportedModelAssets();
        initControllerInput();

        studioMaxFrames = Integer.getInteger("javablocks.studio.maxFrames", 0);
        studioScreenshotPath = System.getProperty("javablocks.studio.screenshot");
        studioScreenshotFrame = Integer.getInteger("javablocks.studio.screenshotFrame", 0);
        pendingStartupAction = System.getProperty("javablocks.studio.open");
        String selectName = System.getProperty("javablocks.studio.select");
        if (selectName != null && !selectName.isBlank()) {
            Node selected = model.findNodeByName(selectName.trim());
            if (selected != null) model.select(selected);
        }

        resetTrackingForUi();
        syncUi();
        setStatus("Ready. Right-drag the viewport to orbit, scroll to zoom, or press Ctrl+K for commands.", UiStatusBar.Tone.INFO);
        model.console().info("JavaBlocks Studio ready. Right-drag the viewport to orbit; scroll to zoom. Press Ctrl+K for the command palette.");
        model.console().info("Xbox One controller ready: right stick orbit, LT/RT zoom, A play/resume, Y pause, B stop, View undo, Guide redo.");
        toast(UiToastQueue.Level.INFO, "Welcome to JavaBlocks Studio",
                "Press Ctrl+K for the command palette, or add a Cube or Sphere from the Scene panel.", 7f);
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        if (stage != null) stage.getViewport().update(width, height, true);
        positionOverlays();
    }

    /** Builds the controller action map: default Xbox bindings plus Studio play/pause/stop/undo/redo. */
    protected static InputMap studioInputMap() {
        InputMap map = InputMap.defaultMap();
        map.action("EditorPlay").addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_A));
        map.action("EditorPause").addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_Y));
        map.action("EditorStop").addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_B));
        map.action("EditorUndo").addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_BACK));
        map.action("EditorRedo").addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_GUIDE));
        return map;
    }

    protected void initControllerInput() {
        controllerInput = new InputManager(studioInputMap());
        controllers = new ControllerManager(new Lwjgl3GamepadBackend());
        controllers.controllerConnected.connect(device -> {
            if (model != null) model.console().info("Controller connected: " + device.displayName() + " (slot " + device.slot() + ")");
            setStatus("Controller connected: " + device.displayName(), UiStatusBar.Tone.SUCCESS);
            toast(UiToastQueue.Level.SUCCESS, "Controller connected", device.displayName() + " (slot " + device.slot() + ")");
        });
        controllers.controllerDisconnected.connect(device -> {
            if (model != null) model.console().info("Controller disconnected: " + device.displayName());
            setStatus("Controller disconnected: " + device.displayName(), UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Controller disconnected", device.displayName() + " is no longer available.");
        });
    }

    /** Polls the active controller: camera orbit/zoom plus play/pause/stop/undo/redo buttons. */
    protected void handleController(float delta) {
        if (controllers == null || controllerInput == null) return;
        controllers.poll(controllerInput);
        controllerInput.update();
        if (!controllers.isConnected()) return;
        float lookX = controllerInput.getActionStrength("LookRight") - controllerInput.getActionStrength("LookLeft");
        float lookY = controllerInput.getActionStrength("LookUp") - controllerInput.getActionStrength("LookDown");
        float zoom = controllerInput.getActionStrength("ZoomIn") - controllerInput.getActionStrength("ZoomOut");
        if (Math.abs(lookX) > 0.001f || Math.abs(lookY) > 0.001f) {
            orbitYaw -= lookX * delta * 120f;
            orbitElevation = MathUtils.clamp(orbitElevation + lookY * delta * 80f, -8f, 82f);
        }
        if (Math.abs(zoom) > 0.001f) orbitDistance = MathUtils.clamp(orbitDistance - zoom * delta * 9f, 4f, 36f);

        EditorModel.Mode mode = model.mode();
        if (controllerInput.isActionJustPressed("EditorPlay")) {
            if (mode == EditorModel.Mode.EDIT) {
                if (performPlay("controller A")) controllers.rumble(0.35f, 0.6f, 120);
            } else if (mode == EditorModel.Mode.PAUSED) {
                if (performPlay("controller A")) controllers.rumble(0.2f, 0.35f, 80);
            }
        }
        if (mode != EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorPause")) {
            performPause("controller Y");
            controllers.rumble(0.2f, 0.35f, 80);
        }
        if (mode != EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorStop")) {
            performStop("controller B");
            controllers.rumble(0.25f, 0.45f, 100);
        }
        if (mode == EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorUndo")) {
            if (performUndo("controller View")) controllers.rumble(0.15f, 0.25f, 60);
        }
        if (mode == EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorRedo")) {
            if (performRedo("controller Guide")) controllers.rumble(0.15f, 0.25f, 60);
        }
    }

    protected void configureModel(EditorModel configured) {
        this.model = configured;
    }

    protected void setStarterScene(boolean starterScene) {
        this.starterScene = starterScene;
    }

    /** Builds a small showcase scene exercising PBR metals, dielectrics, emissives and glass. */
    protected void populateStarterScene() {
        Node rootNode = model.getSceneRoot();
        model.rename(rootNode, "Studio Showcase");
        Node env = model.addNode(rootNode, new Node("Environment"));
        model.addNode(env, new Node("Floor").setPosition(0f, 0f, 0f).setScale(20f, 1f, 20f)
                .setProperty("mesh", "plane").setProperty("material", "concrete").setProperty("castShadows", false));
        model.addNode(env, new Node("GoldOrb").setPosition(0f, 2.0f, 0f).setScale(2.2f, 2.2f, 2.2f)
                .setProperty("mesh", "sphere").setProperty("material", "gold"));
        model.addNode(env, new Node("Pedestal").setPosition(0f, 0.35f, 0f).setScale(3.2f, 0.7f, 3.2f)
                .setProperty("mesh", "cylinder").setProperty("material", "brushed_steel"));
        model.addNode(env, new Node("CobaltCube").setPosition(-3.8f, 0.9f, -1.8f).setScale(1.8f, 1.8f, 1.8f)
                .setProperty("mesh", "cube").setProperty("material", "cobalt_plastic"));
        model.addNode(env, new Node("NeonPillar").setPosition(3.6f, 1.5f, -1.8f).setScale(0.9f, 3.0f, 0.9f)
                .setProperty("mesh", "cylinder").setProperty("material", "neon_cyan"));
        model.addNode(env, new Node("MagentaCore").setPosition(3.3f, 0.8f, 2.2f).setScale(1.6f, 1.6f, 1.6f)
                .setProperty("mesh", "cube").setProperty("material", "neon_magenta"));
        model.addNode(env, new Node("GlassBubble").setPosition(-2.8f, 1.4f, 2.6f).setScale(2.4f, 2.4f, 2.4f)
                .setProperty("mesh", "sphere").setProperty("material", "glass"));
        model.addNode(env, new Node("SteelCone").setPosition(0.2f, 0.9f, 4.3f).setScale(1.5f, 1.8f, 1.5f)
                .setProperty("mesh", "cone").setProperty("material", "brushed_steel"));
        model.history().clear();
        model.select(env);
        model.console().info("Starter showcase scene loaded.");
    }

    // ---- AI Model Creator workspace and client hooks -------------------------------------------

    /** Resolves the model workspace (models/ + exports/); defaults to the process working directory. */
    protected ModelWorkspace createModelWorkspace() {
        String configured = System.getProperty("javablocks.modelWorkspace");
        if (configured == null || configured.isBlank()) configured = System.getenv("JAVABLOCKS_MODEL_WORKSPACE");
        Path root = configured == null || configured.isBlank()
                ? Path.of(System.getProperty("user.dir", "."))
                : Path.of(configured);
        return new ModelWorkspace(root.toAbsolutePath().normalize());
    }

    /** Overridable OpenCode client factory for the AI Model Creator (injectable in verification). */
    protected com.javablocks.modelcreator.opencode.OpenCodeClient createModelCreatorClient(
            com.javablocks.modelcreator.opencode.OpenCodeOptions options) {
        return new com.javablocks.modelcreator.opencode.OpenCodeCliClient(options);
    }

    /** Registers previously exported .jbmodel.json bundles so saved scenes with AI models render. */
    protected void registerExportedModelAssets() {
        if (renderer == null || modelWorkspace == null) return;
        List<ModelSceneInstaller.ModelBundle> bundles = ModelSceneInstaller.registerExportedBundles(
                renderer.meshes(), renderer.materials(), modelWorkspace.exportsDir());
        if (!bundles.isEmpty() && model != null) {
            model.console().info("Registered " + bundles.size() + " exported AI model bundle"
                    + (bundles.size() == 1 ? "" : "s") + " from " + modelWorkspace.exportsDir());
        }
    }

    // ---- Skin -----------------------------------------------------------------------------------

    protected void buildSkin() {
        theme = themeFor(themeKey);
        skin = UiSkinBuilder.build(theme);
        font = skin.getFont("font-body");
    }

    // ---- UI construction ------------------------------------------------------------------------

    protected void buildUi() {
        stage = new Stage(new ScreenViewport());
        theme = UiComponents.theme(skin);
        root = new Table();
        root.setFillParent(true);
        root.pad(8f);
        stage.addActor(root);

        root.add(buildToolbar()).growX().height(58f).padBottom(8f);
        root.row();

        Table main = new Table();
        main.add(buildScenePanel()).width(276f).growY().padRight(8f);
        main.add(buildViewport()).grow().padRight(8f);
        main.add(buildInspectorPanel()).width(328f).growY();
        root.add(main).grow().padBottom(8f);
        root.row();

        // Size the console relative to the window so the layout also fits 768p/720p laptops.
        int windowHeight = Math.max(480, Gdx.graphics.getHeight());
        consolePanelHeight = MathUtils.clamp(Math.round(windowHeight * 0.19f), 136f, 168f);
        root.add(buildConsolePanel()).growX().height(consolePanelHeight).padBottom(8f);
        root.row();
        statusBar = new UiStatusBar(skin);
        root.add(statusBar).growX().height(30f);
        // Listen on the stage root so shortcuts work both when nothing is focused (Stage sends
        // keys to the root group) and when a descendant such as the tree or a field is focused.
        stage.getRoot().addListener(createShortcutListener());
        // LibGDX 1.13 Stage.scrolled dispatches to scrollFocus (hovered ScrollPane) or the root,
        // never hit-testing children, so the viewport zoom is handled at the root and gated by
        // a hit test against the viewport bounds.
        stage.getRoot().addListener(createViewportScrollListener());
        helpDialog = null;

        buildAiWindow();
        buildModelCreatorWindow();
        toastHost = new UiToastHost(skin);
        stage.addActor(toastHost);
        buildCommandPalette();
        positionOverlays();
    }

    protected Table buildToolbar() {
        Table bar = new Table();
        bar.left();
        bar.setBackground(skin.getDrawable("toolbar"));
        bar.pad(0f, 10f, 0f, 8f);

        // Brand mark + wordmark.
        Table logo = new Table();
        logo.setBackground(skin.getDrawable("brand-logo"));
        logo.add(UiComponents.icon(skin, "cube", theme.palette.accentText, 22f)).size(22f);
        bar.add(logo).size(36f).padRight(10f);
        Table brandText = new Table();
        brandText.left();
        Label brand = new Label("JavaBlocks", skin, "brand");
        brand.setColor(theme.palette.textPrimary);
        brandText.add(brand).left();
        brandText.row();
        Label studio = new Label("S T U D I O", skin, "caption");
        studio.setColor(theme.palette.accentOnSurface);
        brandText.add(studio).left();
        bar.add(brandText).padRight(14f);
        bar.add(UiComponents.verticalDivider(skin)).width(1f).height(28f).padRight(12f);

        // Current scene chip.
        Table sceneChip = new Table();
        sceneChip.setBackground(skin.getDrawable("pill-neutral"));
        sceneChip.add(UiComponents.icon(skin, "scene", theme.palette.accentOnSurface, 15f)).size(16f).padRight(6f);
        sceneTitle = new Label("Untitled", skin, "body");
        sceneTitle.setEllipsis(true);
        sceneTitle.setColor(theme.palette.textPrimary);
        sceneChip.add(sceneTitle).width(118f);
        bar.add(sceneChip).height(32f).padRight(12f);
        bar.add(UiComponents.verticalDivider(skin)).width(1f).height(28f).padRight(8f);

        // File group.
        bar.add(UiComponents.toolButton(skin, "New", "plus", this::newSceneFromUi)).height(36f).padRight(2f);
        bar.add(UiComponents.toolButton(skin, "Save", "save", this::saveToDefaultFile)).height(36f).padRight(8f);
        undoButton = UiComponents.raisedIconButton(skin, "undo", "Undo (Ctrl+Z)", () -> performUndo("Ctrl+Z"));
        redoButton = UiComponents.raisedIconButton(skin, "redo", "Redo (Ctrl+Y)", () -> performRedo("Ctrl+Y"));
        bar.add(undoButton).size(36f).padRight(3f);
        bar.add(redoButton).size(36f).padRight(8f);
        bar.add(UiComponents.verticalDivider(skin)).width(1f).height(28f).padRight(8f);

        // AI helper.
        aiButton = UiComponents.toolButton(skin, "AI Help", "sparkles", this::toggleAiWindow);
        aiButton.getImage().setColor(theme.palette.accentOnSurface);
        bar.add(aiButton).height(36f);
        modelAiButton = UiComponents.toolButton(skin, "Model AI", "cube", this::toggleModelCreatorWindow);
        modelAiButton.getImage().setColor(theme.palette.accentOnSurface);
        bar.add(modelAiButton).height(36f).padLeft(2f);
        bar.add().expandX().fillX();

        // Playback group.
        playButton = UiComponents.primaryButton(skin, "Play", "play", () -> performPlay(null));
        pauseButton = UiComponents.iconTextButton(skin, "Pause", "pause", "secondary", () -> performPause(null));
        stopButton = UiComponents.iconTextButton(skin, "Stop", "stop", "secondary", () -> performStop(null));
        bar.add(playButton).height(36f).minWidth(88f).padRight(4f);
        bar.add(pauseButton).height(36f).padRight(4f);
        bar.add(stopButton).height(36f).padRight(8f);
        bar.add(UiComponents.verticalDivider(skin)).width(1f).height(28f).padRight(6f);

        // Tools.
        paletteButton = UiComponents.iconButton(skin, "search", "Command palette (Ctrl+K)", this::toggleCommandPalette);
        boolean lightMode = "light".equals(themeKey);
        themeButton = UiComponents.iconButton(skin, lightMode ? "moon" : "sun",
                lightMode ? "Switch to dark mode" : "Switch to light mode", this::toggleThemeFromUi);
        helpButton = UiComponents.iconButton(skin, "info", "Keyboard shortcuts (F1)", this::showShortcutsDialog);
        bar.add(paletteButton).size(36f).padRight(2f);
        bar.add(themeButton).size(36f).padRight(2f);
        bar.add(helpButton).size(36f);
        return bar;
    }

    /**
     * Mouse-wheel camera zoom for the 3D viewport. Stage.scrolled targets the hovered ScrollPane
     * (scrollFocus) or the stage root, so a listener on the viewport widget itself never fires;
     * here we hit-test the pointer against the viewport (and its overlay) so scrolling over the
     * inspector, console, floating windows or Model AI panel still scrolls those widgets.
     */
    protected InputListener createViewportScrollListener() {
        return new InputListener() {
            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                if (stage == null || viewportHole == null) return false;
                float amount = Math.abs(amountY) >= Math.abs(amountX) ? amountY : amountX;
                if (Math.abs(amount) < 0.001f) return false;
                Actor hit = stage.hit(event.getStageX(), event.getStageY(), true);
                boolean overViewport = false;
                while (hit != null) {
                    if (hit == viewportHole) {
                        overViewport = true;
                        break;
                    }
                    hit = hit.getParent();
                }
                if (!overViewport) return false;
                orbitDistance = MathUtils.clamp(orbitDistance + amount * 1.1f, 4f, 36f);
                return true;
            }
        };
    }

    protected Table buildViewport() {
        viewportHole = new Table();
        viewportHole.setTouchable(Touchable.enabled);
        viewportHole.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (stage != null) stage.setKeyboardFocus(null);
                if (button == Input.Buttons.RIGHT) {
                    viewportDragging = true;
                    return true;
                }
                return false;
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                viewportDragging = false;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer) {
                if (viewportDragging) {
                    orbitYaw -= Gdx.input.getDeltaX() * 0.35f;
                    orbitElevation = MathUtils.clamp(orbitElevation + Gdx.input.getDeltaY() * 0.35f, -8f, 82f);
                }
            }
        });

        viewportOverlay = new Table();
        viewportOverlay.top();
        viewportOverlay.setTouchable(Touchable.childrenOnly);

        Table topRow = new Table();
        topRow.setTouchable(Touchable.childrenOnly);
        viewportModeHost = new Table();
        viewportModeHost.setTouchable(Touchable.disabled);
        topRow.add(viewportModeHost).padRight(6f);
        Table hintChip = new Table();
        hintChip.setBackground(skin.getDrawable("viewport-chip"));
        hintChip.setTouchable(Touchable.disabled);
        hintChip.add(UiComponents.icon(skin, "camera", theme.palette.textSecondary, 14f)).size(15f).padRight(5f);
        hintChip.add(UiComponents.caption(skin, "Right-drag to orbit  |  Scroll to zoom"));
        topRow.add(hintChip).height(28f);
        modelRunChip = new Table();
        modelRunChip.setBackground(skin.getDrawable("pill-info"));
        modelRunChip.setTouchable(Touchable.disabled);
        Image runIcon = UiComponents.icon(skin, "loader", theme.palette.info, 12f);
        runIcon.setSize(12f, 12f);
        runIcon.setOrigin(Align.center);
        runIcon.addAction(Actions.forever(Actions.rotateBy(-360f, 0.9f, Interpolation.linear)));
        modelRunChip.add(runIcon).size(12f).padRight(5f);
        modelRunLabel = new Label("MODEL AI", skin, "caption");
        modelRunLabel.setColor(theme.palette.textPrimary);
        modelRunChip.add(modelRunLabel);
        modelRunChip.setVisible(false);
        topRow.add(modelRunChip).height(28f).padLeft(6f);
        topRow.add().expandX().fillX();
        topRow.add(UiComponents.toolButton(skin, "Reset View", "refresh", this::resetViewFromUi)).height(32f);
        viewportOverlay.add(topRow).growX().top().pad(10f);
        viewportOverlay.row();
        viewportOverlay.add().expand();
        viewportOverlay.row();
        Table bottomRow = new Table();
        bottomRow.setTouchable(Touchable.disabled);
        Table controlsChip = new Table();
        controlsChip.setBackground(skin.getDrawable("viewport-chip"));
        controlsChip.setTouchable(Touchable.disabled);
        controlsChip.add(UiComponents.caption(skin, "Ctrl+K  Commands   |   F1  Shortcuts")).padLeft(2f).padRight(2f);
        bottomRow.add(controlsChip);
        viewportOverlay.add(bottomRow).left().bottom().pad(10f);

        viewportHole.add(viewportOverlay).grow();
        return viewportHole;
    }

    protected Table buildScenePanel() {
        Table panel = new Table();
        panel.setBackground(skin.getDrawable("panel"));
        panel.top();

        Table header = new Table();
        header.left();
        header.add(UiComponents.icon(skin, "layers", theme.palette.accentOnSurface, 16f)).size(18f).padRight(7f);
        Label title = new Label("SCENE", skin, "caption");
        title.setColor(theme.palette.textSecondary);
        header.add(title);
        header.add().expandX().fillX();
        treeCountLabel = UiComponents.caption(skin, "0 nodes");
        header.add(treeCountLabel);
        panel.add(header).growX().pad(10f, 12f, 2f, 12f);
        panel.row();

        treeModel = new UiTreeModel();
        treeView = new UiTreeView(skin, treeModel, row -> {
            if (row.entry().key() instanceof Node node && model.getSelectedNode() != node) {
                model.select(node);
                setStatus("Selected " + node.getName(), UiStatusBar.Tone.INFO);
            }
        }, true);
        panel.add(treeView).grow().padLeft(4f).padRight(4f);
        panel.row();

        Table actions = new Table();
        actions.add(UiComponents.iconTextButton(skin, "Cube", "cube", "secondary",
                () -> addStarterPrimitive("cube", "cobalt_plastic"))).height(34f).growX().padRight(4f);
        actions.add(UiComponents.iconTextButton(skin, "Sphere", "sphere", "secondary",
                () -> addStarterPrimitive("sphere", "gold"))).height(34f).growX().padRight(4f);
        ImageButton deleteButton = UiComponents.iconButton(skin, "trash", "Delete selected node (Del)", this::deleteSelectedFromUi);
        deleteButton.getImage().setColor(theme.palette.danger);
        actions.add(deleteButton).size(36f);
        panel.add(actions).growX().pad(8f, 10f, 10f, 10f);
        return panel;
    }

    protected Table buildInspectorPanel() {
        Table panel = new Table();
        panel.setBackground(skin.getDrawable("panel"));
        panel.top();

        Table header = new Table();
        header.left();
        header.add(UiComponents.icon(skin, "settings", theme.palette.accentOnSurface, 16f)).size(18f).padRight(7f);
        Label title = new Label("INSPECTOR", skin, "caption");
        title.setColor(theme.palette.textSecondary);
        header.add(title);
        header.add().expandX().fillX();
        Label modeHint = UiComponents.caption(skin, "Live properties");
        header.add(modeHint);
        panel.add(header).growX().pad(8f, 12f, 4f, 12f);
        panel.row();

        // Selection summary card.
        Table selectionCard = new Table();
        selectionCard.setBackground(skin.getDrawable("card"));
        selectionCard.left();
        selectionCard.pad(7f, 10f, 7f, 10f);
        selectionLabel = new Label("No selection", skin, "heading");
        selectionLabel.setColor(theme.palette.textPrimary);
        selectionLabel.setEllipsis(true);
        selectedMetaLabel = new Label("Select a node in the Scene tree", skin, "caption");
        selectedMetaLabel.setColor(theme.palette.textMuted);
        selectedMetaLabel.setEllipsis(true);
        selectionCard.add(selectionLabel).left().growX().minWidth(0f);
        selectionCard.row();
        selectionCard.add(selectedMetaLabel).left().growX().minWidth(0f).padTop(2f);
        panel.add(selectionCard).growX().pad(0f, 10f, 4f, 10f);
        panel.row();

        Table content = new Table();
        content.top().left();

        // Node card (collapsed by default; the selection card already shows the node name).
        nodeSection = new UiCollapsibleSection(skin, "Node", "cube", false, "Name");
        nodeSection.content().add(formLabel("Name")).left().padBottom(2f);
        nodeSection.content().row();
        nameField = inspectorField("default", "Node name");
        nodeSection.content().add(nameField).height(30f).growX().padBottom(6f);
        nodeSection.content().row();
        visibleBox = new CheckBox(" Visible in scene", skin);
        visibleBox.setProgrammaticChangeEvents(false);
        visibleBox.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                toggleSelectedVisibility();
            }
        });
        nodeSection.content().add(visibleBox).left();
        content.add(nodeSection).growX().padBottom(6f);
        content.row();

        // Transform card.
        transformSection = new UiCollapsibleSection(skin, "Transform", "camera", true, "Local");
        pxField = inspectorField("compact", "X");
        pyField = inspectorField("compact", "Y");
        pzField = inspectorField("compact", "Z");
        rotYField = inspectorField("compact", "0");
        sxField = inspectorField("compact", "X");
        syField = inspectorField("compact", "Y");
        szField = inspectorField("compact", "Z");
        transformSection.content().add(formRow("Position", vectorRow("X", pxField, "Y", pyField, "Z", pzField))).growX().padBottom(4f);
        transformSection.content().row();
        Table rotationRow = new Table();
        rotationRow.add(rotYField).height(28f).growX().padRight(5f);
        Label degrees = UiComponents.caption(skin, "deg");
        rotationRow.add(degrees);
        transformSection.content().add(formRow("Rotation", rotationRow)).growX().padBottom(4f);
        transformSection.content().row();
        transformSection.content().add(formRow("Scale", vectorRow("X", sxField, "Y", syField, "Z", szField))).growX();
        content.add(transformSection).growX().padBottom(6f);
        content.row();

        // Appearance card with material chips.
        appearanceSection = new UiCollapsibleSection(skin, "Appearance", "eye", true, "Material");
        appearanceSection.content().add(formLabel("Preset materials")).left().padBottom(2f);
        appearanceSection.content().row();
        materialChipsTable = new Table();
        materialChipsTable.top().left();
        buildMaterialChips();
        appearanceSection.content().add(materialChipsTable).growX().padBottom(2f);
        appearanceSection.content().row();
        appearanceSection.content().add(formLabel("Material name")).left().padBottom(1f);
        appearanceSection.content().row();
        materialField = inspectorField("default", "e.g. gold or concrete");
        appearanceSection.content().add(materialField).height(28f).growX();
        content.add(appearanceSection).growX().padBottom(6f);
        content.row();

        // Details card (collapsed by default).
        detailsSection = new UiCollapsibleSection(skin, "Details", "info", false, "Scene stats");
        statsLabel = new Label("", skin, "muted");
        statsLabel.setWrap(true);
        statsLabel.setAlignment(Align.topLeft);
        detailsSection.content().add(statsLabel).width(272f).left();
        content.add(detailsSection).growX();
        content.row();

        ScrollPane scroll = new ScrollPane(content, skin);
        scroll.setFadeScrollBars(false);
        scroll.setScrollingDisabled(true, false);
        scroll.setOverscroll(false, false);
        panel.add(scroll).grow().pad(0f, 8f, 8f, 8f);
        panel.row();

        Table footer = new Table();
        footer.left();
        applyButton = UiComponents.primaryButton(skin, "Apply Changes", "check", this::applyInspector);
        revertButton = UiComponents.raisedIconButton(skin, "undo", "Revert unapplied edits", this::revertInspector);
        footer.add(applyButton).height(34f).growX().padRight(6f);
        footer.add(revertButton).size(38f).height(34f);
        panel.add(footer).growX().pad(0f, 10f, 8f, 10f);
        return panel;
    }

    private Label formLabel(String text) {
        Label label = new Label(text, skin, "caption");
        label.setColor(theme.palette.textSecondary);
        return label;
    }

    private TextField inspectorField(String style, String placeholder) {
        TextField field = UiComponents.field(skin, style, placeholder);
        field.setTextFieldListener((f, c) -> {
            if (c == '\n' || c == '\r') applyInspector();
        });
        return field;
    }

    private Table formRow(String label, Actor field) {
        Table row = new Table();
        row.add(formLabel(label)).width(54f).left();
        row.add(field).growX().minWidth(0f);
        return row;
    }

    private Table vectorRow(String ax, TextField x, String ay, TextField y, String az, TextField z) {
        Table row = new Table();
        row.add(axisField(ax, x)).growX().minWidth(0f).padRight(3f);
        row.add(axisField(ay, y)).growX().minWidth(0f).padRight(3f);
        row.add(axisField(az, z)).growX().minWidth(0f);
        return row;
    }

    private Table axisField(String axis, TextField field) {
        Table cell = new Table();
        Label label = new Label(axis, skin, "caption");
        label.setColor(theme.palette.accentOnSurface);
        cell.add(label).padRight(3f);
        cell.add(field).height(28f).growX().minWidth(0f);
        return cell;
    }

    protected void buildMaterialChips() {
        if (materialChipsTable == null) return;
        materialChipsTable.clearChildren();
        materialChips.clear();
        int column = 0;
        for (String[] preset : MATERIAL_PRESETS) {
            String materialId = preset[0];
            TextButton chip = new TextButton(preset[1], skin, "chip");
            chip.setProgrammaticChangeEvents(false);
            chip.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, Actor actor) {
                    selectMaterialChip(materialId);
                }
            });
            materialChips.add(new MaterialChip(materialId, preset[1], chip));
            materialChipsTable.add(chip).height(24f).growX().minWidth(0f)
                    .padRight(column % 2 == 0 ? 4f : 0f).padBottom(2f);
            column++;
            if (column % 2 == 0) materialChipsTable.row();
        }
    }

    protected void selectMaterialChip(String materialId) {
        if (materialField != null) materialField.setText(materialId);
        syncMaterialChips(materialId);
        setStatus("Selected " + materialDisplayName(materialId) + " material. Press Apply Changes to apply.", UiStatusBar.Tone.INFO);
    }

    protected void syncMaterialChips(String currentMaterial) {
        for (MaterialChip chip : materialChips) {
            chip.button().setChecked(chip.id().equals(currentMaterial));
        }
    }

    protected static String materialDisplayName(String materialId) {
        if (materialId == null || materialId.isBlank()) return "None";
        for (String[] preset : MATERIAL_PRESETS) {
            if (preset[0].equals(materialId)) return preset[1];
        }
        return materialId;
    }

    protected Table buildConsolePanel() {
        Table panel = new Table();
        panel.setBackground(skin.getDrawable("panel"));
        panel.top();

        Table header = new Table();
        header.left();
        header.add(UiComponents.icon(skin, "terminal", theme.palette.accentOnSurface, 16f)).size(18f).padRight(7f);
        Label title = new Label("CONSOLE", skin, "caption");
        title.setColor(theme.palette.textSecondary);
        header.add(title).padRight(12f);
        Label hint = new Label("spawn <name> [mesh] [material]  |  delete <node>  |  play | pause | stop  |  help", skin, "caption");
        hint.setColor(theme.palette.textMuted);
        hint.setEllipsis(true);
        header.add(hint).growX().minWidth(0f);
        consoleFilterField = UiComponents.field(skin, "compact", "Filter output...");
        header.add(consoleFilterField).width(190f).height(28f).padLeft(10f);
        ImageTextButton clear = UiComponents.toolButton(skin, "Clear", "trash", this::clearConsoleFromUi);
        header.add(clear).height(28f).padLeft(6f);
        panel.add(header).growX().pad(8f, 10f, 4f, 10f);
        panel.row();

        consoleLines = new Table();
        consoleLines.top().left();
        consoleScroll = new ScrollPane(consoleLines, skin);
        consoleScroll.setFadeScrollBars(false);
        consoleScroll.setScrollingDisabled(true, false);
        consoleScroll.setOverscroll(false, false);
        panel.add(consoleScroll).grow().pad(0f, 10f, 4f, 10f);
        panel.row();

        Table inputRow = new Table();
        inputRow.left();
        inputRow.add(UiComponents.icon(skin, "chevronRight", theme.palette.accentOnSurface, 14f)).size(15f).padRight(6f).padLeft(3f);
        consoleInput = UiComponents.field(skin, "console", "Type a command and press Enter...  (help lists commands)");
        consoleInput.setTextFieldListener((field, c) -> {
            if (c == '\n' || c == '\r') submitConsole();
        });
        consoleInput.addCaptureListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.UP) {
                    historyMove(-1);
                    return true;
                }
                if (keycode == Input.Keys.DOWN) {
                    historyMove(1);
                    return true;
                }
                return false;
            }
        });
        inputRow.add(consoleInput).height(32f).growX();
        panel.add(inputRow).growX().pad(0f, 10f, 8f, 10f);
        return panel;
    }

    protected void submitConsole() {
        String text = consoleInput.getText();
        consoleInput.setText("");
        if (text == null || text.isBlank()) return;
        String command = text.trim();
        if (consoleHistory.isEmpty() || !consoleHistory.get(consoleHistory.size() - 1).equals(command)) {
            consoleHistory.add(command);
            if (consoleHistory.size() > 30) consoleHistory.remove(0);
        }
        consoleHistoryIndex = -1;
        model.executeConsole(command);
    }

    protected void historyMove(int delta) {
        if (consoleHistory.isEmpty()) return;
        if (delta < 0) {
            consoleHistoryIndex = consoleHistoryIndex < 0 ? consoleHistory.size() - 1
                    : Math.max(0, consoleHistoryIndex - 1);
        } else {
            if (consoleHistoryIndex < 0) return;
            consoleHistoryIndex++;
            if (consoleHistoryIndex >= consoleHistory.size()) {
                consoleHistoryIndex = -1;
                consoleInput.setText("");
                return;
            }
        }
        consoleInput.setText(consoleHistory.get(consoleHistoryIndex));
        consoleInput.setCursorPosition(consoleInput.getText().length());
    }

    protected void clearConsoleFromUi() {
        model.console().clear();
        model.console().info("Console cleared.");
        setStatus("Console cleared", UiStatusBar.Tone.NEUTRAL);
    }

    // ---- Keyboard shortcuts and command palette -------------------------------------------------

    private InputListener createShortcutListener() {
        return new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                boolean ctrl = Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
                        || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT)
                        || Gdx.input.isKeyPressed(Input.Keys.SYM);
                boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                        || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
                return handleShortcut(keycode, ctrl, shift);
            }
        };
    }

    /**
     * Dispatches a global Studio shortcut. Returns true when handled. Extracted from the raw key
     * listener so the shortcut table can be exercised directly by the UI journey.
     */
    protected boolean handleShortcut(int keycode, boolean ctrl, boolean shift) {
        if (helpDialog != null && helpDialog.getParent() != null) return false;
        if (ctrl && keycode == Input.Keys.K) {
            toggleCommandPalette();
            return true;
        }
        if (ctrl && keycode == Input.Keys.S) {
            saveToDefaultFile();
            return true;
        }
        if (ctrl && keycode == Input.Keys.N) {
            newSceneFromUi();
            return true;
        }
        if (ctrl && keycode == Input.Keys.Z) {
            if (shift) performRedo("Ctrl+Shift+Z");
            else performUndo("Ctrl+Z");
            return true;
        }
        if (ctrl && keycode == Input.Keys.Y) {
            performRedo("Ctrl+Y");
            return true;
        }
        if (ctrl && keycode == Input.Keys.I) {
            toggleAiWindow();
            return true;
        }
        if (keycode == Input.Keys.F1) {
            showShortcutsDialog();
            return true;
        }
        if (keycode == Input.Keys.FORWARD_DEL) {
            if (stage != null && stage.getKeyboardFocus() instanceof TextField) return false;
            deleteSelectedFromUi();
            return true;
        }
        return false;
    }

    protected void buildCommandPalette() {
        commandPalette = new UiCommandPalette();
        commandPalette.add("new-scene", "New Scene", "File", "Ctrl+N", "plus", this::newSceneFromUi);
        commandPalette.add("save", "Save Scene", "File", "Ctrl+S", "save", this::saveToDefaultFile);
        commandPalette.add("play", "Play", "Playback", "", "play", () -> performPlay(null));
        commandPalette.add("pause", "Pause / Resume", "Playback", "", "pause", () -> performPause(null));
        commandPalette.add("stop", "Stop Play Mode", "Playback", "", "stop", () -> performStop("command palette"));
        commandPalette.add("undo", "Undo", "Edit", "Ctrl+Z", "undo", () -> performUndo("Ctrl+Z"));
        commandPalette.add("redo", "Redo", "Edit", "Ctrl+Y", "redo", () -> performRedo("Ctrl+Y"));
        commandPalette.add("add-cube", "Add Cube", "Build", "", "cube", () -> addStarterPrimitive("cube", "cobalt_plastic"));
        commandPalette.add("add-sphere", "Add Sphere", "Build", "", "sphere", () -> addStarterPrimitive("sphere", "gold"));
        commandPalette.add("delete", "Delete Selected Node", "Edit", "Del", "trash", this::deleteSelectedFromUi);
        commandPalette.add("reset-view", "Reset Camera View", "View", "", "camera", this::resetViewFromUi);
        commandPalette.add("theme", "Toggle Light / Dark Theme", "View", "", "light".equals(themeKey) ? "moon" : "sun", this::toggleThemeFromUi);
        commandPalette.add("ai", "Open AI Game Builder", "Tools", "Ctrl+I", "sparkles", this::openAiWindow);
        commandPalette.add("model-ai", "Open AI Model Creator", "Tools", "", "cube", this::openModelCreatorWindow);
        commandPalette.add("clear-console", "Clear Console", "Tools", "", "trash", this::clearConsoleFromUi);
        commandPalette.add("shortcuts", "Show Keyboard Shortcuts", "Help", "F1", "info", this::showShortcutsDialog);
        paletteOverlay = new UiCommandPaletteOverlay(skin, commandPalette, stage);
        stage.addActor(paletteOverlay);
    }

    protected void toggleCommandPalette() {
        if (paletteOverlay == null) return;
        if (paletteOverlay.isOpen()) paletteOverlay.close();
        else paletteOverlay.open();
    }

    protected void showShortcutsDialog() {
        if (stage == null) return;
        if (helpDialog != null && helpDialog.getParent() != null) return;
        helpDialog = UiDialogs.message(skin, stage, "Keyboard Shortcuts & Controls",
                "EDITOR\n"
                        + "Ctrl+K        Command palette\n"
                        + "Ctrl+S        Save scene\n"
                        + "Ctrl+N        New scene\n"
                        + "Ctrl+Z        Undo\n"
                        + "Ctrl+Y        Redo (also Ctrl+Shift+Z)\n"
                        + "Ctrl+I        Toggle AI Game Builder\n"
                        + "Delete        Delete selected node\n"
                        + "F1            This shortcut sheet\n"
                        + "Enter         Apply inspector fields / run console command\n\n"
                        + "VIEWPORT\n"
                        + "Right-drag    Orbit camera\n"
                        + "Scroll        Zoom camera\n\n"
                        + "XBOX ONE CONTROLLER\n"
                        + "Right stick   Orbit camera\n"
                        + "LT / RT       Zoom out / in\n"
                        + "A             Play / resume\n"
                        + "Y             Pause / resume\n"
                        + "B             Stop play mode\n"
                        + "View / Guide  Undo / redo\n"
                        + "Menu (Start)  Demo exit (Neon Plaza demo)", () -> helpDialog = null);
    }

    // ---- Themed AI assistant window -------------------------------------------------------------

    /** Builds the floating OpenCode AI copilot window powered by the user's OpenCode subscription. */
    protected void buildAiWindow() {
        aiWindow = UiComponents.window(skin, "AI Game Builder  |  OpenCode");
        aiWindow.setMovable(true);
        aiWindow.setResizable(false);

        Table header = new Table();
        header.left();
        header.add(UiComponents.icon(skin, "sparkles", theme.palette.accentOnSurface, 18f)).size(20f).padRight(8f).padTop(1f);
        Label hint = UiComponents.wrappedMuted(skin, "Describe what to build. OpenCode can inspect and edit your project files using your signed-in OpenCode subscription.");
        header.add(hint).growX().minWidth(0f);
        ImageButton close = UiComponents.iconButton(skin, "close", "Close (Esc)", this::closeAiWindow);
        header.add(close).size(30f).padLeft(8f);
        aiWindow.add(header).growX().padBottom(10f);
        aiWindow.row();

        aiPromptField = UiComponents.field(skin, "default", null);
        aiPromptField.setTextFieldListener((field, c) -> {
            if (c == '\n' || c == '\r') sendAiPrompt();
        });
        aiPromptPlaceholder = new Table();
        aiPromptPlaceholder.left();
        aiPromptPlaceholder.setTouchable(Touchable.disabled);
        Label promptHint = UiComponents.muted(skin, "e.g. Add a spinning pickup script and a row of gold coins");
        promptHint.setColor(theme.palette.textMuted);
        aiPromptPlaceholder.add(promptHint).left().padLeft(12f);
        com.badlogic.gdx.scenes.scene2d.ui.Stack promptStack =
                new com.badlogic.gdx.scenes.scene2d.ui.Stack(aiPromptField, aiPromptPlaceholder);
        aiWindow.add(promptStack).growX().height(36f).padBottom(8f);
        aiWindow.row();

        Table options = new Table();
        options.left();
        aiAutoApproveBox = new CheckBox(" Auto-approve tool actions in this project", skin);
        aiAutoApproveBox.setChecked(true);
        options.add(aiAutoApproveBox).left();
        aiWindow.add(options).growX().padBottom(8f);
        aiWindow.row();

        Table actionRow = new Table();
        actionRow.left();
        aiStatusLabel = UiComponents.muted(skin, "");
        aiStatusLabel.setWrap(true);
        actionRow.add(aiStatusLabel).growX().left().minWidth(0f).padRight(10f);
        aiSendButton = UiComponents.primaryButton(skin, "Ask OpenCode", "sparkles", this::sendAiPrompt);
        aiSendButton.setDisabled(aiBusy);
        actionRow.add(aiSendButton).height(34f).minWidth(152f);
        aiWindow.add(actionRow).growX().padBottom(10f);
        aiWindow.row();

        aiResponseLabel = new Label("Responses from OpenCode will appear here. Ask a question or describe a feature to build.", skin, "caption");
        aiResponseLabel.setColor(theme.palette.textMuted);
        aiResponseLabel.setWrap(true);
        aiResponseLabel.setAlignment(Align.topLeft);
        ScrollPane responseScroll = new ScrollPane(aiResponseLabel, skin);
        responseScroll.setFadeScrollBars(false);
        responseScroll.setScrollingDisabled(true, false);
        responseScroll.setOverscroll(false, false);
        aiWindow.add(responseScroll).grow().width(536f).minHeight(170f);
        aiWindow.setSize(580f, 400f);
        aiWindow.setVisible(false);
        aiWindow.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    closeAiWindow();
                    return true;
                }
                return false;
            }
        });
        stage.addActor(aiWindow);
    }

    // ---- AI Model Creator window ----------------------------------------------------------------

    protected void buildModelCreatorWindow() {
        if (modelWorkspace == null) modelWorkspace = createModelWorkspace();
        modelPanel = new ModelCreatorPanel(skin, stage, modelWorkspace, this::createModelCreatorClient,
                new ModelCreatorPanel.Listener() {
                    @Override
                    public boolean addModelToScene(ModelBuild build, ExportResult export) {
                        return addGeneratedModelToScene(build, export);
                    }

                    @Override
                    public void onGenerationFinished(ModelGenerationResult result, ModelBuild build, ExportResult export, boolean added) {
                        handleModelGenerationFinished(result, build, export, added);
                    }

                    @Override
                    public void onConsole(String message, UiStatusBar.Tone tone) {
                        logModelMilestone(message, tone);
                    }
                });
        modelPanel.setEditing(model != null && model.mode() == EditorModel.Mode.EDIT);
    }

    protected void toggleModelCreatorWindow() {
        if (modelPanel == null) return;
        if (modelPanel.isOpen()) modelPanel.close();
        else openModelCreatorWindow();
    }

    protected void openModelCreatorWindow() {
        if (modelPanel == null) return;
        // Toasts are docked over the viewport where the large model window opens; clear stale ones
        // so nothing covers the prompt/log when the window appears.
        if (toastHost != null) toastHost.dismissAll();
        modelPanel.open();
    }

    /** Registers mesh/material groups and inserts a generated model into the edited scene undoably. */
    protected boolean addGeneratedModelToScene(ModelBuild build, ExportResult export) {
        if (build == null || export == null || renderer == null) return false;
        if (model.mode() != EditorModel.Mode.EDIT) return false;
        String slug = export.baseName() == null || export.baseName().isBlank()
                ? ModelWorkspace.slugify(build.recipe().name()) : export.baseName();
        ModelSceneInstaller.registerMaterials(renderer.materials(), build.recipe(), build.mesh());
        ModelSceneInstaller.registerMeshes(renderer.meshes(), slug, build.mesh());
        String base = build.recipe().name() == null || build.recipe().name().isBlank()
                ? "Model" : build.recipe().name().trim();
        String rootName = base;
        int suffix = 2;
        while (model.findNodeByName(rootName) != null) rootName = base + " " + (suffix++);
        Node root = ModelSceneInstaller.buildModelNode(slug, build.recipe(), build.mesh(), rootName);
        root.setProperty(ModelSceneInstaller.MODEL_FILE_PROPERTY, export.jbmodelFile().toAbsolutePath().toString());
        model.addNode(root);
        model.console().info("Added AI model '" + rootName + "' from exports/" + slug + " ("
                + root.getChildCount() + " mesh groups, " + build.mesh().triangleCount() + " triangles, quality "
                + build.quality().score() + "/100).");
        setStatus("Added AI model '" + rootName + "' to the scene", UiStatusBar.Tone.SUCCESS);
        toast(UiToastQueue.Level.SUCCESS, "Model added to scene",
                rootName + " - " + root.getChildCount() + " mesh groups, " + build.mesh().triangleCount()
                        + " triangles, quality " + build.quality().score() + "/100.");
        lastUiRevision = Long.MIN_VALUE;
        return true;
    }

    protected void handleModelGenerationFinished(ModelGenerationResult result, ModelBuild build, ExportResult export, boolean added) {
        if (result == null || !result.success()) {
            String error = result == null || result.error() == null ? "Unknown error" : result.error();
            if (error.toLowerCase(java.util.Locale.ROOT).contains("cancelled")) {
                setStatus("AI model generation cancelled", UiStatusBar.Tone.WARNING);
                toast(UiToastQueue.Level.WARNING, "Model generation cancelled", "No model was added to the scene.");
                if (model != null) model.console().warn("Model AI: generation cancelled");
                return;
            }
            setStatus("AI model generation failed: " + error, UiStatusBar.Tone.ERROR);
            toast(UiToastQueue.Level.ERROR, "Model generation failed", error);
            if (model != null) model.console().error("Model AI: " + error);
            return;
        }
        String name = build != null ? build.recipe().name() : "Model";
        if (!added) {
            setStatus("AI model '" + name + "' is ready - click Add Selected to Scene", UiStatusBar.Tone.INFO);
            toast(UiToastQueue.Level.WARNING, "Model ready",
                    "Stop play mode, then click Add Selected to Scene to insert '" + name + "'.");
        }
        if (model != null) {
            String summary = "Model AI: '" + name + "' generated"
                    + (build != null ? " - " + build.quality().summary() : "")
                    + (export != null ? " | exported to " + export.directory() : "");
            model.console().info(summary);
            if (result.notice() != null) model.console().warn("Model AI: " + result.notice());
        }
    }

    protected void logModelMilestone(String message, UiStatusBar.Tone tone) {
        if (model == null || message == null) return;
        if (tone == UiStatusBar.Tone.ERROR) model.console().error(message);
        else if (tone == UiStatusBar.Tone.WARNING) model.console().warn(message);
        else model.console().info(message);
    }

    protected void toggleAiWindow() {
        if (aiWindow == null) return;
        if (aiWindow.isVisible()) closeAiWindow();
        else openAiWindow();
    }

    protected void openAiWindow() {
        if (aiWindow == null) return;
        if (!aiWindowPositioned) {
            // Keep the floating AI window clear of the viewport overlay row at the top.
            aiWindow.setPosition(Math.max(16f, stage.getWidth() - aiWindow.getWidth() - 24f),
                    Math.max(150f, stage.getHeight() - aiWindow.getHeight() - 140f));
            aiWindowPositioned = true;
        }
        aiWindow.setVisible(true);
        stage.setKeyboardFocus(aiPromptField);
        if (aiPromptPlaceholder != null) {
            String text = aiPromptField.getText();
            aiPromptPlaceholder.setVisible(text == null || text.isEmpty());
        }
        if (openCode != null && !openCode.isAvailable()) {
            aiStatusLabel.setText("OpenCode CLI not found. Install OpenCode and sign in to your OpenCode Go subscription, then reopen this panel.");
        } else if (openCode != null) {
            aiStatusLabel.setText("Ready. Using your local OpenCode login (no API key stored by JavaBlocks).");
        }
    }

    protected void closeAiWindow() {
        if (aiWindow == null) return;
        aiWindow.setVisible(false);
        if (stage != null && stage.getKeyboardFocus() != null) stage.setKeyboardFocus(null);
    }

    protected void sendAiPrompt() {
        if (aiBusy || aiWindow == null) return;
        String request = aiPromptField.getText() == null ? "" : aiPromptField.getText().trim();
        if (request.isEmpty()) {
            aiStatusLabel.setText("Describe the game feature you want to build first.");
            return;
        }
        if (openCode == null) {
            aiStatusLabel.setText("No AI client configured.");
            return;
        }
        if (request.startsWith("/new ")) {
            openCode.resetSession();
            request = request.substring("/new ".length()).trim();
            if (request.isEmpty()) {
                aiStatusLabel.setText("Describe what to build after /new.");
                return;
            }
        }
        aiBusy = true;
        aiSendButton.setDisabled(true);
        aiStatusLabel.setText("OpenCode is thinking and may edit project files...");
        aiResponseLabel.setText("");
        final String finalRequest = request;
        final boolean autoApprove = aiAutoApproveBox == null || aiAutoApproveBox.isChecked();
        if (openCode instanceof OpenCodeCliClient cliClient) cliClient.options().autoApprove(autoApprove);
        final String prompt = OpenCodePromptBuilder.gameBuildPrompt(model.getSceneName(), model.toJson(), finalRequest);
        CompletableFuture.supplyAsync(() -> {
            try {
                return openCode.ask(prompt);
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                return new OpenCodeResult(false, "", "", openCode.sessionId(), message, 0L, 0.0, -1);
            }
        }, aiExecutor()).thenAccept(result -> Gdx.app.postRunnable(() -> {
            aiBusy = false;
            if (disposed) return;
            if (aiSendButton != null) aiSendButton.setDisabled(false);
            if (result.success()) {
                String text = result.text() == null || result.text().isBlank() ? "(OpenCode finished without text output.)" : result.text();
                if (aiResponseLabel != null) {
                    aiResponseLabel.setColor(theme.palette.textSecondary);
                    aiResponseLabel.setText(text);
                }
                if (aiStatusLabel != null) {
                    aiStatusLabel.setText("Done in " + (result.durationMillis() / 1000.0) + "s"
                            + (result.sessionId() == null ? "" : "  |  session " + result.sessionId())
                            + (result.costUsd() > 0 ? "  |  $" + String.format(Locale.ROOT, "%.4f", result.costUsd()) : ""));
                }
                setStatus("OpenCode answered. It may have updated files in this project.", UiStatusBar.Tone.SUCCESS);
                toast(UiToastQueue.Level.SUCCESS, "OpenCode finished", "See the AI Game Builder response for details.");
                if (model != null) {
                    model.console().info("OpenCode replied (" + result.sessionId() + "): "
                            + (text.length() > 160 ? text.substring(0, 160) + "..." : text));
                }
            } else {
                if (aiResponseLabel != null) {
                    aiResponseLabel.setColor(theme.palette.danger);
                    aiResponseLabel.setText("OpenCode error: " + result.error());
                }
                if (aiStatusLabel != null) aiStatusLabel.setText("Request failed. Check that the OpenCode CLI is installed and signed in (try `opencode models`).");
                setStatus("OpenCode request failed", UiStatusBar.Tone.ERROR);
                toast(UiToastQueue.Level.ERROR, "OpenCode failed",
                        result.error() == null ? "See the console for details." : result.error());
                if (model != null) model.console().error("OpenCode: " + result.error());
            }
        }));
    }

    protected ExecutorService aiExecutor() {
        if (aiExecutor == null) {
            aiExecutor = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "javablocks-ai");
                thread.setDaemon(true);
                return thread;
            });
        }
        return aiExecutor;
    }

    // ---- Editor actions -------------------------------------------------------------------------

    protected boolean performPlay(String source) {
        String suffix = source == null || source.isBlank() ? "" : " (" + source + ")";
        EditorModel.Mode mode = model.mode();
        if (mode == EditorModel.Mode.EDIT) {
            if (model.play()) {
                setStatus("Playing an isolated copy of the scene" + suffix, UiStatusBar.Tone.SUCCESS);
                toast(UiToastQueue.Level.SUCCESS, "Play mode started", "Running an isolated copy; your edit scene is safe.");
                return true;
            }
            setStatus("Unable to start play mode", UiStatusBar.Tone.WARNING);
            return false;
        } else if (mode == EditorModel.Mode.PAUSED) {
            model.togglePause();
            setStatus("Play mode resumed" + suffix, UiStatusBar.Tone.SUCCESS);
            toast(UiToastQueue.Level.INFO, "Play mode resumed", "Simulation is running again.");
            return true;
        }
        setStatus("Already playing" + suffix, UiStatusBar.Tone.INFO);
        return false;
    }

    protected void performPause(String source) {
        String suffix = source == null || source.isBlank() ? "" : " (" + source + ")";
        if (model.mode() == EditorModel.Mode.EDIT) {
            setStatus("Not playing - press Play first", UiStatusBar.Tone.WARNING);
            return;
        }
        model.togglePause();
        if (model.mode() == EditorModel.Mode.PAUSED) {
            setStatus("Play mode paused" + suffix, UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.INFO, "Play mode paused", "Simulation is frozen. Press Play or Pause to resume.");
        } else {
            setStatus("Play mode resumed" + suffix, UiStatusBar.Tone.SUCCESS);
            toast(UiToastQueue.Level.INFO, "Play mode resumed", "Simulation is running again.");
        }
    }

    protected void performStop(String source) {
        String suffix = source == null || source.isBlank() ? "" : " (" + source + ")";
        if (model.mode() == EditorModel.Mode.EDIT) {
            setStatus("Not playing", UiStatusBar.Tone.WARNING);
            return;
        }
        model.stopPlay();
        setStatus("Stopped play mode" + suffix, UiStatusBar.Tone.INFO);
        toast(UiToastQueue.Level.INFO, "Play mode stopped", "Returned to edit mode.");
    }

    protected boolean performUndo(String source) {
        if (model.mode() != EditorModel.Mode.EDIT) {
            setStatus("Undo is only available in edit mode", UiStatusBar.Tone.WARNING);
            return false;
        }
        if (!model.undo()) {
            setStatus("Nothing to undo", UiStatusBar.Tone.WARNING);
            return false;
        }
        String description = model.history().redoDescription();
        String suffix = source == null || source.isBlank() ? "" : " (" + source + ")";
        setStatus("Undid " + (description == null ? "last action" : description) + suffix, UiStatusBar.Tone.INFO);
        toast(UiToastQueue.Level.INFO, "Undo", description == null ? "Last action undone." : description + " undone.");
        return true;
    }

    protected boolean performRedo(String source) {
        if (model.mode() != EditorModel.Mode.EDIT) {
            setStatus("Redo is only available in edit mode", UiStatusBar.Tone.WARNING);
            return false;
        }
        if (!model.redo()) {
            setStatus("Nothing to redo", UiStatusBar.Tone.WARNING);
            return false;
        }
        String description = model.history().undoDescription();
        String suffix = source == null || source.isBlank() ? "" : " (" + source + ")";
        setStatus("Redid " + (description == null ? "last action" : description) + suffix, UiStatusBar.Tone.INFO);
        toast(UiToastQueue.Level.INFO, "Redo", description == null ? "Last action restored." : description + " restored.");
        return true;
    }

    protected void newSceneFromUi() {
        if (model.mode() != EditorModel.Mode.EDIT) {
            setStatus("Stop play mode before creating a new scene", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Cannot create scene", "Stop play mode first.");
            return;
        }
        model.newScene("Scene");
        restoredTreeExpansion = null;
        treeEntries.clear();
        model.console().info("New scene created.");
        setStatus("Created a new scene", UiStatusBar.Tone.INFO);
        toast(UiToastQueue.Level.INFO, "New scene", "Created an empty scene named Scene.");
        lastUiRevision = Long.MIN_VALUE;
    }

    protected void saveToDefaultFile() {
        if (model.mode() != EditorModel.Mode.EDIT) {
            setStatus("Stop play mode before saving", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Cannot save", "Stop play mode before saving the scene.");
            return;
        }
        try {
            Path file = model.getSceneFile() != null ? model.getSceneFile() : Path.of("studio_scene.jbs");
            model.saveScene(file);
            setStatus("Saved " + file.toAbsolutePath(), UiStatusBar.Tone.SUCCESS);
            toast(UiToastQueue.Level.SUCCESS, "Scene saved", file.toAbsolutePath().toString());
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            model.console().error("Save failed: " + message);
            setStatus("Save failed: " + message, UiStatusBar.Tone.ERROR);
            toast(UiToastQueue.Level.ERROR, "Save failed", message);
        }
    }

    protected void resetViewFromUi() {
        orbitYaw = 36f;
        orbitElevation = 24f;
        orbitDistance = 12f;
        setStatus("Camera view reset", UiStatusBar.Tone.INFO);
    }

    protected void toggleThemeFromUi() {
        if (modelPanel != null && modelPanel.isGenerating()) {
            setStatus("Wait for model generation to finish before switching themes", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Model AI is generating",
                    "Wait for the current model generation to finish before switching themes.");
            return;
        }
        String next = "light".equals(themeKey) ? "dark" : "light";
        applyTheme(next);
        toast(UiToastQueue.Level.INFO, "light".equals(next) ? "Light mode enabled" : "Dark mode enabled",
                "The interface was restyled from the JavaBlocks design tokens.");
    }

    /** Rebuilds the entire Scene2D UI and skin for a different theme without losing scene state. */
    protected void applyTheme(String nextThemeKey) {
        if (modelPanel != null && modelPanel.isGenerating()) return;
        String normalized = normalizeThemeKey(nextThemeKey);
        if (normalized.equals(themeKey) && stage != null) return;
        Map<Node, Boolean> expansion = captureTreeExpansion();
        boolean hadAi = aiWindow != null && aiWindow.isVisible();
        boolean hadModelPanel = modelPanel != null && modelPanel.isOpen();
        if (paletteOverlay != null) paletteOverlay.close();
        if (modelPanel != null) modelPanel.dispose();
        modelPanel = null;
        if (stage != null) stage.dispose();
        if (skin != null) skin.dispose();
        aiWindow = null;
        paletteOverlay = null;
        toastHost = null;
        commandPalette = null;
        treeModel = null;
        treeView = null;
        statusBar = null;
        viewportModeHost = null;
        modelRunChip = null;
        modelRunLabel = null;
        materialChips.clear();
        treeEntries.clear();
        aiWindowPositioned = false;
        themeKey = normalized;
        buildSkin();
        restoredTreeExpansion = expansion;
        buildUi();
        Gdx.input.setInputProcessor(stage);
        resetTrackingForUi();
        syncUi();
        updateCamera(0f);
        if (hadAi) openAiWindow();
        if (hadModelPanel) openModelCreatorWindow();
    }

    protected void addStarterPrimitive(String mesh, String material) {
        if (model.mode() != EditorModel.Mode.EDIT) {
            setStatus("Stop play mode before adding nodes", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Cannot add node", "Stop play mode before adding objects.");
            return;
        }
        String base = "sphere".equals(mesh) ? "Sphere" : "Cube";
        String name = base;
        int suffix = 1;
        while (model.findNodeByName(name) != null) name = base + (++suffix);
        float offset = (suffix - 1) * 1.6f;
        model.addMeshNode(name, mesh, material, 2f + offset, 1f, -3f);
        setStatus("Added " + name, UiStatusBar.Tone.SUCCESS);
        toast(UiToastQueue.Level.SUCCESS, "Added " + name, mesh + " with " + materialDisplayName(material) + " material.");
    }

    protected void deleteSelectedFromUi() {
        if (model.mode() != EditorModel.Mode.EDIT) {
            setStatus("Stop play mode before deleting nodes", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Cannot delete", "Stop play mode before deleting nodes.");
            return;
        }
        Node selected = model.getSelectedNode();
        if (selected == null || selected == model.getSceneRoot()) {
            setStatus("Select a child node to delete", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Nothing to delete", "Select a node other than the scene root.");
            return;
        }
        String name = selected.getName();
        if (model.removeSelected()) {
            setStatus("Deleted " + name, UiStatusBar.Tone.INFO);
            toast(UiToastQueue.Level.INFO, "Node deleted", name + " was removed. Use Undo to restore it.");
        }
    }

    protected void applyInspector() {
        Node node = model.getSelectedNode();
        if (node == null) {
            setStatus("Select a node to edit", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "No node selected", "Choose a node in the Scene tree first.");
            return;
        }
        if (model.mode() != EditorModel.Mode.EDIT) {
            setStatus("Stop play mode before editing", UiStatusBar.Tone.WARNING);
            toast(UiToastQueue.Level.WARNING, "Editing locked", "Stop play mode to change node properties.");
            return;
        }
        try {
            float px = parseFloat(pxField, 0f);
            float py = parseFloat(pyField, 0f);
            float pz = parseFloat(pzField, 0f);
            float ry = parseFloat(rotYField, 0f);
            float sx = parseFloat(sxField, 1f);
            float sy = parseFloat(syField, 1f);
            float sz = parseFloat(szField, 1f);
            if (!Float.isFinite(px) || !Float.isFinite(py) || !Float.isFinite(pz) || !Float.isFinite(ry)
                    || !Float.isFinite(sx) || !Float.isFinite(sy) || !Float.isFinite(sz)) {
                throw new NumberFormatException("values must be finite numbers");
            }
            if (sx == 0f || sy == 0f || sz == 0f) throw new NumberFormatException("scale cannot be zero");
            String name = nameField.getText() == null ? "" : nameField.getText().trim();
            if (name.isEmpty()) throw new NumberFormatException("name cannot be empty");
            String material = materialField.getText() == null ? "" : materialField.getText().trim();

            boolean changed = false;
            if (!name.equals(node.getName())) {
                model.rename(node, name);
                changed = true;
            }
            float currentRotY = (float) Math.toDegrees(2.0 * Math.atan2(node.getTransform().rotation.y, node.getTransform().rotation.w));
            if (differs(px, node.getTransform().position.x) || differs(py, node.getTransform().position.y)
                    || differs(pz, node.getTransform().position.z)) {
                model.setPosition(node, px, py, pz);
                changed = true;
            }
            if (differs(ry, currentRotY)) {
                model.setRotationEuler(node, 0f, ry, 0f);
                changed = true;
            }
            if (differs(sx, node.getTransform().scale.x) || differs(sy, node.getTransform().scale.y)
                    || differs(sz, node.getTransform().scale.z)) {
                model.setScale(node, sx, sy, sz);
                changed = true;
            }
            if (!material.isEmpty() && !material.equals(node.getString("material", ""))) {
                model.setProperty(node, "material", material);
                changed = true;
            }
            if (!changed) {
                setStatus("No changes to apply", UiStatusBar.Tone.NEUTRAL);
                return;
            }
            setStatus("Applied changes to " + node.getName(), UiStatusBar.Tone.SUCCESS);
            toast(UiToastQueue.Level.SUCCESS, "Changes applied", node.getName() + " updated.");
            lastUiRevision = Long.MIN_VALUE;
        } catch (RuntimeException e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            setStatus("Invalid value: " + message, UiStatusBar.Tone.ERROR);
            toast(UiToastQueue.Level.ERROR, "Invalid value", message);
            model.console().error("Inspector: " + message);
        }
    }

    private static boolean differs(float a, float b) {
        return Math.abs(a - b) > 1.0e-4f;
    }

    protected void revertInspector() {
        updateInspector(model.getSelectedNode());
        setStatus("Reverted unapplied edits", UiStatusBar.Tone.NEUTRAL);
    }

    protected void toggleSelectedVisibility() {
        Node node = model.getSelectedNode();
        if (node == null || visibleBox == null) return;
        if (model.mode() != EditorModel.Mode.EDIT) {
            visibleBox.setChecked(node.isVisible());
            return;
        }
        boolean visible = visibleBox.isChecked();
        if (visible != node.isVisible()) {
            model.setVisible(node, visible);
            setStatus((visible ? "Shown " : "Hidden ") + node.getName(), UiStatusBar.Tone.INFO);
        }
    }

    private static float parseFloat(TextField field, float defaultValue) {
        String text = field.getText() == null ? "" : field.getText().trim();
        if (text.isEmpty()) return defaultValue;
        return Float.parseFloat(text);
    }

    // ---- Renderer and camera --------------------------------------------------------------------

    protected void initRenderer() {
        materials = MaterialLibrary.withDefaults();
        materials.register(PbrMaterial.gold());
        environment = new LightingEnvironment();
        environment.getSun().direction.set(-0.55f, -0.82f, -0.35f).normalize();
        environment.getSun().intensity(3.4f);
        environment.getSun().color(1.0f, 0.92f, 0.8f);
        environment.ambientIntensity = 0.24f;
        environment.iblIntensity = 1.15f;
        environment.fogDensity = 0.006f;
        environment.skyColor.set(0.025f, 0.05f, 0.13f, 1f);
        environment.horizonColor.set(0.32f, 0.38f, 0.62f, 1f);
        environment.postProcess.bloomThreshold = 0.85f;
        environment.postProcess.bloomIntensity = 0.8f;
        environment.postProcess.vignette = 0.32f;
        camera = new PerspectiveCamera(52f, 1280f, 720f);
        camera.near = 0.1f;
        camera.far = 300f;
        try {
            renderer = new LibGdxSceneRenderer(environment, materials, QualitySettings.forTier(QualityTier.HIGH));
            renderer.setShadowFocus(0f, 0.5f, 0f);
        } catch (Throwable error) {
            renderer = null;
            if (model != null) model.console().error("Renderer unavailable: " + error.getMessage());
        }
        updateCamera(0f);
    }

    protected void updateCamera(float delta) {
        if (camera == null) return;
        float yawRad = orbitYaw * MathUtils.degreesToRadians;
        float elevationRad = orbitElevation * MathUtils.degreesToRadians;
        float cx = MathUtils.cos(elevationRad) * MathUtils.sin(yawRad) * orbitDistance;
        float cy = MathUtils.sin(elevationRad) * orbitDistance;
        float cz = MathUtils.cos(elevationRad) * MathUtils.cos(yawRad) * orbitDistance;
        camera.position.set(cx, 1.5f + cy, cz);
        camera.lookAt(0f, 1.5f, 0f);
        camera.up.set(0f, 1f, 0f);
        float holeW = viewportHole != null && viewportHole.getWidth() > 10f ? viewportHole.getWidth() : Gdx.graphics.getWidth();
        float holeH = viewportHole != null && viewportHole.getHeight() > 10f ? viewportHole.getHeight() : Gdx.graphics.getHeight();
        camera.viewportWidth = holeW;
        camera.viewportHeight = holeH;
        camera.update();
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        if (model == null) return;
        totalFrames++;
        if (model.mode() == EditorModel.Mode.PLAY) model.stepPlay(delta);
        handleController(delta);
        if (modelPanel != null) modelPanel.tick(delta);
        if (toastHost != null) {
            toastHost.tick(delta);
            positionOverlays();
        }
        syncUi();
        updateCamera(delta);

        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Gdx.gl.glViewport(0, 0, width, height);
        Color canvas = theme != null ? theme.palette.canvas : new Color(0.01f, 0.015f, 0.035f, 1f);
        Gdx.gl.glClearColor(canvas.r, canvas.g, canvas.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        if (renderer != null) {
            try {
                renderer.render(model.getSceneRoot(), camera, width, height, null);
            } catch (RuntimeException e) {
                model.console().error("Render error: " + e.getMessage());
            }
        }
        stage.getViewport().apply();
        stage.act(delta);
        stage.draw();
        if (pendingStartupAction != null && totalFrames >= 3) {
            String action = pendingStartupAction;
            pendingStartupAction = null;
            performStartupAction(action);
        }
        if (studioMaxFrames > 0) {
            studioFrames++;
            int captureAt = studioScreenshotFrame > 0 ? Math.min(studioScreenshotFrame, studioMaxFrames) : Math.min(18, studioMaxFrames);
            if (studioScreenshotPath != null && !studioScreenshotSaved && studioFrames >= captureAt) {
                studioScreenshotSaved = true;
                saveStudioScreenshot(width, height);
            }
            if (studioFrames >= studioMaxFrames) Gdx.app.exit();
        }
    }

    private void performStartupAction(String action) {
        if (action == null) return;
        switch (action.trim().toLowerCase(Locale.ROOT)) {
            case "palette" -> {
                if (paletteOverlay != null) paletteOverlay.open();
            }
            case "ai" -> openAiWindow();
            case "model", "model-ai", "modelcreator" -> openModelCreatorWindow();
            case "help", "shortcuts" -> showShortcutsDialog();
            default -> {
            }
        }
    }

    protected void positionOverlays() {
        if (stage == null || toastHost == null) return;
        float width = stage.getWidth();
        float height = stage.getHeight();
        if (width <= 0f || height <= 0f) return;
        // Toasts stack upward from the bottom-left of the viewport (never covering the viewport
        // overlay row or the floating AI window on the right).
        float leftEdge = 8f + 276f + 8f + 12f;
        float bottomEdge = 8f + 30f + 8f + consolePanelHeight + 8f + 10f;
        toastHost.dock(leftEdge, bottomEdge, height - 92f);
    }

    /** Smoke-test hook: writes an upright PNG of the current framebuffer. */
    protected void saveStudioScreenshot(int width, int height) {
        captureScreenshot(studioScreenshotPath, width, height);
    }

    /** Writes an upright PNG of the current back buffer to {@code path} (verification helper). */
    protected void captureScreenshot(String path) {
        captureScreenshot(path, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
    }

    private void captureScreenshot(String path, int width, int height) {
        if (path == null) return;
        try {
            Gdx.gl.glFinish();
            Pixmap raw = Pixmap.createFromFrameBuffer(0, 0, width, height);
            Pixmap upright = new Pixmap(width, height, Pixmap.Format.RGBA8888);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) upright.drawPixel(x, y, raw.getPixel(x, height - 1 - y));
            }
            raw.dispose();
            java.io.File file = new java.io.File(path);
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            PixmapIO.writePNG(Gdx.files.absolute(file.getAbsolutePath()), upright);
            upright.dispose();
            System.out.println("JavaBlocks Studio screenshot saved: " + file.getAbsolutePath());
        } catch (RuntimeException e) {
            System.err.println("Studio screenshot failed: " + e.getMessage());
        }
    }

    // ---- View synchronisation -------------------------------------------------------------------

    private void resetTrackingForUi() {
        lastUiRevision = Long.MIN_VALUE;
        lastSelectedId = Long.MIN_VALUE;
        lastModeSignature = Long.MIN_VALUE;
        lastConsoleVersion = Long.MIN_VALUE;
        lastConsoleFilter = null;
        lastStatsText = "";
        lastSceneTitle = "";
        lastAiPromptText = null;
        lastFps = -1;
        consoleHistoryIndex = -1;
        lastModelRunChipText = "";
        lastModelRunPhase = "";
        lastModelRunSecond = -1;
        lastModelRunVisible = false;
    }

    private void syncUi() {
        if (statusBar == null || model == null) return;
        boolean editing = model.mode() == EditorModel.Mode.EDIT;
        String title = model.getSceneName() + (editing ? "" : "  [" + model.mode() + "]");
        if (!title.equals(lastSceneTitle)) {
            lastSceneTitle = title;
            sceneTitle.setText(title);
        }
        Node selected = model.getSelectedNode();
        long selectedId = selected == null ? -1L : selected.id();
        long revisionKey = (model.revision() * 31L) ^ selectedId ^ (model.mode().ordinal() * 1_000_003L);
        if (revisionKey != lastUiRevision) {
            lastUiRevision = revisionKey;
            lastSelectedId = selectedId;
            rebuildSceneTree();
            updateInspector(selected);
        }
        if (aiPromptField != null && aiPromptPlaceholder != null) {
            String promptText = aiPromptField.getText() == null ? "" : aiPromptField.getText();
            if (!promptText.equals(lastAiPromptText)) {
                lastAiPromptText = promptText;
                aiPromptPlaceholder.setVisible(promptText.isEmpty());
            }
        }
        applyModeToControls();
        updateModelRunIndicator();
        updateConsoleView();
        updateStatsView();
        updateStatusBarView();
    }

    /** Mirrors an in-flight AI model generation into the viewport chip and status bar. */
    private void updateModelRunIndicator() {
        if (modelPanel == null) return;
        boolean running = modelPanel.isGenerating();
        if (running != lastModelRunVisible) {
            lastModelRunVisible = running;
            lastModelRunSecond = -1;
            lastModelRunPhase = "";
        }
        if (modelRunChip != null) {
            if (running) {
                long elapsed = modelPanel.elapsedSeconds();
                String activity = compactModelActivity(modelPanel.currentPhaseLabel());
                String text = "MODEL AI  |  " + activity + "  |  " + elapsed + "s";
                if (!text.equals(lastModelRunChipText)) {
                    lastModelRunChipText = text;
                    modelRunLabel.setText(text);
                }
                if (!modelRunChip.isVisible()) modelRunChip.setVisible(true);
            } else if (modelRunChip.isVisible()) {
                modelRunChip.setVisible(false);
                lastModelRunChipText = "";
            }
        }
        if (running) {
            long elapsed = modelPanel.elapsedSeconds();
            String phase = modelPanel.currentPhaseLabel() == null ? "" : modelPanel.currentPhaseLabel();
            if ((int) elapsed != lastModelRunSecond || !phase.equals(lastModelRunPhase)) {
                lastModelRunSecond = (int) elapsed;
                lastModelRunPhase = phase;
                setStatus("Model AI: " + compactModelActivity(phase) + " (" + elapsed + "s)", UiStatusBar.Tone.INFO);
            }
        }
    }

    private static String compactModelActivity(String label) {
        if (label == null || label.isBlank()) return "working...";
        String text = label.replace("...", "").trim();
        return text.length() > 46 ? text.substring(0, 43) + "..." : text;
    }

    private void applyModeToControls() {
        EditorModel.Mode mode = model.mode();
        long signature = mode.ordinal();
        if (signature == lastModeSignature) return;
        lastModeSignature = signature;
        boolean editing = mode == EditorModel.Mode.EDIT;
        if (playButton != null) playButton.setDisabled(!editing);
        if (pauseButton != null) pauseButton.setDisabled(editing);
        if (stopButton != null) stopButton.setDisabled(editing);
        if (modelPanel != null) modelPanel.setEditing(editing);
        String label;
        String tone;
        UiStatusBar.Tone statusToneValue;
        switch (mode) {
            case PLAY -> {
                label = "PLAYING";
                tone = "success";
                statusToneValue = UiStatusBar.Tone.SUCCESS;
            }
            case PAUSED -> {
                label = "PAUSED";
                tone = "warning";
                statusToneValue = UiStatusBar.Tone.WARNING;
            }
            default -> {
                label = "EDIT MODE";
                tone = "accent";
                statusToneValue = UiStatusBar.Tone.ACCENT;
            }
        }
        if (viewportModeHost != null) {
            viewportModeHost.clearChildren();
            viewportModeHost.add(UiComponents.pill(skin, label, tone));
        }
        if (statusBar != null) statusBar.setMode(label, statusToneValue);
    }

    private void updateConsoleView() {
        if (consoleLines == null || consoleScroll == null) return;
        String filter = consoleFilterField == null || consoleFilterField.getText() == null ? "" : consoleFilterField.getText();
        long version = model.console().version();
        if (version == lastConsoleVersion && filter.equals(lastConsoleFilter)) return;
        lastConsoleVersion = version;
        lastConsoleFilter = filter;
        rebuildConsoleLines(filter);
    }

    private void rebuildConsoleLines(String filter) {
        consoleLines.clearChildren();
        String needle = filter.trim().toLowerCase(Locale.ROOT);
        List<EditorConsole.ConsoleLine> visible = new ArrayList<>();
        for (EditorConsole.ConsoleLine line : model.console().all()) {
            if (needle.isEmpty() || line.message().toLowerCase(Locale.ROOT).contains(needle)) visible.add(line);
        }
        if (visible.isEmpty()) {
            Label empty = UiComponents.caption(skin, needle.isEmpty() ? "No console output yet." : "No console output matches the filter.");
            consoleLines.add(empty).left().pad(2f);
        } else {
            int start = Math.max(0, visible.size() - 180);
            for (int i = start; i < visible.size(); i++) {
                EditorConsole.ConsoleLine line = visible.get(i);
                String style = switch (line.level()) {
                    case COMMAND -> "console-command";
                    case WARN -> "console-warn";
                    case ERROR -> "console-error";
                    case INFO -> "console";
                };
                String prefix = switch (line.level()) {
                    case WARN -> "! ";
                    case ERROR -> "x ";
                    default -> "";
                };
                Label row = new Label(prefix + line.message(), skin, style);
                row.setWrap(true);
                consoleLines.add(row).growX().left().padBottom(1f);
                consoleLines.row();
            }
        }
        consoleLines.invalidateHierarchy();
        consoleScroll.layout();
        consoleScroll.setScrollPercentY(1f);
        consoleScroll.updateVisualScroll();
    }

    private void updateStatsView() {
        EditorModel.SceneStats stats = model.stats();
        StringBuilder detailed = new StringBuilder();
        detailed.append("Nodes ").append(stats.nodes()).append("  |  Meshes ").append(stats.meshNodes())
                .append("  |  Scripts ").append(stats.scriptNodes())
                .append("\nECS entities ").append(stats.entities())
                .append("  |  Undo ").append(model.history().undoDepth())
                .append("  |  Redo ").append(model.history().redoDepth());
        if (renderer != null) {
            detailed.append("\nDrawn ").append(renderer.stats().renderedMeshes())
                    .append("  |  Culled ").append(renderer.stats().culledMeshes())
                    .append("  |  ").append(renderer.stats().hdrFramebuffer() ? "HDR16F" : "LDR")
                    .append("  |  Shadows ").append(renderer.stats().shadowCasters());
        }
        String text = detailed.toString();
        if (text.equals(lastStatsText)) return;
        lastStatsText = text;
        if (statsLabel != null) statsLabel.setText(text);
        if (statusBar != null) {
            statusBar.setStats("Nodes " + stats.nodes() + "  |  Meshes " + stats.meshNodes() + "  |  Scripts "
                    + stats.scriptNodes() + "  |  Undo " + model.history().undoDepth());
        }
    }

    private void updateStatusBarView() {
        if (statusBar == null) return;
        statusBar.setMessage(statusMessage, statusTone);
        String pad = controllers != null && controllers.isConnected() && controllers.activeDevice() != null
                ? controllers.activeDevice().name() : null;
        statusBar.setController(pad);
        int fps = Gdx.graphics.getFramesPerSecond();
        if (fps != lastFps) {
            lastFps = fps;
            statusBar.setFps(fps);
        }
    }

    protected void setStatus(String message, UiStatusBar.Tone tone) {
        statusMessage = message == null ? "" : message;
        statusTone = tone == null ? UiStatusBar.Tone.NEUTRAL : tone;
        if (statusBar != null) statusBar.setMessage(statusMessage, statusTone);
    }

    protected void toast(UiToastQueue.Level level, String title, String message) {
        if (toastHost != null) toastHost.show(level, title, message);
    }

    protected void toast(UiToastQueue.Level level, String title, String message, float durationSeconds) {
        if (toastHost != null) toastHost.show(level, title, message, durationSeconds);
    }

    // ---- Scene tree -----------------------------------------------------------------------------

    private Map<Node, Boolean> captureTreeExpansion() {
        Map<Node, Boolean> expansion = new IdentityHashMap<>();
        if (treeModel != null) {
            for (UiTreeModel.Entry entry : treeModel.all()) {
                if (entry.key() instanceof Node node) expansion.put(node, entry.isExpanded());
            }
        }
        return expansion;
    }

    private void rebuildSceneTree() {
        if (treeModel == null || treeView == null) return;
        Map<Node, Boolean> expansion = restoredTreeExpansion != null ? restoredTreeExpansion : captureTreeExpansion();
        restoredTreeExpansion = null;
        String filter = treeView.searchField() == null || treeView.searchField().getText() == null
                ? "" : treeView.searchField().getText();
        treeModel.clear();
        treeEntries.clear();
        Node rootNode = model.getSceneRoot();
        if (rootNode != null) appendTreeNode(rootNode, null, expansion);
        if (treeCountLabel != null) {
            int count = treeModel.size();
            treeCountLabel.setText(count + (count == 1 ? " node" : " nodes"));
        }
        treeModel.setFilter(filter);
        Node selected = model.getSelectedNode();
        if (selected != null) {
            UiTreeModel.Entry entry = treeEntries.get(selected);
            if (entry != null) {
                // Keep the selected node visible even when it was inserted programmatically (AI model, console spawn, undo).
                for (UiTreeModel.Entry ancestor = entry; ancestor != null; ancestor = ancestor.parent()) {
                    treeModel.setExpanded(ancestor, true);
                }
                treeModel.select(entry);
            }
        }
        treeView.refresh();
    }

    private void appendTreeNode(Node node, UiTreeModel.Entry parent, Map<Node, Boolean> expansion) {
        UiTreeModel.Entry entry = parent == null
                ? treeModel.addRoot(node, node.getName(), iconForNode(node), badgeForNode(node))
                : treeModel.addChild(parent, node, node.getName(), iconForNode(node), badgeForNode(node));
        treeEntries.put(node, entry);
        boolean expanded = expansion.containsKey(node) ? expansion.get(node) : true;
        treeModel.setExpanded(entry, expanded);
        for (int i = 0; i < node.getChildCount(); i++) appendTreeNode(node.getChild(i), entry, expansion);
    }

    private String iconForNode(Node node) {
        if (node == model.getSceneRoot()) return "scene";
        if (ModelSceneInstaller.MODEL_SOURCE_VALUE.equals(node.getString(ModelSceneInstaller.MODEL_SOURCE_PROPERTY, ""))) return "cube";
        if (!node.getString("script", "").isBlank()) return "code";
        if (node.getProperty("light", null) != null) return "light";
        String mesh = node.getString("mesh", "");
        if (!mesh.isBlank()) {
            return switch (mesh.toLowerCase(Locale.ROOT)) {
                case "sphere" -> "sphere";
                case "plane", "floor" -> "layers";
                default -> "cube";
            };
        }
        if (node.getChildCount() > 0) return "folder";
        return "dot";
    }

    private String badgeForNode(Node node) {
        if (node == model.getSceneRoot()) return "SCENE";
        if (ModelSceneInstaller.MODEL_SOURCE_VALUE.equals(node.getString(ModelSceneInstaller.MODEL_SOURCE_PROPERTY, ""))) return "MODEL";
        if (!node.getString("script", "").isBlank()) return "SCRIPT";
        String mesh = node.getString("mesh", "");
        if (mesh.isBlank() && node.getChildCount() > 0) return Integer.toString(node.getChildCount());
        return "";
    }

    // ---- Inspector synchronisation --------------------------------------------------------------

    private void updateInspector(Node selected) {
        if (selectionLabel == null) return;
        if (selected == null) {
            selectionLabel.setText("No selection");
            selectedMetaLabel.setText("Select a node in the Scene tree");
            for (TextField field : new TextField[]{nameField, pxField, pyField, pzField, rotYField, sxField, syField, szField, materialField}) {
                if (field != null) field.setText("");
            }
            if (visibleBox != null) visibleBox.setChecked(false);
            if (applyButton != null) applyButton.setDisabled(true);
            if (revertButton != null) revertButton.setDisabled(true);
            if (nodeSection != null) {
                nodeSection.setSummary("Nothing selected");
                transformSection.setSummary("--");
                appearanceSection.setSummary("--");
            }
            syncMaterialChips("");
            setInspectorEditable(false);
            return;
        }
        boolean editable = model.mode() == EditorModel.Mode.EDIT;
        selectionLabel.setText(selected.getName());
        String kind = describeNodeKind(selected);
        selectedMetaLabel.setText(kind + "  |  id " + selected.id() + (selected == model.getSceneRoot() ? "  |  scene root" : ""));
        if (visibleBox != null) visibleBox.setChecked(selected.isVisible());
        nameField.setText(selected.getName());
        pxField.setText(fmt(selected.getTransform().position.x));
        pyField.setText(fmt(selected.getTransform().position.y));
        pzField.setText(fmt(selected.getTransform().position.z));
        rotYField.setText(fmt((float) Math.toDegrees(2.0 * Math.atan2(selected.getTransform().rotation.y, selected.getTransform().rotation.w))));
        sxField.setText(fmt(selected.getTransform().scale.x));
        syField.setText(fmt(selected.getTransform().scale.y));
        szField.setText(fmt(selected.getTransform().scale.z));
        String material = selected.getString("material", "");
        materialField.setText(material);
        syncMaterialChips(material);
        setInspectorEditable(editable);
        if (nodeSection != null) {
            nodeSection.setSummary(kind);
            transformSection.setSummary(fmt(selected.getTransform().position.x) + ", "
                    + fmt(selected.getTransform().position.y) + ", " + fmt(selected.getTransform().position.z));
            appearanceSection.setSummary(material.isBlank() ? "No material" : materialDisplayName(material));
        }
    }

    private void setInspectorEditable(boolean editable) {
        for (TextField field : new TextField[]{nameField, pxField, pyField, pzField, rotYField, sxField, syField, szField, materialField}) {
            if (field != null) field.setDisabled(!editable);
        }
        if (visibleBox != null) visibleBox.setDisabled(!editable);
        for (MaterialChip chip : materialChips) chip.button().setDisabled(!editable);
        if (applyButton != null) applyButton.setDisabled(!editable);
        if (revertButton != null) revertButton.setDisabled(!editable);
    }

    private String describeNodeKind(Node node) {
        if (node == model.getSceneRoot()) return "Scene root";
        String mesh = node.getString("mesh", "");
        String material = node.getString("material", "");
        if (!mesh.isBlank()) return "Mesh  |  " + mesh + (material.isBlank() ? "" : "  |  " + material);
        String script = node.getString("script", "");
        if (!script.isBlank()) return "Script  |  " + script;
        if (node.getProperty("light", null) != null) return "Light";
        if (node.getChildCount() > 0) return "Group  |  " + node.getChildCount() + (node.getChildCount() == 1 ? " child" : " children");
        return "Node";
    }

    private static String fmt(float value) {
        if (Math.abs(value - Math.round(value)) < 1.0e-4f) return Integer.toString(Math.round(value));
        return String.format(Locale.ROOT, "%.3f", value);
    }

    @Override
    public void dispose() {
        disposed = true;
        if (modelPanel != null) modelPanel.dispose();
        if (controllers != null) controllers.close();
        if (aiExecutor != null) aiExecutor.shutdownNow();
        if (renderer != null) renderer.dispose();
        if (stage != null) stage.dispose();
        if (skin != null) skin.dispose();
    }
}
