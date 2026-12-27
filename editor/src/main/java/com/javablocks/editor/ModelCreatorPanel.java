package com.javablocks.editor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.ImageTextButton;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextArea;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Scaling;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.javablocks.ExportResult;
import com.javablocks.modelcreator.mesh.QualityReport;
import com.javablocks.modelcreator.opencode.AiStreamEvent;
import com.javablocks.modelcreator.opencode.ModelGenerationListener;
import com.javablocks.modelcreator.opencode.ModelGenerationResult;
import com.javablocks.modelcreator.opencode.OpenCodeClient;
import com.javablocks.modelcreator.opencode.OpenCodeOptions;
import com.javablocks.modelcreator.workspace.ModelBuild;
import com.javablocks.modelcreator.workspace.ModelEntry;
import com.javablocks.modelcreator.workspace.ModelGenerationService;
import com.javablocks.modelcreator.workspace.ModelWorkspace;
import com.javablocks.ui.UiComponents;
import com.javablocks.ui.UiStatusBar;
import com.javablocks.ui.UiTheme;

/**
 * Studio's AI Model Creator window: prompt-to-model generation through the local OpenCode CLI with
 * a live, streaming activity log and a persistent running indicator (animated spinner, phase
 * label, progress bar, elapsed time, token/cost totals), plus a model library, quality report and
 * "Add to Scene" workflow. All AI and mesh work runs off the GL thread; listener callbacks are
 * marshalled to the GL thread through a queue drained by {@link #tick(float)}.
 */
public final class ModelCreatorPanel {
    /** Factory for OpenCode clients (allows tests/verification to inject a streaming fake). */
    @FunctionalInterface
    public interface ClientFactory {
        OpenCodeClient create(OpenCodeOptions options);
    }

    /** Hooks back into Studio for scene insertion and status/console/toast reporting. */
    public interface Listener {
        /** Inserts the model into the Studio scene; returns true when it was added (edit mode). */
        boolean addModelToScene(ModelBuild build, ExportResult export);

        /** Called on the GL thread when a generation run finishes (success or failure). */
        void onGenerationFinished(ModelGenerationResult result, ModelBuild build, ExportResult export, boolean added);

        /** Milestone/warning line for the Studio console. */
        default void onConsole(String message, UiStatusBar.Tone tone) {
        }
    }

    private enum LogKind { INFO, PHASE, AI, THINKING, TOOL, STEP, WAITING, WARNING, ERROR, SUCCESS, RAW }

    private static final int MAX_LOG_LINES = 600;
    private static final int MAX_STREAM_ROW_CHARS = 4000;
    private static final String LOG_PLACEHOLDER = "AI output streams here during generation: assistant messages, tool calls, step tokens/cost and progress phases.";

    private final Skin skin;
    private final UiTheme theme;
    private final Stage stage;
    private final ModelWorkspace workspace;
    private final ClientFactory clientFactory;
    private final Listener listener;
    private final Window window;
    private final ConcurrentLinkedQueue<Runnable> uiQueue = new ConcurrentLinkedQueue<>();
    private final ExecutorService executor;
    private final Map<String, StreamRow> streamRows = new HashMap<>();
    private final List<String> logHistory = new ArrayList<>();

    private TextArea promptArea;
    private Table promptPlaceholder;
    private TextField nameField;
    private TextField modelField;
    private CheckBox refineCheck;
    private ImageTextButton generateButton;
    private TextButton cancelButton;
    private ImageTextButton addButton;
    private ImageButton refreshButton;
    private ImageTextButton clearLogButton;
    private Image statusSpinner;
    private Label statusLabel;
    private Label elapsedLabel;
    private Label tokenSummaryLabel;
    private ProgressBar progressBar;
    private Table runningHost;
    private Table libraryTable;
    private Label libraryCountLabel;
    private Label qualityLabel;
    private ScrollPane qualityScroll;
    private Table logTable;
    private ScrollPane logScroll;
    private Label workspaceLabel;
    private Label logPlaceholder;
    private Table leftContent;

    private boolean generating;
    private boolean cancelRequested;
    private OpenCodeClient activeClient;
    private boolean editing = true;
    private boolean positioned;
    private boolean probed;
    private volatile String currentPhaseId = "idle";
    private volatile String phaseDisplay = "Idle - describe a model and press Generate.";
    private volatile float targetProgress;
    private float displayProgress;
    private long runStartNanos;
    private int totalInputTokens;
    private int totalOutputTokens;
    private int totalReasoningTokens;
    private double totalCostUsd;
    private double lastStepCostUsd;
    private String sessionId = "";
    private String selectedSlug;
    private ModelBuild selectedBuild;
    private ExportResult selectedExport;
    private int libraryEntryCount;
    private String lastPromptText = "";
    private boolean logDirty;

    private static final class StreamRow {
        final Label label;
        final int historyIndex;
        final String prefix;
        final LogKind kind;

        StreamRow(Label label, int historyIndex, String prefix, LogKind kind) {
            this.label = label;
            this.historyIndex = historyIndex;
            this.prefix = prefix;
            this.kind = kind;
        }
    }

