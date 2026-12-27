package com.javablocks.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

/**
 * Docked editor status bar: tone-coloured status message on the left, scene/render statistics in
 * the centre and compact pills on the right for controller, FPS and edit/play mode.
 */
public final class UiStatusBar extends Table {
    /** Semantic tone shared by status messages and pills. */
    public enum Tone { NEUTRAL, INFO, SUCCESS, WARNING, ERROR, ACCENT }

    private final Skin skin;
    private final UiTheme theme;
    private final Image dot;
    private final Label messageLabel;
    private final Label statsLabel;
    private final Table modeHost;
    private final Table fpsHost;
    private final Table controllerHost;

    private String modeText = "";
    private Tone modeTone = Tone.NEUTRAL;
    private int fps = -1;
    private String controllerName = "";
    private Tone messageTone = Tone.NEUTRAL;
    private String appliedMessage = null;
    private Tone appliedTone = null;

    public UiStatusBar(Skin skin) {
        this.skin = skin;
        this.theme = UiComponents.theme(skin);
        setBackground(skin.getDrawable("toolbar"));
        left();

        dot = new Image();
        dot.setScaling(com.badlogic.gdx.utils.Scaling.fit);
        add(dot).size(9f).padLeft(3f).padRight(7f).padTop(0f).padBottom(0f);

        messageLabel = new Label("Ready", skin, "muted");
        messageLabel.setEllipsis(true);
        add(messageLabel).left().width(540f).minWidth(0f);

        statsLabel = new Label("", skin, "caption");
        statsLabel.setAlignment(com.badlogic.gdx.utils.Align.center);
        statsLabel.setEllipsis(true);
        add(statsLabel).expandX().fillX().center().minWidth(0f).padLeft(10f).padRight(10f);

        controllerHost = new Table();
        fpsHost = new Table();
        modeHost = new Table();
        add(controllerHost).right().padRight(4f);
        add(fpsHost).right().padRight(4f);
        add(modeHost).right().padRight(2f);

        setMessage("Ready", Tone.NEUTRAL);
        refreshFps();
    }

    public void setMessage(String message) {
        setMessage(message, Tone.NEUTRAL);
    }

    public void setMessage(String message, Tone tone) {
        this.messageTone = tone == null ? Tone.NEUTRAL : tone;
        String text = message == null ? "" : message;
        if (text.equals(appliedMessage) && messageTone == appliedTone) return;
        appliedMessage = text;
        appliedTone = messageTone;
        messageLabel.setText(text);
        messageLabel.setColor(toneColor(messageTone, false));
        dot.setDrawable(UiComponents.iconDrawable(skin, "dot", toneColor(messageTone, true)));
    }

    public String message() {
        return messageLabel.getText().toString();
    }

    public Tone messageTone() {
        return messageTone;
    }

    /** Centre statistics text (kept short; long text is ellipsized). */
    public void setStats(String stats) {
        statsLabel.setText(stats == null ? "" : stats);
    }

    /** Right-hand mode pill, e.g. "EDIT" / "PLAYING" / "PAUSED". Blank hides it. */
    public void setMode(String text, Tone tone) {
        modeText = text == null ? "" : text;
        modeTone = tone == null ? Tone.NEUTRAL : tone;
        rebuildMode();
    }

    /** Frames-per-second pill coloured green/amber/red at 50/30 FPS thresholds. */
    public void setFps(int fps) {
        if (this.fps == fps) return;
        this.fps = fps;
        refreshFps();
    }

    public int fps() {
        return fps;
    }

    /** Connected controller pill; pass null or blank when no gamepad is attached. */
    public void setController(String deviceName) {
        String normalized = deviceName == null ? "" : deviceName.trim();
        if (normalized.equals(controllerName)) return;
        controllerName = normalized;
        rebuildController();
    }

    private void refreshFps() {
        fpsHost.clearChildren();
        if (fps < 0) return;
        Tone tone = fps >= 50 ? Tone.SUCCESS : fps >= 30 ? Tone.WARNING : Tone.ERROR;
        fpsHost.add(UiComponents.pill(skin, "FPS " + fps, toneName(tone)));
    }

    private void rebuildMode() {
        modeHost.clearChildren();
        if (modeText.isBlank()) return;
        modeHost.add(UiComponents.pill(skin, modeText, toneName(modeTone)));
    }

    private void rebuildController() {
        controllerHost.clearChildren();
        if (controllerName.isEmpty()) return;
        String shortName = controllerName.length() > 20 ? controllerName.substring(0, 20) + "..." : controllerName;
        controllerHost.add(UiComponents.pill(skin, "PAD  " + shortName, "accent"));
    }

    private Color toneColor(Tone tone, boolean saturated) {
        UiPalette p = theme.palette;
        return switch (tone) {
            case INFO -> p.info;
            case SUCCESS -> p.success;
            case WARNING -> p.warning;
            case ERROR -> p.danger;
            case ACCENT -> p.accentOnSurface;
            case NEUTRAL -> saturated ? p.textMuted : p.textSecondary;
        };
    }

    private static String toneName(Tone tone) {
        return switch (tone) {
            case INFO -> "info";
            case SUCCESS -> "success";
            case WARNING -> "warning";
            case ERROR -> "danger";
            case ACCENT -> "accent";
            case NEUTRAL -> "neutral";
        };
    }
}
