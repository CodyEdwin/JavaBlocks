package com.javablocks.editor;

import java.nio.file.Path;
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
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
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
import com.javablocks.opencode.OpenCodeCliClient;
import com.javablocks.opencode.OpenCodeClient;
import com.javablocks.opencode.OpenCodeOptions;
import com.javablocks.opencode.OpenCodePromptBuilder;
import com.javablocks.opencode.OpenCodeResult;

/**
 * JavaBlocks Studio desktop editor built with Scene2D.ui. The live 3D preview renders behind the
 * translucent docking panels using {@link LibGdxSceneRenderer}; hierarchy, inspector, console,
 * undo/redo, play/pause/stop and save controls bind to {@link EditorModel}. The AI assistant window
 * is attached by {@code StudioLauncher} (OpenCode CLI powered).
 */
public class StudioApplication extends ApplicationAdapter {
    protected EditorModel model;
    protected Stage stage;
    protected Skin skin;
    protected BitmapFont font;
    protected Table sceneTreeTable;
    protected ScrollPane sceneScroll;
    protected Table rightPanel;
    protected Label sceneTitle;
    protected Label selectionLabel;
    protected Label statsLabel;
    protected Label statusLabel;
    protected Label fpsLabel;
    protected Label consoleLog;
    protected ScrollPane consoleScroll;
    protected TextField consoleInput;
    protected TextField nameField, pxField, pyField, pzField, rotYField, sxField, syField, szField, materialField;
    protected TextButton applyButton;
    protected TextButton pauseButton;
    protected TextButton playButton;
    protected Table viewportHole;
    protected OpenCodeClient openCode;
    protected ExecutorService aiExecutor;
    protected Window aiWindow;
    protected TextField aiPromptField;
    protected Label aiResponseLabel;
    protected Label aiStatusLabel;
    protected CheckBox aiAutoApproveBox;
    protected TextButton aiSendButton;
    protected volatile boolean aiBusy;
    protected boolean aiWindowPositioned;
    protected ControllerManager controllers;
    protected InputManager controllerInput;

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

    private long lastUiRevision = Long.MIN_VALUE;
    private int studioMaxFrames;
    private String studioScreenshotPath;
    private int studioFrames;
    private boolean studioScreenshotSaved;
    private long lastSelectedId = Long.MIN_VALUE;
    private long lastConsoleVersion = Long.MIN_VALUE;
    private long lastModeSignature = Long.MIN_VALUE;
    private boolean startupLogged;
    private int fpsTimer;
    private float zoomDistance = -1f;

    public StudioApplication() {
        this(new OpenCodeCliClient(OpenCodeOptions.defaults(Path.of("").toAbsolutePath())));
    }

    /** Allows tests/custom builds to inject a stub or configured AI client. */
    public StudioApplication(OpenCodeClient openCodeClient) {
        this.openCode = openCodeClient;
    }