    public ModelCreatorPanel(Skin skin, Stage stage, ModelWorkspace workspace, ClientFactory clientFactory, Listener listener) {
        if (skin == null || stage == null || workspace == null || clientFactory == null || listener == null) {
            throw new IllegalArgumentException("skin, stage, workspace, clientFactory and listener are required");
        }
        this.skin = skin;
        this.theme = UiComponents.theme(skin);
        this.stage = stage;
        this.workspace = workspace;
        this.clientFactory = clientFactory;
        this.listener = listener;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "javablocks-model-ai");
            thread.setDaemon(true);
            return thread;
        });
        this.window = UiComponents.window(skin, "AI Model Creator");
        this.window.setResizable(false);
        this.window.setVisible(false);
        buildUi();
        this.window.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    close();
                    return true;
                }
                return false;
            }
        });
        stage.addActor(window);
        updateActionButtons();
    }

    // ---- UI construction ------------------------------------------------------------------------

    private void buildUi() {
        Table headerRow = new Table();
        headerRow.left();
        headerRow.add(UiComponents.icon(skin, "sparkles", theme.palette.accentOnSurface, 18f)).size(20f).padRight(8f).padTop(1f);
        Label hint = UiComponents.wrappedMuted(skin, "Describe a 3D model. OpenCode writes the recipe, compiles real geometry, scores it and adds it to your scene - watch every AI message stream live below.");
        headerRow.add(hint).growX().minWidth(0f);
        ImageButton close = UiComponents.iconButton(skin, "close", "Close (Esc)", this::close);
        headerRow.add(close).size(30f).padLeft(8f);
        window.add(headerRow).growX().padBottom(8f);
        window.row();

        Table body = new Table();
        body.top();

        // ---- Left column: prompt + controls + status + library + quality ----------------------
        leftContent = new Table();
        leftContent.top().left();

        leftContent.add(sectionCaption("PROMPT")).left().padBottom(2f);
        leftContent.row();
        promptArea = new TextArea("", skin, "default");
        promptArea.setMessageText("");
        promptArea.setFocusTraversal(false);
        Stack promptStack = new Stack(promptArea, buildPromptPlaceholder());
        leftContent.add(promptStack).growX().height(76f).padBottom(5f);
        leftContent.row();

        Table fields = new Table();
        Table nameCol = new Table();
        nameCol.add(sectionCaption("NAME (OPTIONAL)")).left().padBottom(2f);
        nameCol.row();
        nameField = UiComponents.field(skin, "default", "e.g. Arcane Blade");
        nameCol.add(nameField).height(30f).growX();
        Table modelCol = new Table();
        modelCol.add(sectionCaption("MODEL (OPTIONAL)")).left().padBottom(2f);
        modelCol.row();
        modelField = UiComponents.field(skin, "default", "OpenCode default");
        modelCol.add(modelField).height(30f).growX();
        fields.add(nameCol).growX().minWidth(0f).padRight(6f);
        fields.add(modelCol).growX().minWidth(0f);
        leftContent.add(fields).growX().padBottom(5f);
        leftContent.row();

        refineCheck = new CheckBox(" AAA critique + refine pass (2-pass)", skin);
        refineCheck.setChecked(true);
        leftContent.add(refineCheck).left().padBottom(6f);
        leftContent.row();

        Table actionRow = new Table();
        generateButton = UiComponents.primaryButton(skin, "Generate Model with AI", "sparkles", this::generateFromPrompt);
        actionRow.add(generateButton).growX().height(38f).padRight(6f);
        cancelButton = UiComponents.secondaryButton(skin, "Cancel", this::cancelGeneration);
        cancelButton.setDisabled(true);
        actionRow.add(cancelButton).width(88f).height(38f);
        leftContent.add(actionRow).growX().padBottom(6f);
        leftContent.row();

        // Status / progress card.
        Table progressCard = new Table();
        progressCard.setBackground(skin.getDrawable("card"));
        progressCard.pad(7f, 9f, 7f, 9f);
        progressCard.left();
        statusSpinner = UiComponents.icon(skin, "loader", theme.palette.accentOnSurface, 16f);
        statusSpinner.setSize(16f, 16f);
        statusSpinner.setOrigin(Align.center);
        statusSpinner.setVisible(false);
        progressCard.add(statusSpinner).size(16f).padRight(7f).top().padTop(2f);
        statusLabel = new Label("Idle - describe a model and press Generate.", skin, "body");
        statusLabel.setColor(theme.palette.textSecondary);
        statusLabel.setWrap(true);
        progressCard.add(statusLabel).growX().left().minWidth(0f);
        progressCard.row();
        progressBar = new ProgressBar(0f, 1f, 0.001f, false, skin, "default");
        progressBar.setValue(0f);
        progressBar.setAnimateDuration(0f);
        progressCard.add(progressBar).colspan(2).growX().height(8f).padTop(6f);
        progressCard.row();
        Table metaRow = new Table();
        tokenSummaryLabel = new Label("Tokens 0 in / 0 out  |  $0.0000", skin, "caption");
        tokenSummaryLabel.setColor(theme.palette.textMuted);
        elapsedLabel = new Label("0.0s", skin, "caption");
        elapsedLabel.setColor(theme.palette.textMuted);
        metaRow.add(tokenSummaryLabel).left().growX();
        metaRow.add(elapsedLabel).right().minWidth(42f);
        progressCard.add(metaRow).colspan(2).growX().padTop(3f);
        leftContent.add(progressCard).growX().padBottom(8f);
        leftContent.row();

        // Model library.
        Table libraryHeader = new Table();
        libraryHeader.left();
        libraryHeader.add(sectionCaption("MODEL LIBRARY")).padRight(6f);
        libraryCountLabel = new Label("0 models", skin, "caption");
        libraryCountLabel.setColor(theme.palette.textMuted);
        libraryHeader.add(libraryCountLabel);
        libraryHeader.add().expandX().fillX();
        leftContent.add(libraryHeader).growX().padBottom(3f);
        leftContent.row();
        libraryTable = new Table();
        libraryTable.top().left();
        ScrollPane libraryScroll = new ScrollPane(libraryTable, skin);
        libraryScroll.setFadeScrollBars(false);
        libraryScroll.setScrollingDisabled(true, false);
        libraryScroll.setOverscroll(false, false);
        leftContent.add(libraryScroll).growX().height(76f).padBottom(4f);
        leftContent.row();
        Table addRow = new Table();
        addButton = UiComponents.iconTextButton(skin, "Add Selected to Scene", "plus", "secondary", this::addSelectedToScene);
        addRow.add(addButton).height(32f).growX().padRight(4f);
        refreshButton = UiComponents.iconButton(skin, "refresh", "Refresh model library", this::refreshLibrary);
        addRow.add(refreshButton).size(32f);
        leftContent.add(addRow).growX().padBottom(8f);
        leftContent.row();

        // Quality report.
        leftContent.add(sectionCaption("QUALITY REPORT")).left().padBottom(2f);
        leftContent.row();
        qualityLabel = new Label("Generate or select a model to see its AAA quality report.", skin, "caption");
        qualityLabel.setColor(theme.palette.textSecondary);
        qualityLabel.setWrap(true);
        qualityLabel.setAlignment(Align.topLeft);
        qualityScroll = new ScrollPane(qualityLabel, skin);
        qualityScroll.setFadeScrollBars(false);
        qualityScroll.setScrollingDisabled(true, false);
        qualityScroll.setOverscroll(false, false);
        leftContent.add(qualityScroll).growX().height(76f);
        leftContent.row();

        ScrollPane leftScroll = new ScrollPane(leftContent, skin);
        leftScroll.setFadeScrollBars(false);
        leftScroll.setScrollingDisabled(true, false);
        leftScroll.setOverscroll(false, false);

        // ---- Right column: live AI activity log -----------------------------------------------
        Table right = new Table();
        right.top();
        Table logHeader = new Table();
        logHeader.left();
        logHeader.add(sectionCaption("LIVE AI ACTIVITY")).padRight(8f);
        runningHost = new Table();
        logHeader.add(runningHost).padRight(2f);
        logHeader.add().expandX().fillX();
        clearLogButton = UiComponents.toolButton(skin, "Clear Log", "trash", this::clearLogFromUi);
        logHeader.add(clearLogButton).height(28f);
        right.add(logHeader).growX().padBottom(4f);
        right.row();

        logTable = new Table();
        logTable.top().left();
        logScroll = new ScrollPane(logTable, skin);
        logScroll.setFadeScrollBars(false);
        logScroll.setScrollingDisabled(true, false);
        logScroll.setOverscroll(false, false);
        Table logFrame = new Table();
        logFrame.setBackground(skin.getDrawable("console-field"));
        logFrame.top().left();
        logFrame.add(logScroll).grow();
        right.add(logFrame).grow().padBottom(4f);
        right.row();
        workspaceLabel = new Label("Workspace: " + workspace.root(), skin, "caption");
        workspaceLabel.setColor(theme.palette.textMuted);
        workspaceLabel.setEllipsis(true);
        right.add(workspaceLabel).growX().left();

        body.add(leftScroll).width(346f).growY().padRight(10f);
        body.add(right).grow();
        window.add(body).grow();
        window.row();

        resetLogTable();
        refreshRunningPill();
        refreshLibrary();
        updateActionButtons();
    }

    private Table buildPromptPlaceholder() {
        promptPlaceholder = new Table();
        promptPlaceholder.left().top();
        promptPlaceholder.setTouchable(Touchable.disabled);
        Label label = new Label("e.g. A legendary arcane crystal sword: layered runic blade, glowing cyan fuller, ornate gold filigree crossguard and faceted crystal pommel.",
                skin, "muted");
        label.setColor(theme.palette.textMuted);
        label.setWrap(true);
        promptPlaceholder.add(label).growX().left().minWidth(0f).padLeft(11f).padTop(8f).padRight(8f);
        return promptPlaceholder;
    }

    private Label sectionCaption(String text) {
        Label label = new Label(text, skin, "caption");
        label.setColor(theme.palette.textSecondary);
        return label;
    }

    private void refreshRunningPill() {
        if (runningHost == null) return;
        runningHost.clearChildren();
        if (generating) {
            Table pill = UiComponents.pill(skin, "RUNNING", "info");
            runningHost.add(pill);
        } else {
            runningHost.add(UiComponents.pill(skin, "IDLE", "neutral"));
        }
    }

    // ---- Public control ------------------------------------------------------------------------

    public Window window() {
        return window;
    }

    public boolean isOpen() {
        return window != null && window.isVisible();
    }

    public boolean isGenerating() {
        return generating;
    }

    public String currentPhaseId() {
        return currentPhaseId;
    }

    public String currentPhaseLabel() {
        return phaseDisplay;
    }

    public float progressValue() {
        return displayProgress;
    }

    public long elapsedSeconds() {
        return generating ? (System.nanoTime() - runStartNanos) / 1_000_000_000L : 0L;
    }

    public int logLineCount() {
        return logHistory.size();
    }

    public String logText() {
        return String.join("\n", logHistory);
    }

    public ModelBuild selectedBuild() {
        return selectedBuild;
    }

    public String selectedSlug() {
        return selectedSlug;
    }

    public int libraryEntryCount() {
        return libraryEntryCount;
    }

    public String qualityText() {
        return qualityLabel == null ? "" : qualityLabel.getText().toString();
    }

    public TextArea promptArea() {
        return promptArea;
    }

    public TextField nameField() {
        return nameField;
    }

    public TextField modelField() {
        return modelField;
    }

    public CheckBox refineCheck() {
        return refineCheck;
    }

    public ImageTextButton generateButton() {
        return generateButton;
    }

    public TextButton cancelButton() {
        return cancelButton;
    }

    public ImageTextButton addButton() {
        return addButton;
    }

    /** True once the user has asked to cancel the current generation run. */
    public boolean isCancelling() {
        return cancelRequested;
    }

    public ProgressBar progressBar() {
        return progressBar;
    }

    public Image statusSpinner() {
        return statusSpinner;
    }

    public Label statusLabel() {
        return statusLabel;
    }

    public Table runningHost() {
        return runningHost;
    }

    public void setEditing(boolean editing) {
        this.editing = editing;
        updateActionButtons();
    }

    public void toggle() {
        if (isOpen()) close();
        else open();
    }

    /** Shows the window, sizes/positions it within the stage and focuses the prompt when empty. */
    public void open() {
        float stageW = stage.getWidth() > 0f ? stage.getWidth() : 1440f;
        float stageH = stage.getHeight() > 0f ? stage.getHeight() : 900f;
        float width = Math.min(920f, Math.max(700f, stageW - 120f));
        float height = Math.min(680f, Math.max(520f, stageH - 110f));
        window.setSize(width, height);
        if (!positioned) {
            float x = Math.max(16f, (stageW - width) * 0.5f);
            float y = Math.max(38f, stageH - height - 80f);
            window.setPosition(Math.min(x, Math.max(16f, stageW - width - 16f)), y);
            positioned = true;
        } else {
            float maxX = Math.max(8f, stageW - width - 8f);
            float maxY = Math.max(8f, stageH - height - 8f);
            window.setPosition(Math.max(8f, Math.min(window.getX(), maxX)), Math.max(8f, Math.min(window.getY(), maxY)));
        }
        window.setVisible(true);
        if (!probed) probeOpenCode();
        if (promptArea.getText() == null || promptArea.getText().isEmpty()) stage.setKeyboardFocus(promptArea);
        scrollLogBottom();
    }

    public void close() {
        if (window == null) return;
        window.setVisible(false);
        if (stage.getKeyboardFocus() != null && stage.getKeyboardFocus() != stage.getRoot()) stage.setKeyboardFocus(null);
    }

    public void focusPrompt() {
        if (!isOpen()) open();
        stage.setKeyboardFocus(promptArea);
    }

    /** Call every frame on the GL thread; drains queued AI events and animates the running indicator. */
    public void tick(float delta) {
        Runnable runnable;
        int guard = 0;
        while ((runnable = uiQueue.poll()) != null && guard++ < 400) runnable.run();
        String text = promptArea.getText() == null ? "" : promptArea.getText();
        if (!text.equals(lastPromptText)) {
            lastPromptText = text;
            promptPlaceholder.setVisible(text.isEmpty());
        }
        if (generating) {
            long elapsedMs = (System.nanoTime() - runStartNanos) / 1_000_000L;
            elapsedLabel.setText(String.format(Locale.ROOT, "%.1fs", elapsedMs / 1000.0));
            statusSpinner.setRotation((statusSpinner.getRotation() - delta * 360f) % 360f);
            displayProgress += (targetProgress - displayProgress) * Math.min(1f, Math.max(0f, delta) * 7f);
            if (Math.abs(targetProgress - displayProgress) < 0.0015f) displayProgress = targetProgress;
            progressBar.setValue(displayProgress);
        }
        if (logDirty) {
            logDirty = false;
            scrollLogBottom();
        }
    }

    public void dispose() {
        if (generating && activeClient != null) activeClient.cancel();
        generating = false;
        cancelRequested = false;
        activeClient = null;
        executor.shutdownNow();
    }

    // ---- Generation flow -----------------------------------------------------------------------

    private void probeOpenCode() {
        probed = true;
        try {
            OpenCodeClient client = clientFactory.create(buildOptions(""));
            if (client != null && client.isAvailable()) {
                appendLog(LogKind.INFO, "OpenCode CLI ready. Leaving Model blank uses your OpenCode default model (the same model your OpenCode sessions use); inference uses your local OpenCode login/subscription (no API keys stored).");
            } else {
                appendLog(LogKind.WARNING, "OpenCode CLI not found ('" + buildOptions("").executable()
                        + "'). Install OpenCode and sign in to your OpenCode Go subscription to enable AI generation.");
            }
        } catch (RuntimeException e) {
            appendLog(LogKind.WARNING, "Could not check OpenCode CLI: " + e.getMessage());
        }
        logDirty = true;
    }

    private OpenCodeOptions buildOptions(String modelRef) {
        OpenCodeOptions options = OpenCodeOptions.defaults(workspace.root());
        String bin = System.getProperty("javablocks.opencode.bin");
        if (bin == null || bin.isBlank()) bin = System.getenv("JAVABLOCKS_OPENCODE_BIN");
        if (bin == null || bin.isBlank()) bin = System.getenv("MODELCREATOR_OPENCODE_BIN");
        if (bin != null && !bin.isBlank()) options.executable(bin.trim());
        if (modelRef != null && !modelRef.isBlank()) options.model(modelRef.trim());
        options.title("javablocks-model-ai");
        options.autoApprove(true);
        options.timeoutSeconds(Integer.getInteger("javablocks.model.timeoutSeconds", 1800));
        return options;
    }

    /** Starts an AI model generation run for the current prompt (single-flight). */
    public void generateFromPrompt() {
        if (generating) return;
        if (!editing) {
            appendLog(LogKind.WARNING, "Stop play mode before generating a model into the scene.");
            logDirty = true;
            return;
        }
        final String prompt = promptArea.getText() == null ? "" : promptArea.getText().trim();
        if (prompt.isEmpty()) {
            statusLabel.setText("Describe the model you want first.");
            appendLog(LogKind.WARNING, "Enter a prompt describing the 3D model you want to create.");
            stage.setKeyboardFocus(promptArea);
            logDirty = true;
            return;
        }
        final String nameHint = nameField.getText() == null ? "" : nameField.getText().trim();
        final String modelRef = modelField.getText() == null ? "" : modelField.getText().trim();
        final boolean refine = refineCheck.isChecked();
        final OpenCodeOptions options = buildOptions(modelRef);
        OpenCodeClient client;
        try {
            client = clientFactory.create(options);
        } catch (RuntimeException e) {
            String message = "Could not create OpenCode client: " + e.getMessage();
            appendLog(LogKind.ERROR, message);
            listener.onConsole("Model AI: " + message, UiStatusBar.Tone.ERROR);
            logDirty = true;
            return;
        }
        if (client == null || !client.isAvailable()) {
            String message = "OpenCode CLI not found ('" + options.executable()
                    + "'). Install OpenCode and sign in to your OpenCode Go subscription (or set JAVABLOCKS_OPENCODE_BIN).";
            appendLog(LogKind.ERROR, message);
            statusLabel.setText("OpenCode CLI not available.");
            listener.onConsole("Model AI: " + message, UiStatusBar.Tone.ERROR);
            logDirty = true;
            return;
        }
        final OpenCodeClient runClient = client;
        activeClient = runClient;
        cancelRequested = false;
        beginGenerationUi(prompt, nameHint, modelRef, refine);
        executor.submit(() -> {
            ModelGenerationResult result;
            String slug = null;
            ModelBuild build = null;
            ExportResult export = null;
            Throwable exportError = null;
            try {
                ModelGenerationService service = new ModelGenerationService(workspace, runClient, refine);
                result = service.generate(prompt, nameHint.isEmpty() ? null : nameHint, refine, listenerAdapter());
                if (result.success()) {
                    slug = slugOf(result.recipeFile());
                    final String exportLabel = "Pass complete. Exporting JavaBlocks bundle (OBJ, MTL, .jbmodel.json, .jbs)...";
                    uiQueue.add(() -> enterPhase("exporting", exportLabel, 0.95f));
                    try {
                        build = workspace.build(slug);
                        export = workspace.export(slug);
                    } catch (Throwable t) {
                        exportError = t;
                    }
                }
            } catch (Throwable t) {
                result = ModelGenerationResult.failure(t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage(),
                        null, null, null);
            }
            final ModelGenerationResult finalResult = result;
            final String finalSlug = slug;
            final ModelBuild finalBuild = build;
            final ExportResult finalExport = export;
            final Throwable finalError = exportError;
            uiQueue.add(() -> finishGenerationOnUi(finalResult, finalSlug, finalBuild, finalExport, finalError));
        });
    }

    private ModelGenerationListener listenerAdapter() {
        return new ModelGenerationListener() {
            @Override
            public void onPhase(String phaseId, String label, float progress) {
                uiQueue.add(() -> enterPhase(phaseId, label, progress));
            }

            @Override
            public void onAiEvent(AiStreamEvent event) {
                uiQueue.add(() -> handleAiEvent(event));
            }

            @Override
            public void onInfo(String message) {
                uiQueue.add(() -> {
                    appendLog(LogKind.INFO, message);
                    logDirty = true;
                });
            }

            @Override
            public void onWarning(String message) {
                uiQueue.add(() -> {
                    appendLog(LogKind.WARNING, message);
                    listener.onConsole("Model AI: " + message, UiStatusBar.Tone.WARNING);
                    logDirty = true;
                });
            }

            @Override
            public void onQuality(QualityReport report, boolean finalPass) {
                uiQueue.add(() -> {
                    appendLog(LogKind.SUCCESS, "Quality report (" + (finalPass ? "final" : "draft") + "): " + report.summary());
                    setQualityText(report.detailedText());
                    logDirty = true;
                });
            }

            @Override
            public void onRecipeSaved(Path recipeFile) {
                uiQueue.add(() -> {
                    appendLog(LogKind.SUCCESS, "Recipe saved: " + recipeFile);
                    logDirty = true;
                });
            }
        };
    }

    /** Cancels the active generation run (kills the OpenCode child process and returns a cancel result). */
    public void cancelGeneration() {
        if (!generating || cancelRequested) return;
        cancelRequested = true;
        appendLog(LogKind.WARNING, "Cancelling generation...");
        if (activeClient != null) {
            try {
                activeClient.cancel();
            } catch (RuntimeException e) {
                appendLog(LogKind.WARNING, "Could not cancel OpenCode cleanly: " + e.getMessage());
            }
        }
        statusLabel.setText("Cancelling...");
        updateActionButtons();
        logDirty = true;
    }

    private void beginGenerationUi(String prompt, String nameHint, String modelRef, boolean refine) {
        generating = true;
        cancelRequested = false;
        runStartNanos = System.nanoTime();
        totalInputTokens = 0;
        totalOutputTokens = 0;
        totalReasoningTokens = 0;
        totalCostUsd = 0.0;
        lastStepCostUsd = 0.0;
        sessionId = "";
        targetProgress = 0.02f;
        displayProgress = 0f;
        progressBar.setValue(0f);
        statusSpinner.setVisible(true);
        statusSpinner.setRotation(0f);
        elapsedLabel.setText("0.0s");
        statusLabel.setText("Preparing model generation...");
        phaseDisplay = "Starting...";
        currentPhaseId = "preparing";
        tokenSummaryLabel.setText("Tokens 0 in / 0 out  |  $0.0000");
        streamRows.clear();
        appendLog(LogKind.PHASE, "--- New AI model generation run ---");
        appendLog(LogKind.INFO, "Prompt: " + prompt);
        appendLog(LogKind.INFO, "Passes: " + (refine ? "2 (draft + AAA critique/refine)" : "1 (single pass)")
                + (nameHint.isEmpty() ? "" : "  |  name hint: " + nameHint)
                + (modelRef.isEmpty() ? "  |  model: configured default" : "  |  model: " + modelRef));
        appendLog(LogKind.INFO, "The model writes a complete recipe, so reasoning models can take several minutes per pass. "
                + "Updates appear as OpenCode emits them, a heartbeat ticks while it is quiet, and Cancel stops the run.");
        refreshRunningPill();
        updateActionButtons();
        logDirty = true;
    }

    private void enterPhase(String phaseId, String label, float progress) {
        currentPhaseId = phaseId;
        phaseDisplay = label;
        targetProgress = Math.max(0f, Math.min(1f, progress));
        statusLabel.setText(label);
        if ("drafting".equals(phaseId) || "refining".equals(phaseId)) {
            lastStepCostUsd = 0.0;
        }
        appendLog(LogKind.PHASE, label);
        listener.onConsole("Model AI: " + label, UiStatusBar.Tone.INFO);
        logDirty = true;
    }

    private void finishGenerationOnUi(ModelGenerationResult result, String slug, ModelBuild build, ExportResult export,
            Throwable exportError) {
        generating = false;
        cancelRequested = false;
        activeClient = null;
        ModelGenerationResult finalResult = result;
        if (exportError != null && result != null && result.success()) {
            finalResult = ModelGenerationResult.failure("Model bundle export failed: " + exportError.getMessage(),
                    result.recipeFile(), result.draftResult(), result.refineResult());
        }
        ModelBuild finalBuild = exportError == null ? build : null;
        ExportResult finalExport = exportError == null ? export : null;
        long elapsedMs = (System.nanoTime() - runStartNanos) / 1_000_000L;
        elapsedLabel.setText(String.format(Locale.ROOT, "%.1fs", elapsedMs / 1000.0));
        statusSpinner.setVisible(false);
        refreshRunningPill();
        boolean added = false;
        if (finalResult != null && finalResult.success() && finalBuild != null && finalExport != null) {
            targetProgress = 1f;
            displayProgress = 1f;
            progressBar.setValue(1f);
            statusLabel.setText("Done - " + finalBuild.recipe().name() + " (" + finalBuild.mesh().triangleCount()
                    + " triangles, score " + finalBuild.quality().score() + "/100)");
            selectedSlug = slug;
            selectedBuild = finalBuild;
            selectedExport = finalExport;
            setQualityText(finalBuild.quality().detailedText());
            appendLog(LogKind.SUCCESS, "MODEL READY: " + finalBuild.recipe().name() + " - " + finalBuild.quality().summary());
            appendLog(LogKind.SUCCESS, "Exported JavaBlocks bundle to " + finalExport.directory());
            appendLog(LogKind.INFO, "  " + finalExport.objFile().getFileName() + ", " + finalExport.mtlFile().getFileName()
                    + ", " + finalExport.jbmodelFile().getFileName() + ", " + finalExport.sceneFile().getFileName()
                    + " (" + finalExport.sceneIncludedParts() + " primitive parts, " + finalExport.sceneSkippedParts()
                    + " skipped in .jbs preview)");
            if (finalResult.notice() != null) appendLog(LogKind.WARNING, "Notice: " + finalResult.notice());
            for (String warning : finalBuild.quality().warnings()) appendLog(LogKind.WARNING, "Improvement hint: " + warning);
            try {
                added = listener.addModelToScene(finalBuild, finalExport);
            } catch (RuntimeException e) {
                appendLog(LogKind.ERROR, "Could not add model to scene: " + e.getMessage());
            }
            appendLog(added ? LogKind.SUCCESS : LogKind.INFO, added
                    ? "Added '" + finalBuild.recipe().name() + "' to the Studio scene (" + finalBuild.mesh().materialCount()
                            + " mesh groups, " + finalBuild.mesh().triangleCount() + " triangles)."
                    : "Model is ready. Click Add Selected to Scene when edit mode is active.");
            refreshLibrary();
            listener.onGenerationFinished(finalResult, finalBuild, finalExport, added);
        } else {
            String error = finalResult == null || finalResult.error() == null ? "Unknown error" : finalResult.error();
            if (error.toLowerCase(Locale.ROOT).contains("cancelled")) {
                statusLabel.setText("Cancelled - generation stopped");
                appendLog(LogKind.WARNING, "GENERATION CANCELLED: " + error);
            } else {
                statusLabel.setText("Failed - " + error);
                appendLog(LogKind.ERROR, "GENERATION FAILED: " + error);
            }
            listener.onGenerationFinished(finalResult, null, null, false);
        }
        updateActionButtons();
        logDirty = true;
    }

    private static String slugOf(Path recipeFile) {
        String name = recipeFile == null ? "" : recipeFile.getFileName().toString();
        if (name.endsWith(ModelWorkspace.RECIPE_SUFFIX)) {
            return name.substring(0, name.length() - ModelWorkspace.RECIPE_SUFFIX.length());
        }
        return ModelWorkspace.slugify(name);
    }

    // ---- Live AI event handling ----------------------------------------------------------------

    private void handleAiEvent(AiStreamEvent event) {
        if (event == null) return;
        // Any real OpenCode event ends the current quiet period; the next heartbeat starts a fresh row.
        if (event.type() != AiStreamEvent.Type.HEARTBEAT) streamRows.remove("waiting");
        switch (event.type()) {
            case STEP_START -> {
                if (!event.sessionId().isEmpty() && !event.sessionId().equals(sessionId)) {
                    sessionId = event.sessionId();
                    appendLog(LogKind.STEP, "OpenCode session " + sessionId);
                }
                appendLog(LogKind.STEP, "AI step started");
            }
            case TEXT, TEXT_DELTA -> updateStreamRow("text|" + event.partId(), LogKind.AI, "AI  ", event.text());
            case REASONING, REASONING_DELTA -> updateStreamRow("reason|" + event.partId(), LogKind.THINKING,
                    "AI thinking  ", event.text());
            case TOOL -> {
                StringBuilder line = new StringBuilder("Tool ").append(event.toolName());
                if (!event.status().isEmpty()) line.append(" [").append(event.status()).append(']');
                if (!event.detail().isEmpty()) line.append("  ").append(event.detail());
                appendLog(LogKind.TOOL, line.toString());
            }
            case STEP_FINISH -> {
                double deltaCost = Math.max(0.0, event.costUsd() - lastStepCostUsd);
                lastStepCostUsd = Math.max(lastStepCostUsd, event.costUsd());
                totalCostUsd += deltaCost;
                totalInputTokens += event.inputTokens();
                totalOutputTokens += event.outputTokens();
                totalReasoningTokens += event.reasoningTokens();
                StringBuilder line = new StringBuilder("Step finished");
                if (!event.status().isEmpty()) line.append(" (").append(event.status()).append(')');
                if (event.inputTokens() > 0 || event.outputTokens() > 0 || event.reasoningTokens() > 0) {
                    line.append("  |  tokens in ").append(event.inputTokens()).append(", out ").append(event.outputTokens());
                    if (event.reasoningTokens() > 0) line.append(", reasoning ").append(event.reasoningTokens());
                }
                line.append(String.format(Locale.ROOT, "  |  cost $%.4f (run total $%.4f)", deltaCost, totalCostUsd));
                appendLog(LogKind.STEP, line.toString());
                tokenSummaryLabel.setText("Tokens " + totalInputTokens + " in / " + totalOutputTokens + " out  |  $"
                        + String.format(Locale.ROOT, "%.4f", totalCostUsd));
            }
            case RETRY -> appendLog(LogKind.WARNING, "Provider retry: " + event.detail());
            case ERROR -> appendLog(LogKind.ERROR, "OpenCode error: " + event.detail());
            case RAW -> appendLog(LogKind.RAW, event.detail());
            case HEARTBEAT -> updateStreamRow("waiting", LogKind.WAITING, "",
                    event.detail().isBlank() ? "Still waiting for OpenCode..." : event.detail());
        }
        logDirty = true;
    }

    private void updateStreamRow(String key, LogKind kind, String prefix, String text) {
        String shown = clampStreamText(text);
        StreamRow row = streamRows.get(key);
        if (row == null) {
            Label label = addLogLine(kind, prefix + shown);
            int historyIndex = logHistory.size() - 1;
            streamRows.put(key, new StreamRow(label, historyIndex, prefix, kind));
        } else {
            row.label.setText(prefix + shown);
            if (row.historyIndex >= 0 && row.historyIndex < logHistory.size()) {
                logHistory.set(row.historyIndex, prefix + shown);
            }
        }
    }

    /** Bounds one streamed log row so huge reasoning/text snapshots cannot freeze Label layout. */
    private static String clampStreamText(String text) {
        if (text == null || text.length() <= MAX_STREAM_ROW_CHARS) return text == null ? "" : text;
        return "... " + text.substring(text.length() - MAX_STREAM_ROW_CHARS);
    }

    // ---- Log rendering -------------------------------------------------------------------------

    private void resetLogTable() {
        logTable.clearChildren();
        logHistory.clear();
        streamRows.clear();
        logPlaceholder = new Label(LOG_PLACEHOLDER, skin, "caption");
        logPlaceholder.setColor(theme.palette.textMuted);
        logPlaceholder.setWrap(true);
        logPlaceholder.setAlignment(Align.topLeft);
        logTable.add(logPlaceholder).growX().left().padBottom(2f);
        logTable.row();
    }

    private void clearLogFromUi() {
        resetLogTable();
        logDirty = true;
    }

    private Label addLogLine(LogKind kind, String text) {
        if (logPlaceholder != null) {
            logPlaceholder.remove();
            logPlaceholder = null;
        }
        if (logHistory.size() >= MAX_LOG_LINES) {
            resetLogTable();
            Label trimmed = addLogLine(LogKind.WARNING, "... earlier log lines trimmed ...");
            return trimmed;
        }
        Label label = new Label(text == null ? "" : text, skin, styleFor(kind));
        label.setColor(colorFor(kind));
        label.setWrap(true);
        label.setAlignment(Align.topLeft);
        logTable.add(label).growX().left().padBottom(2f);
        logTable.row();
        logHistory.add(text == null ? "" : text);
        logDirty = true;
        return label;
    }

    private void appendLog(LogKind kind, String text) {
        addLogLine(kind, text);
    }

    private String styleFor(LogKind kind) {
        return switch (kind) {
            case AI, TOOL, PHASE, ERROR, SUCCESS -> "body";
            case INFO, THINKING, STEP, WAITING, WARNING, RAW -> "caption";
        };
    }

    private com.badlogic.gdx.graphics.Color colorFor(LogKind kind) {
        return switch (kind) {
            case AI -> theme.palette.textPrimary;
            case THINKING -> theme.palette.textSecondary;
            case TOOL -> theme.palette.accentOnSurface;
            case PHASE -> theme.palette.accentOnSurface;
            case STEP -> theme.palette.textMuted;
            case WAITING -> theme.palette.accentOnSurface;
            case INFO -> theme.palette.textSecondary;
            case WARNING -> theme.palette.warning;
            case ERROR -> theme.palette.danger;
            case SUCCESS -> theme.palette.success;
            case RAW -> theme.palette.textMuted;
        };
    }

    private void scrollLogBottom() {
        if (logScroll == null) return;
        logTable.invalidateHierarchy();
        logScroll.layout();
        logScroll.setScrollPercentY(1f);
        logScroll.updateVisualScroll();
    }

    // ---- Library / quality / insertion ---------------------------------------------------------

    private void refreshLibrary() {
        if (libraryTable == null) return;
        List<ModelEntry> entries;
        try {
            entries = workspace.listModels();
        } catch (IOException e) {
            entries = List.of();
            appendLog(LogKind.WARNING, "Could not scan model library: " + e.getMessage());
        }
        libraryEntryCount = entries.size();
        libraryCountLabel.setText(entries.size() + (entries.size() == 1 ? " model" : " models"));
        libraryTable.clearChildren();
        if (entries.isEmpty()) {
            Label empty = new Label("No saved models yet. Generate one with AI - recipes appear in models/ and bundles in exports/.",
                    skin, "caption");
            empty.setColor(theme.palette.textMuted);
            empty.setWrap(true);
            libraryTable.add(empty).growX().left().pad(4f);
            libraryTable.row();
            return;
        }
        for (ModelEntry entry : entries) {
            boolean selected = entry.slug().equals(selectedSlug);
            String text = entry.slug() + (entry.valid() ? "  (" + entry.partCount() + " parts)" : "  [invalid]");
            ImageTextButton row = UiComponents.iconTextButton(skin, text, entry.valid() ? "cube" : "warning",
                    selected ? "selected" : "ghost", () -> selectLibraryEntry(entry));
            row.getLabel().setEllipsis(true);
            row.getLabelCell().minWidth(0f).growX();
            if (!entry.valid()) row.getImage().setColor(theme.palette.warning);
            if (entry.description() != null && !entry.description().isBlank()) {
                UiComponents.tooltip(row, skin, entry.name() + " - " + entry.description());
            }
            libraryTable.add(row).growX().height(27f).padBottom(2f);
            libraryTable.row();
        }
    }

    private void selectLibraryEntry(ModelEntry entry) {
        if (entry == null) return;
        if (!entry.valid()) {
            appendLog(LogKind.WARNING, "Invalid recipe " + entry.slug() + ": " + entry.error());
            logDirty = true;
            return;
        }
        try {
            ModelBuild build = workspace.build(entry.slug());
            selectedSlug = entry.slug();
            selectedBuild = build;
            selectedExport = null;
            setQualityText(build.quality().detailedText());
            statusLabel.setText(generating ? phaseDisplay : "Selected " + build.recipe().name() + " - ready to add to scene.");
            appendLog(LogKind.INFO, "Loaded '" + build.recipe().name() + "' from models/" + entry.slug() + ".model.json - "
                    + build.mesh().triangleCount() + " triangles");
            refreshLibrary();
            updateActionButtons();
            logDirty = true;
        } catch (RuntimeException | IOException e) {
            appendLog(LogKind.ERROR, "Could not load model " + entry.slug() + ": " + e.getMessage());
            logDirty = true;
        }
    }

    private void setQualityText(String text) {
        qualityLabel.setText(text == null || text.isBlank() ? "No model selected." : text);
        if (qualityScroll != null) {
            qualityScroll.layout();
            qualityScroll.setScrollPercentY(0f);
            qualityScroll.updateVisualScroll();
        }
    }

    private void addSelectedToScene() {
        if (selectedBuild == null) {
            appendLog(LogKind.WARNING, "Select a model from the library first (or generate one with AI).");
            logDirty = true;
            return;
        }
        if (generating) return;
        if (!editing) {
            appendLog(LogKind.WARNING, "Stop play mode before adding a model to the scene.");
            logDirty = true;
            return;
        }
        try {
            if (selectedExport == null) {
                String slug = selectedSlug != null ? selectedSlug : slugOf(selectedBuild.recipeFile());
                selectedExport = workspace.export(slug);
                appendLog(LogKind.SUCCESS, "Exported JavaBlocks bundle to " + selectedExport.directory());
            }
            boolean added = listener.addModelToScene(selectedBuild, selectedExport);
            appendLog(added ? LogKind.SUCCESS : LogKind.INFO, added
                    ? "Added '" + selectedBuild.recipe().name() + "' to the Studio scene."
                    : "Model was not added because the scene is not editable.");
            logDirty = true;
        } catch (RuntimeException | IOException e) {
            appendLog(LogKind.ERROR, "Add to Scene failed: " + e.getMessage());
            logDirty = true;
        }
    }

    private void updateActionButtons() {
        if (generateButton != null) {
            generateButton.setDisabled(generating || !editing);
            generateButton.setText(generating ? "Generating Model..." : "Generate Model with AI");
        }
        if (cancelButton != null) {
            cancelButton.setDisabled(!generating || cancelRequested);
            cancelButton.setText(cancelRequested ? "Cancelling..." : "Cancel");
        }
        if (addButton != null) {
            addButton.setDisabled(generating || !editing || selectedBuild == null);
        }
        if (refreshButton != null) refreshButton.setDisabled(generating);
        if (refineCheck != null) refineCheck.setDisabled(generating);
        if (promptArea != null) promptArea.setDisabled(generating);
        if (nameField != null) nameField.setDisabled(generating);
        if (modelField != null) modelField.setDisabled(generating);
    }
}