    @Override
    public void create() {
        model = new EditorModel(NodeRegistry.defaultRegistry());
        if (starterScene) populateStarterScene();
        model.loadDiscoveredPlugins();
        Gdx.input.setInputProcessor(null);
        buildSkin();
        buildUi();
        Gdx.input.setInputProcessor(stage);
        initRenderer();
        initControllerInput();
        studioMaxFrames = Integer.getInteger("javablocks.studio.maxFrames", 0);
        studioScreenshotPath = System.getProperty("javablocks.studio.screenshot");
        lastUiRevision = Long.MIN_VALUE;
        lastConsoleVersion = Long.MIN_VALUE;
        lastSelectedId = Long.MIN_VALUE;
        syncUi();
        statusLabel.setText("Ready - right-drag viewport to orbit, scroll to zoom");
        model.console().info("JavaBlocks Studio ready. Right-drag the viewport to orbit; scroll to zoom.");
        model.console().info("Xbox One controller ready: right stick orbit, LT/RT zoom, A play/resume, Y pause, B stop, View undo, Guide redo.");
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
            if (statusLabel != null) statusLabel.setText("Controller connected: " + device.displayName());
        });
        controllers.controllerDisconnected.connect(device -> {
            if (model != null) model.console().info("Controller disconnected: " + device.displayName());
            if (statusLabel != null) statusLabel.setText("Controller disconnected");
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
                if (model.play()) {
                    statusLabel.setText("Playing an isolated copy of the scene (controller A)");
                    controllers.rumble(0.35f, 0.6f, 120);
                }
            } else if (mode == EditorModel.Mode.PAUSED) {
                model.togglePause();
                statusLabel.setText("Play mode resumed (controller A)");
                controllers.rumble(0.2f, 0.35f, 80);
            }
        }
        if (mode != EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorPause")) {
            model.togglePause();
            statusLabel.setText(model.mode() == EditorModel.Mode.PAUSED ? "Play mode paused (controller Y)" : "Play mode resumed (controller Y)");
            controllers.rumble(0.2f, 0.35f, 80);
        }
        if (mode != EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorStop")) {
            model.stopPlay();
            statusLabel.setText("Stopped play mode (controller B)");
            controllers.rumble(0.25f, 0.45f, 100);
        }
        if (mode == EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorUndo")) {
            if (model.undo()) {
                statusLabel.setText("Undo (controller View)");
                controllers.rumble(0.15f, 0.25f, 60);
            }
        }
        if (mode == EditorModel.Mode.EDIT && controllerInput.isActionJustPressed("EditorRedo")) {
            if (model.redo()) {
                statusLabel.setText("Redo (controller Guide)");
                controllers.rumble(0.15f, 0.25f, 60);
            }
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
        Node root = model.getSceneRoot();
        model.rename(root, "Studio Showcase");
        Node env = model.addNode(root, new Node("Environment"));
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

    protected void buildSkin() {
        skin = new Skin();
        font = new BitmapFont();
        font.getData().setScale(0.95f);
        skin.add("default-font", font, BitmapFont.class);

        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        Texture white = new Texture(pixmap);
        pixmap.dispose();
        white.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        skin.add("white", white);

        skin.add("default", new Label.LabelStyle(font, Color.WHITE), Label.LabelStyle.class);
        skin.add("header", new Label.LabelStyle(font, new Color(0.55f, 0.78f, 1f, 1f)), Label.LabelStyle.class);
        skin.add("title", new Label.LabelStyle(font, new Color(1f, 0.78f, 0.35f, 1f)), Label.LabelStyle.class);
        skin.add("muted", new Label.LabelStyle(font, new Color(0.62f, 0.68f, 0.78f, 1f)), Label.LabelStyle.class);

        TextButton.TextButtonStyle button = new TextButton.TextButtonStyle();
        button.font = font;
        button.fontColor = new Color(0.92f, 0.95f, 1f, 1f);
        button.up = skin.newDrawable("white", new Color(0.16f, 0.21f, 0.32f, 1f));
        button.over = skin.newDrawable("white", new Color(0.22f, 0.30f, 0.46f, 1f));
        button.down = skin.newDrawable("white", new Color(0.12f, 0.36f, 0.62f, 1f));
        button.disabled = skin.newDrawable("white", new Color(0.10f, 0.12f, 0.17f, 1f));
        button.disabledFontColor = new Color(0.45f, 0.5f, 0.58f, 1f);
        skin.add("default", button, TextButton.TextButtonStyle.class);
        TextButton.TextButtonStyle accent = new TextButton.TextButtonStyle(button);
        accent.up = skin.newDrawable("white", new Color(0.22f, 0.42f, 0.72f, 1f));
        accent.over = skin.newDrawable("white", new Color(0.28f, 0.52f, 0.86f, 1f));
        accent.down = skin.newDrawable("white", new Color(0.16f, 0.34f, 0.6f, 1f));
        skin.add("accent", accent, TextButton.TextButtonStyle.class);

        TextField.TextFieldStyle field = new TextField.TextFieldStyle();
        field.font = font;
        field.fontColor = Color.WHITE;
        field.background = skin.newDrawable("white", new Color(0.06f, 0.08f, 0.13f, 1f));
        field.focusedBackground = skin.newDrawable("white", new Color(0.09f, 0.12f, 0.2f, 1f));
        field.cursor = skin.newDrawable("white", new Color(0.55f, 0.8f, 1f, 1f));
        field.selection = skin.newDrawable("white", new Color(0.2f, 0.42f, 0.7f, 1f));
        field.messageFontColor = new Color(0.5f, 0.55f, 0.65f, 1f);
        skin.add("default", field, TextField.TextFieldStyle.class);

        ScrollPane.ScrollPaneStyle scroll = new ScrollPane.ScrollPaneStyle();
        scroll.background = skin.newDrawable("white", new Color(0.045f, 0.06f, 0.10f, 1f));
        skin.add("default", scroll, ScrollPane.ScrollPaneStyle.class);

        Window.WindowStyle window = new Window.WindowStyle(font, new Color(1f, 0.8f, 0.4f, 1f),
                skin.newDrawable("white", new Color(0.07f, 0.095f, 0.15f, 0.98f)));
        window.stageBackground = skin.newDrawable("white", new Color(0.02f, 0.03f, 0.06f, 0.45f));
        skin.add("default", window, Window.WindowStyle.class);

        CheckBox.CheckBoxStyle checkBox = new CheckBox.CheckBoxStyle();
        checkBox.font = font;
        checkBox.fontColor = new Color(0.8f, 0.85f, 0.95f, 1f);
        checkBox.checkboxOn = skin.newDrawable("white", new Color(0.25f, 0.55f, 0.9f, 1f));
        checkBox.checkboxOff = skin.newDrawable("white", new Color(0.15f, 0.18f, 0.26f, 1f));
        skin.add("default", checkBox, CheckBox.CheckBoxStyle.class);
    }

    protected TextButton button(String text, Runnable action) {
        TextButton button = new TextButton(text, skin);
        button.getLabelCell().padLeft(4f).padRight(4f);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                action.run();
            }
        });
        return button;
    }

    protected void buildUi() {
        stage = new Stage(new ScreenViewport());
        Table root = new Table();
        root.setFillParent(true);
        root.top();
        stage.addActor(root);

        // Top toolbar.
        Table top = new Table();
        top.setBackground(skin.newDrawable("white", new Color(0.055f, 0.075f, 0.12f, 0.97f)));
        Label title = new Label("JAVABLOCKS STUDIO", skin, "title");
        top.add(title).padLeft(10).padRight(14);
        sceneTitle = new Label("Untitled", skin, "muted");
        top.add(sceneTitle).width(150).left();
        top.add(button("New", () -> {
            model.newScene("Scene");
            statusLabel.setText("Created a new scene");
        })).height(32).padLeft(4);
        top.add(button("Save", this::saveToDefaultFile)).height(32).padLeft(4);
        top.add(button("Undo", () -> {
            if (!model.undo()) statusLabel.setText("Nothing to undo");
        })).height(32).padLeft(4);
        top.add(button("Redo", () -> {
            if (!model.redo()) statusLabel.setText("Nothing to redo");
        })).height(32).padLeft(4);
        top.add(button("AI Help", this::toggleAiWindow)).height(32).padRight(6);
        top.add().expandX().fillX();
        playButton = button("Play", () -> {
            if (!model.play()) statusLabel.setText("Already playing");
            else statusLabel.setText("Playing an isolated copy of the scene");
        });
        top.add(playButton).height(32).padRight(4);
        pauseButton = button("Pause", () -> {
            if (!model.togglePause()) statusLabel.setText("Not playing");
        });
        top.add(pauseButton).height(32).padRight(4);
        top.add(button("Stop", () -> {
            if (!model.stopPlay()) statusLabel.setText("Not playing");
            else statusLabel.setText("Stopped play mode");
        })).height(32).padRight(6);
        fpsLabel = new Label("FPS --", skin, "muted");
        top.add(fpsLabel).padRight(10);
        root.add(top).colspan(3).expandX().fillX().height(48f).pad(6f);
        root.row();

        // Left: scene tree and quick add controls.
        Table left = new Table();
        left.setBackground(skin.newDrawable("white", new Color(0.06f, 0.08f, 0.13f, 0.96f)));
        left.top();
        Label treeHeader = new Label("SCENE TREE", skin, "header");
        left.add(treeHeader).left().pad(10f).colspan(3);
        left.row();
        sceneTreeTable = new Table();
        sceneTreeTable.top().left();
        sceneScroll = new ScrollPane(sceneTreeTable, skin, "default");
        sceneScroll.setFadeScrollBars(false);
        sceneScroll.setScrollingDisabled(false, false);
        sceneScroll.setOverscroll(false, false);
        left.add(sceneScroll).colspan(3).expand().fill().padLeft(6f).padRight(6f);
        left.row();
        left.add(button("+ Cube", () -> addStarterPrimitive("cube", "cobalt_plastic"))).height(32f).expandX().fillX().pad(6f).padBottom(2f);
        left.add(button("+ Sphere", () -> addStarterPrimitive("sphere", "gold"))).height(32f).expandX().fillX().pad(6f).padBottom(2f);
        left.add(button("Delete", () -> {
            if (!model.removeSelected()) statusLabel.setText("Select a child node to delete");
        })).height(32f).expandX().fillX().pad(6f).padBottom(8f);
        root.add(left).width(270f).expandY().fillY().padLeft(6f).padBottom(6f);
        viewportHole = new Table();
        viewportHole.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
        viewportHole.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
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

            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                orbitDistance = MathUtils.clamp(orbitDistance + amountY * 1.1f, 4f, 36f);
                return true;
            }
        });
        root.add(viewportHole).expand().fill().padBottom(6f).padRight(6f);
        rightPanel = buildInspector();
        root.add(rightPanel).width(320f).expandY().fillY().padRight(6f).padBottom(6f);
        root.row();
        root.add(buildConsole()).colspan(3).expandX().fillX().height(168f).padLeft(6f).padRight(6f).padBottom(6f);
        buildAiWindow();
    }

    /** Builds the dockable OpenCode AI copilot window powered by the user's OpenCode subscription. */
    protected void buildAiWindow() {
        aiWindow = new Window("AI Game Builder - OpenCode", skin);
        aiWindow.setMovable(true);
        aiWindow.setResizable(false);
        aiWindow.setSize(520f, 360f);
        aiWindow.pad(10f);
        Label hint = new Label("Describe what to build. OpenCode can inspect and edit your project files using your logged-in OpenCode subscription.", skin, "muted");
        hint.setWrap(true);
        aiWindow.add(hint).colspan(2).width(480f).left().padBottom(8f);
        aiWindow.row();
        aiPromptField = new TextField("", skin);
        aiPromptField.setMessageText("e.g. Add a spinning pickup script and a row of gold coins");
        aiWindow.add(aiPromptField).colspan(2).width(480f).height(32f).padBottom(6f);
        aiWindow.row();
        aiAutoApproveBox = new CheckBox(" Auto-approve tool actions in this project", skin);
        aiAutoApproveBox.setChecked(true);
        aiWindow.add(aiAutoApproveBox).colspan(2).left().padBottom(4f);
        aiWindow.row();
        aiStatusLabel = new Label("", skin, "muted");
        aiWindow.add(aiStatusLabel).left().expandX().fillX();
        aiStatusLabel.setWrap(true);
        aiSendButton = button("Ask OpenCode", this::sendAiPrompt);
        aiWindow.add(aiSendButton).right().width(150f).height(32f).padBottom(4f);
        aiWindow.row();
        aiResponseLabel = new Label("", skin, "muted");
        aiResponseLabel.setWrap(true);
        aiResponseLabel.setAlignment(Align.topLeft);
        ScrollPane responseScroll = new ScrollPane(aiResponseLabel, skin, "default");
        responseScroll.setFadeScrollBars(false);
        responseScroll.setScrollingDisabled(true, false);
        responseScroll.setOverscroll(false, false);
        aiWindow.add(responseScroll).colspan(2).width(480f).height(170f).expand().fill();
        aiWindow.setVisible(false);
        aiWindow.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    aiWindow.setVisible(false);
                    return true;
                }
                return false;
            }
        });
        stage.addActor(aiWindow);
    }

    protected void toggleAiWindow() {
        if (aiWindow == null) return;
        boolean show = !aiWindow.isVisible();
        if (show && !aiWindowPositioned) {
            aiWindow.setPosition(Math.max(16f, stage.getWidth() - aiWindow.getWidth() - 18f), Math.max(190f, stage.getHeight() - aiWindow.getHeight() - 64f));
            aiWindowPositioned = true;
            stage.setKeyboardFocus(aiPromptField);
            if (openCode != null && !openCode.isAvailable()) {
                aiStatusLabel.setText("OpenCode CLI not found. Install OpenCode and sign in to your OpenCode Go subscription, then reopen this panel.");
            } else if (openCode != null) {
                aiStatusLabel.setText("Ready. Using your local OpenCode login (no API key stored by JavaBlocks).");
            }
        }
        aiWindow.setVisible(show);
        if (show) stage.setKeyboardFocus(aiPromptField);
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
        if (aiPromptField.getText() != null && aiPromptField.getText().trim().startsWith("/retry")) {
            request = request.substring("/retry".length()).trim();
        }
        if (request.startsWith("/new ")) {
            openCode.resetSession();
            request = request.substring("/new ".length()).trim();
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
            aiSendButton.setDisabled(false);
            if (result.success()) {
                String text = result.text() == null || result.text().isBlank() ? "(OpenCode finished without text output.)" : result.text();
                aiResponseLabel.setText(text);
                aiStatusLabel.setText("Done in " + (result.durationMillis() / 1000.0) + "s"
                        + (result.sessionId() == null ? "" : " | session " + result.sessionId())
                        + (result.costUsd() > 0 ? " | $" + String.format(java.util.Locale.ROOT, "%.4f", result.costUsd()) : ""));
                statusLabel.setText("OpenCode answered. It may have updated files in this project.");
                model.console().info("OpenCode replied (" + result.sessionId() + "): " + (text.length() > 160 ? text.substring(0, 160) + "..." : text));
            } else {
                aiResponseLabel.setText("OpenCode error: " + result.error());
                aiStatusLabel.setText("Request failed. Check that the OpenCode CLI is installed and signed in (try `opencode models`).");
                model.console().error("OpenCode: " + result.error());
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

    protected Table buildInspector() {
        Table panel = new Table();
        panel.setBackground(skin.newDrawable("white", new Color(0.06f, 0.08f, 0.13f, 0.96f)));
        panel.top();
        panel.add(new Label("INSPECTOR", skin, "header")).colspan(2).left().pad(10f);
        panel.row();
        selectionLabel = new Label("No selection", skin, "muted");
        panel.add(selectionLabel).colspan(2).left().padLeft(10f).padRight(10f).padBottom(8f).width(300f);
        panel.row();
        nameField = addField(panel, "Name");
        pxField = addField(panel, "Position X");
        pyField = addField(panel, "Position Y");
        pzField = addField(panel, "Position Z");
        rotYField = addField(panel, "Rotation Y");
        sxField = addField(panel, "Scale X");
        syField = addField(panel, "Scale Y");
        szField = addField(panel, "Scale Z");
        materialField = addField(panel, "Material");
        applyButton = button("Apply Changes", this::applyInspector);
        panel.add(applyButton).colspan(2).height(34f).expandX().fillX().pad(8f);
        panel.row();
        statsLabel = new Label("", skin, "muted");
        statsLabel.setWrap(true);
        panel.add(statsLabel).colspan(2).width(296f).left().padLeft(10f).padRight(10f).padTop(4f);
        return panel;
    }

    private TextField addField(Table panel, String label) {
        panel.add(new Label(label, skin, "muted")).left().padLeft(10f).padRight(6f).padTop(2f).padBottom(2f);
        TextField field = new TextField("", skin);
        panel.add(field).width(170f).height(28f).padRight(10f).padTop(2f).padBottom(2f);
        panel.row();
        return field;
    }

    protected Table buildConsole() {
        Table panel = new Table();
        panel.setBackground(skin.newDrawable("white", new Color(0.045f, 0.06f, 0.10f, 0.97f)));
        panel.top();
        panel.add(new Label("CONSOLE  (spawn <name> [mesh] [material] | delete <node> | play | pause | stop | save <file> | stats | help)", skin, "header"))
                .colspan(2).left().pad(8f).expandX().fillX();
        panel.row();
        statusLabel = new Label("Ready", skin, "muted");
        panel.add(statusLabel).colspan(2).left().padLeft(8f).padRight(8f).padBottom(3f).expandX().fillX();
        panel.row();
        consoleLog = new Label("", skin, "muted");
        consoleLog.setWrap(true);
        consoleLog.setAlignment(Align.topLeft);
        consoleScroll = new ScrollPane(consoleLog, skin, "default");
        consoleScroll.setFadeScrollBars(false);
        consoleScroll.setScrollingDisabled(true, false);
        consoleScroll.setOverscroll(false, false);
        panel.add(consoleScroll).colspan(2).expand().fill().padLeft(8f).padRight(8f).padBottom(4f);
        panel.row();
        consoleInput = new TextField("", skin);
        consoleInput.setMessageText("Type a console command and press Enter...");
        consoleInput.setTextFieldListener((field, c) -> {
            if (c == '\n' || c == '\r') submitConsole();
        });
        panel.add(consoleInput).colspan(2).expandX().fillX().height(30f).padLeft(8f).padRight(8f).padBottom(8f);
        return panel;
    }

    protected void submitConsole() {
        String text = consoleInput.getText();
        consoleInput.setText("");
        model.executeConsole(text);
    }

    protected void addStarterPrimitive(String mesh, String material) {
        if (model.mode() != EditorModel.Mode.EDIT) {
            statusLabel.setText("Stop play mode before adding nodes");
            return;
        }
        String base = "cube".equals(mesh) ? "Cube" : "Sphere";
        String name = base;
        int suffix = 1;
        while (model.findNodeByName(name) != null) name = base + (++suffix);
        float offset = (suffix - 1) * 1.6f;
        model.addMeshNode(name, mesh, material, 2f + offset, 1f, -3f);
        statusLabel.setText("Added " + name);
    }

    protected void saveToDefaultFile() {
        if (model.mode() != EditorModel.Mode.EDIT) {
            statusLabel.setText("Stop play mode before saving");
            return;
        }
        try {
            Path file = model.getSceneFile() != null ? model.getSceneFile() : Path.of("studio_scene.jbs");
            model.saveScene(file);
            statusLabel.setText("Saved " + file.toAbsolutePath());
        } catch (Exception e) {
            model.console().error("Save failed: " + e.getMessage());
            statusLabel.setText("Save failed: " + e.getMessage());
        }
    }

    protected void applyInspector() {
        Node node = model.getSelectedNode();
        if (node == null) {
            statusLabel.setText("Select a node to edit");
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
            if (sx == 0f || sy == 0f || sz == 0f) throw new NumberFormatException("scale cannot be zero");
            if (!nameField.getText().trim().isEmpty()) model.rename(node, nameField.getText().trim());
            model.setPosition(node, px, py, pz);
            model.setRotationEuler(node, 0f, ry, 0f);
            model.setScale(node, sx, sy, sz);
            if (!materialField.getText().trim().isEmpty()) model.setProperty(node, "material", materialField.getText().trim());
            statusLabel.setText("Applied changes to " + node.getName());
            lastUiRevision = Long.MIN_VALUE;
        } catch (RuntimeException e) {
            statusLabel.setText("Invalid value: " + e.getMessage());
            model.console().error("Inspector: " + e.getMessage());
        }
    }

    private static float parseFloat(TextField field, float defaultValue) {
        String text = field.getText() == null ? "" : field.getText().trim();
        if (text.isEmpty()) return defaultValue;
        return Float.parseFloat(text);
    }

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
        if (model.mode() == EditorModel.Mode.PLAY) model.stepPlay(delta);
        handleController(delta);
        syncUi();
        updateCamera(delta);

        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Gdx.gl.glViewport(0, 0, width, height);
        Gdx.gl.glClearColor(0.01f, 0.015f, 0.035f, 1f);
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
        if (studioMaxFrames > 0) {
            studioFrames++;
            if (studioScreenshotPath != null && !studioScreenshotSaved && studioFrames >= Math.min(18, studioMaxFrames)) {
                studioScreenshotSaved = true;
                saveStudioScreenshot(width, height);
            }
            if (studioFrames >= studioMaxFrames) Gdx.app.exit();
        }
    }

    /** Smoke-test hook: writes an upright PNG of the current framebuffer. */
    protected void saveStudioScreenshot(int width, int height) {
        try {
            Gdx.gl.glFinish();
            Pixmap raw = Pixmap.createFromFrameBuffer(0, 0, width, height);
            Pixmap upright = new Pixmap(width, height, Pixmap.Format.RGBA8888);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) upright.drawPixel(x, y, raw.getPixel(x, height - 1 - y));
            }
            raw.dispose();
            java.io.File file = new java.io.File(studioScreenshotPath);
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            PixmapIO.writePNG(Gdx.files.absolute(file.getAbsolutePath()), upright);
            upright.dispose();
            System.out.println("JavaBlocks Studio screenshot saved: " + file.getAbsolutePath());
        } catch (RuntimeException e) {
            System.err.println("Studio screenshot failed: " + e.getMessage());
        }
    }

    private void syncUi() {
        if (sceneTitle == null) return;
        sceneTitle.setText(model.getSceneName() + (model.mode() == EditorModel.Mode.EDIT ? "" : "  [" + model.mode() + "]"));
        Node selected = model.getSelectedNode();
        long selectedId = selected == null ? -1L : selected.id();
        long revisionKey = (model.revision() * 31L) ^ selectedId ^ (model.mode().ordinal() * 1_000_003L);
        if (revisionKey != lastUiRevision) {
            rebuildSceneTree();
            updateInspector(selected);
            lastUiRevision = revisionKey;
            lastSelectedId = selectedId;
            if (playButton != null) {
                playButton.setDisabled(model.mode() != EditorModel.Mode.EDIT);
                pauseButton.setDisabled(model.mode() == EditorModel.Mode.EDIT);
            }
        }
        long consoleVersion = model.console().version();
        if (consoleVersion != lastConsoleVersion) {
            lastConsoleVersion = consoleVersion;
            StringBuilder sb = new StringBuilder();
            for (EditorConsole.ConsoleLine line : model.console().all()) sb.append(line).append('\n');
            consoleLog.setText(sb.toString());
            consoleScroll.layout();
            consoleScroll.setScrollPercentY(1f);
        }
        EditorModel.SceneStats stats = model.stats();
        statsLabel.setText("Nodes " + stats.nodes() + " | Meshes " + stats.meshNodes() + " | Scripts " + stats.scriptNodes()
                + "\nECS entities " + stats.entities() + " | Undo " + model.history().undoDepth() + " | Redo " + model.history().redoDepth()
                + (renderer != null ? "\n" + renderer.stats().renderedMeshes() + " drawn / " + renderer.stats().culledMeshes() + " culled | "
                + (renderer.stats().hdrFramebuffer() ? "HDR16F" : "LDR") + " | shadows " + renderer.stats().shadowCasters() : ""));
        String pad = controllers != null && controllers.isConnected() ? " | PAD: " + shortDeviceName(controllers.activeDevice().name()) : "";
        fpsLabel.setText("FPS " + Gdx.graphics.getFramesPerSecond() + pad);
    }

    private static String shortDeviceName(String name) {
        if (name == null || name.isBlank()) return "Gamepad";
        return name.length() > 18 ? name.substring(0, 18) + "..." : name;
    }

    private void rebuildSceneTree() {
        sceneTreeTable.clearChildren();
        sceneTreeTable.top().left();
        Node root = model.getSceneRoot();
        if (root != null) appendTreeRow(root, 0);
        sceneTreeTable.invalidateHierarchy();
    }

    private void appendTreeRow(Node node, int depth) {
        boolean selected = node == model.getSelectedNode();
        String prefix = "  ".repeat(Math.min(depth, 8)) + (depth == 0 ? "" : "|- ") + (selected ? "[x] " : "") + node.getName();
        TextButton row = new TextButton(prefix, skin);
        if (selected) row.getLabel().setColor(new Color(1f, 0.82f, 0.42f, 1f));
        if (depth == 0) row.getLabel().setColor(new Color(0.62f, 0.82f, 1f, 1f));
        row.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                model.select(node);
            }
        });
        sceneTreeTable.add(row).height(27f).expandX().fillX().padTop(1f);
        sceneTreeTable.row();
        for (int i = 0; i < node.getChildCount(); i++) appendTreeRow(node.getChild(i), depth + 1);
    }

    private void updateInspector(Node selected) {
        if (selected == null) {
            selectionLabel.setText("No selection - click a node in the scene tree");
            for (TextField field : new TextField[]{nameField, pxField, pyField, pzField, rotYField, sxField, syField, szField, materialField}) {
                field.setText("");
            }
            applyButton.setDisabled(true);
            return;
        }
        selectionLabel.setText(selected.getName() + "  (id " + selected.id() + ")");
        applyButton.setDisabled(model.mode() != EditorModel.Mode.EDIT);
        nameField.setText(selected.getName());
        pxField.setText(fmt(selected.getTransform().position.x));
        pyField.setText(fmt(selected.getTransform().position.y));
        pzField.setText(fmt(selected.getTransform().position.z));
        rotYField.setText(fmt((float) Math.toDegrees(2.0 * Math.atan2(selected.getTransform().rotation.y, selected.getTransform().rotation.w))));
        sxField.setText(fmt(selected.getTransform().scale.x));
        syField.setText(fmt(selected.getTransform().scale.y));
        szField.setText(fmt(selected.getTransform().scale.z));
        materialField.setText(selected.getString("material", ""));
    }

    private static String fmt(float value) {
        if (Math.abs(value - Math.round(value)) < 1.0e-4f) return Integer.toString(Math.round(value));
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }

    @Override
    public void dispose() {
        if (controllers != null) controllers.close();
        if (aiExecutor != null) aiExecutor.shutdownNow();
        if (renderer != null) renderer.dispose();
        if (stage != null) stage.dispose();
        if (skin != null) skin.dispose();
    }
}
