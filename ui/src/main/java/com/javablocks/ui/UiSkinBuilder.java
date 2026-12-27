package com.javablocks.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.ImageTextButton;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.List;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.ui.TextTooltip;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

/**
 * Builds a complete, fully procedural LibGDX {@link Skin} from a {@link UiTheme}. No atlas, PNG,
 * font or JSON skin file is required: icons, rounded nine-patches, checkboxes and the 1x1 white
 * texture are generated at runtime, and the bundled LibGDX bitmap font is scaled into a small
 * typographic scale.
 *
 * <pre>{@code
 * Skin skin = UiSkinBuilder.build();                       // Studio Dark (default)
 * Skin light = UiSkinBuilder.build(UiTheme.light());       // Light mode
 * }</pre>
 */
public final class UiSkinBuilder {
    /** Label styles registered by every generated skin. */
    public static final String[] LABEL_STYLES = {
            "default", "body", "caption", "muted", "heading", "subtitle", "title", "brand", "badge", "mono",
            "accent", "success", "warning", "danger", "info", "console", "console-command", "console-warn",
            "console-error", "tooltip"
    };
    /** Text button and image-text button styles registered by every generated skin. */
    public static final String[] BUTTON_STYLES = {
            "primary", "secondary", "ghost", "danger", "tool", "tab", "toggle", "chip", "selected"
    };
    /** Text field styles registered by every generated skin. */
    public static final String[] FIELD_STYLES = {"default", "search", "compact", "console"};
    /** Drawable names every generated skin exposes (beyond {@code icon-<name>}). */
    public static final String[] DRAWABLE_NAMES = {
            "ui-white", "canvas", "brand-logo", "panel", "toolbar", "section", "card", "window", "window-scrim", "viewport-chip",
            "palette", "palette-item", "tooltip", "row-selected", "row-hover", "kbd", "field", "field-focused",
            "field-disabled", "search", "search-focused", "compact", "compact-focused", "console-field",
            "console-field-focused", "scroll-track-v", "scroll-knob-v", "scroll-track-h", "scroll-knob-h",
            "pill-neutral", "pill-accent", "pill-success", "pill-warning", "pill-danger", "pill-info",
            "pill-muted", "toast", "toast-info", "toast-success", "toast-warning", "toast-error",
            "progress-track", "progress-fill"
    };

    private static final Color CLEAR = new Color(0f, 0f, 0f, 0f);

    private final Skin skin = new Skin();
    private final UiTheme theme;
    private final UiPalette p;
    private BitmapFont captionFont;
    private BitmapFont bodyFont;
    private BitmapFont headingFont;
    private BitmapFont titleFont;

    private UiSkinBuilder(UiTheme theme) {
        if (theme == null) throw new IllegalArgumentException("theme required");
        this.theme = theme;
        this.p = theme.palette;
    }

    /** Builds the default Studio Dark skin. */
    public static Skin build() {
        return build(UiTheme.studioDark());
    }

    /** Builds a skin for the given theme. The returned skin owns all generated textures and fonts. */
    public static Skin build(UiTheme theme) {
        UiSkinBuilder builder = new UiSkinBuilder(theme);
        return builder.buildSkin();
    }

    private Skin buildSkin() {
        skin.add("theme", theme, UiTheme.class);
        UiDrawables.white(skin);
        for (String icon : UiIconMasks.names()) UiDrawables.icon(skin, icon);

        captionFont = font("font-caption", theme.captionScale);
        bodyFont = font("font-body", theme.bodyScale);
        headingFont = font("font-heading", theme.headingScale);
        titleFont = font("font-title", theme.titleScale);

        buildPanels();
        buildLabels();
        buildButtons();
        buildFields();
        buildCheckBoxes();
        buildScrollPanes();
        buildWindowsAndTooltips();
        buildListAndSlider();
        return skin;
    }

    private BitmapFont font(String name, float scale) {
        BitmapFont font = new BitmapFont();
        font.getData().setScale(scale);
        font.getRegion().getTexture().setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear,
                com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        skin.add(name, font, BitmapFont.class);
        return font;
    }

    private Drawable panel(String name, Color fill, Color border, float radius, int borderWidth, float padX, float padY) {
        return UiDrawables.rounded(skin, name, fill, border, radius, borderWidth, padX, padY);
    }

    private void buildPanels() {
        panel("canvas", p.canvas, p.canvas, 0, 0, 0, 0);
        panel("brand-logo", p.accent, p.accentHover, 10, 1, 0, 0);
        panel("panel", p.surface, p.border, theme.radiusLarge, 1, 0, 0);
        panel("toolbar", p.surface, p.border, theme.radiusLarge, 1, 0, 0);
        panel("section", p.surfaceRaised, p.border, theme.radiusMedium, 1, 0, 0);
        panel("card", p.surfaceRaised, p.border, theme.radiusMedium, 1, 0, 0);
        panel("window", p.surface, p.borderStrong, theme.radiusLarge, 1, 0, 0);
        panel("window-scrim", p.scrim, p.scrim, 0, 0, 0, 0);
        panel("viewport-chip", p.viewportChrome, UiTheme.withAlpha(p.borderStrong, 0.8f), theme.radiusMedium, 1, 0, 0);
        panel("palette", p.surface, p.borderStrong, theme.radiusLarge, 1, 0, 0);
        panel("palette-item", p.accentSoft, p.accent, theme.radiusSmall, 1, 0, 0);
        panel("tooltip", p.surfaceRaised, p.borderStrong, theme.radiusSmall, 1, 10, 6);
        panel("row-selected", p.selection, p.selectionBorder, theme.radiusSmall, 1, 0, 0);
        panel("row-hover", p.surfaceHover, p.surfaceHover, theme.radiusSmall, 1, 0, 0);
        panel("kbd", p.background, p.borderStrong, 5, 1, 6, 2);
        panel("progress-track", p.background, p.border, 4, 1, 0, 0);
        panel("progress-fill", p.accent, p.accentHover, 4, 1, 0, 0);

        panel("field", p.background, p.border, 7, 1, 10, 6);
        panel("field-focused", p.background, p.accentOnSurface, 7, 1, 10, 6);
        panel("field-disabled", p.surface, p.border, 7, 1, 10, 6);
        panel("search", p.background, p.border, 9, 1, 12, 6);
        panel("search-focused", p.background, p.accentOnSurface, 9, 1, 12, 6);
        panel("compact", p.background, p.border, 6, 1, 8, 4);
        panel("compact-focused", p.background, p.accentOnSurface, 6, 1, 8, 4);
        panel("console-field", p.consoleBackground, p.border, 6, 1, 10, 6);
        panel("console-field-focused", p.consoleBackground, p.accentOnSurface, 6, 1, 10, 6);

        panel("pill-neutral", p.surfaceRaised, p.border, 11, 1, 8, 3);
        pill("pill-accent", p.accentOnSurface);
        pill("pill-success", p.success);
        pill("pill-warning", p.warning);
        pill("pill-danger", p.danger);
        pill("pill-info", p.info);
        pill("pill-muted", p.textMuted);

        panel("toast", p.surfaceRaised, p.borderStrong, theme.radiusLarge, 1, 0, 0);
        toast("toast-info", p.info);
        toast("toast-success", p.success);
        toast("toast-warning", p.warning);
        toast("toast-error", p.danger);

        // Scrollbars: 6px rounded track + knob, with minimum lengths for usable targets.
        Color trackFill = UiTheme.withAlpha(p.border, 0.45f);
        UiDrawables.sizedRounded(skin, "scroll-track-v", trackFill, trackFill, 3, 0, 6f, 28f);
        UiDrawables.sizedRounded(skin, "scroll-knob-v", p.borderStrong, p.borderStrong, 3, 0, 6f, 32f);
        UiDrawables.sizedRounded(skin, "scroll-track-h", trackFill, trackFill, 3, 0, 28f, 6f);
        UiDrawables.sizedRounded(skin, "scroll-knob-h", p.borderStrong, p.borderStrong, 3, 0, 32f, 6f);
    }

    private void pill(String name, Color tone) {
        panel(name, UiTheme.mix(p.surfaceRaised, tone, 0.16f), UiTheme.mix(p.surfaceRaised, tone, 0.5f), 11, 1, 8, 3);
    }

    private void toast(String name, Color tone) {
        panel(name, UiTheme.mix(p.surfaceRaised, tone, 0.07f), UiTheme.mix(p.surfaceRaised, tone, 0.65f),
                theme.radiusLarge, 1, 0, 0);
    }

    private void buildLabels() {
        label("default", bodyFont, p.textPrimary, null);
        label("body", bodyFont, p.textPrimary, null);
        label("caption", captionFont, p.textMuted, null);
        label("muted", bodyFont, p.textSecondary, null);
        label("heading", headingFont, p.textPrimary, null);
        label("subtitle", headingFont, p.textSecondary, null);
        label("title", titleFont, p.textPrimary, null);
        label("brand", titleFont, p.textPrimary, null);
        label("badge", captionFont, p.textPrimary, skin.getDrawable("pill-accent"));
        label("mono", captionFont, p.textSecondary, null);
        label("accent", bodyFont, p.accentOnSurface, null);
        label("success", bodyFont, p.success, null);
        label("warning", bodyFont, p.warning, null);
        label("danger", bodyFont, p.danger, null);
        label("info", bodyFont, p.info, null);
        label("console", captionFont, p.textSecondary, null);
        label("console-command", captionFont, p.accentOnSurface, null);
        label("console-warn", captionFont, p.warning, null);
        label("console-error", captionFont, p.danger, null);
        label("tooltip", bodyFont, p.textPrimary, null);
    }

    private void label(String name, BitmapFont font, Color color, Drawable background) {
        Label.LabelStyle style = new Label.LabelStyle(font, color);
        style.background = background;
        skin.add(name, style, Label.LabelStyle.class);
    }

    private void buildButtons() {
        // Primary: solid accent fill with AA-verified white text.
        registerButton("primary", bodyFont, 8f, 14f, 7f,
                p.accent, p.accentHover, p.accentHover, p.accentHover, p.accentPressed, p.accent,
                p.accentPressed, p.accentHover, p.accentText, p.accentText, p.accentText, p.accentText, p.accentText, false);
        // Secondary: raised neutral surface.
        registerButton("secondary", bodyFont, 8f, 14f, 7f,
                p.surfaceRaised, p.borderStrong, p.surfaceHover, p.borderStrong, p.surfacePressed, p.accentOnSurface,
                p.accentSoft, p.accentOnSurface, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, false);
        // Ghost: quiet button for dense toolbars and secondary actions.
        registerButton("ghost", bodyFont, 8f, 12f, 7f,
                p.surfaceRaised, CLEAR, p.surfaceHover, p.border, p.surfacePressed, p.borderStrong,
                p.accentSoft, p.accent, p.textSecondary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, false);
        // Danger: soft red tint that keeps body text at full contrast in both themes.
        registerButton("danger", bodyFont, 8f, 14f, 7f,
                UiTheme.mix(p.surfaceRaised, p.danger, 0.16f), p.danger,
                UiTheme.mix(p.surfaceRaised, p.danger, 0.30f), p.dangerHover,
                UiTheme.mix(p.surfaceRaised, p.danger, 0.24f), p.danger,
                UiTheme.mix(p.surfaceRaised, p.danger, 0.34f), p.dangerHover,
                p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, false);
        // Toolbar tool button: icon + text, compact padding.
        registerButton("tool", bodyFont, 8f, 10f, 7f,
                p.surface, CLEAR, p.surfaceHover, p.border, p.surfacePressed, p.borderStrong,
                p.accentSoft, p.accentOnSurface, p.textSecondary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, false);
        // Tab: compact toggle used for tabs and segmented controls.
        registerButton("tab", captionFont, 6f, 10f, 6f,
                CLEAR, CLEAR, p.surfaceHover, CLEAR, p.surfacePressed, CLEAR,
                p.accentSoft, p.accentOnSurface, p.textSecondary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, true);
        // Toggle: outlined switch for pressed/checked booleans.
        registerButton("toggle", captionFont, 7f, 10f, 6f,
                p.surface, p.border, p.surfaceHover, p.borderStrong, p.surfacePressed, p.accentOnSurface,
                p.accentSoft, p.accentOnSurface, p.textSecondary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, true);
        // Chip: pill-shaped toggle used for material tags.
        registerButton("chip", captionFont, 12f, 11f, 5f,
                p.surface, p.border, p.surfaceHover, p.borderStrong, p.surfacePressed, p.accentOnSurface,
                p.accentSoft, p.accentOnSurface, p.textSecondary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, true);
        // Selected: persistent accent-soft highlight.
        registerButton("selected", bodyFont, 8f, 14f, 7f,
                p.accentSoft, p.accentOnSurface, UiTheme.mix(p.accentSoft, p.accentOnSurface, 0.12f), p.accentOnSurface,
                p.selection, p.accentOnSurface, p.accentSoft, p.accentOnSurface,
                p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, p.textPrimary, false);

        // Icon-only square buttons.
        ImageButton.ImageButtonStyle icon = new ImageButton.ImageButtonStyle();
        icon.up = panel("btn-icon-up", CLEAR, CLEAR, 8, 1, 7, 7);
        icon.over = panel("btn-icon-over", p.surfaceHover, p.border, 8, 1, 7, 7);
        icon.down = panel("btn-icon-down", p.surfacePressed, p.borderStrong, 8, 1, 7, 7);
        icon.disabled = panel("btn-icon-disabled", p.surface, p.border, 8, 1, 7, 7);
        icon.pressedOffsetY = -1f;
        skin.add("icon", icon, ImageButton.ImageButtonStyle.class);
        icon = new ImageButton.ImageButtonStyle(icon);
        icon.up = panel("btn-icon-raised-up", p.surfaceRaised, p.border, 8, 1, 7, 7);
        icon.over = panel("btn-icon-raised-over", p.surfaceHover, p.borderStrong, 8, 1, 7, 7);
        icon.down = panel("btn-icon-raised-down", p.surfacePressed, p.accentOnSurface, 8, 1, 7, 7);
        skin.add("icon-raised", icon, ImageButton.ImageButtonStyle.class);
    }

    private void registerButton(String name, BitmapFont font, float radius, float padX, float padY,
            Color upFill, Color upBorder, Color overFill, Color overBorder, Color downFill, Color downBorder,
            Color checkedFill, Color checkedBorder, Color fontColor, Color overFontColor, Color downFontColor,
            Color checkedFontColor, Color checkedOverFontColor, boolean toggle) {
        String base = "btn-" + name;
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle();
        style.font = font;
        style.fontColor = fontColor;
        style.overFontColor = overFontColor;
        style.downFontColor = downFontColor;
        style.disabledFontColor = p.textMuted;
        style.up = panel(base + "-up", upFill, upBorder, radius, 1, padX, padY);
        style.over = panel(base + "-over", overFill, overBorder, radius, 1, padX, padY);
        style.down = panel(base + "-down", downFill, downBorder, radius, 1, padX, padY);
        if (toggle) {
            // Only toggle-style buttons expose a checked look; plain action buttons keep LibGDX's
            // internal checked flag invisible by leaving checked drawables null.
            style.checkedFontColor = checkedFontColor;
            style.checkedOverFontColor = checkedOverFontColor;
            style.checked = panel(base + "-checked", checkedFill, checkedBorder, radius, 1, padX, padY);
            style.checkedOver = panel(base + "-checked-over", UiTheme.mix(checkedFill, checkedBorder, 0.15f), checkedBorder, radius, 1, padX, padY);
        }
        style.disabled = panel(base + "-disabled", p.surface, p.border, radius, 1, padX, padY);
        style.focused = style.over;
        style.pressedOffsetY = -1f;
        skin.add(name, style, TextButton.TextButtonStyle.class);
        ImageTextButton.ImageTextButtonStyle imageStyle = new ImageTextButton.ImageTextButtonStyle(style);
        imageStyle.imageUp = null;
        skin.add(name, imageStyle, ImageTextButton.ImageTextButtonStyle.class);
    }

    private void buildFields() {
        field("default", "field", "field-focused", bodyFont);
        field("search", "search", "search-focused", bodyFont);
        field("compact", "compact", "compact-focused", bodyFont);
        field("console", "console-field", "console-field-focused", captionFont);
    }

    private void field(String name, String background, String focusedBackground, BitmapFont font) {
        TextField.TextFieldStyle style = new TextField.TextFieldStyle();
        style.font = font;
        style.fontColor = p.textPrimary;
        style.focusedFontColor = p.textPrimary;
        style.disabledFontColor = p.textMuted;
        style.background = skin.getDrawable(background);
        style.focusedBackground = skin.getDrawable(focusedBackground);
        style.disabledBackground = skin.getDrawable("field-disabled");
        Drawable cursor = UiDrawables.white(skin).tint(p.accentOnSurface);
        cursor.setMinWidth(2f);
        cursor.setMinHeight(Math.max(12f, font.getLineHeight() - 3f));
        style.cursor = cursor;
        Drawable selection = UiDrawables.white(skin).tint(UiTheme.withAlpha(p.accentOnSurface, 0.35f));
        selection.setMinWidth(1f);
        selection.setMinHeight(font.getLineHeight());
        style.selection = selection;
        style.messageFont = font;
        style.messageFontColor = p.textMuted;
        skin.add(name, style, TextField.TextFieldStyle.class);
    }

    private void buildCheckBoxes() {
        CheckBox.CheckBoxStyle style = new CheckBox.CheckBoxStyle();
        style.font = bodyFont;
        style.fontColor = p.textSecondary;
        style.overFontColor = p.textPrimary;
        style.checkedFontColor = p.textPrimary;
        style.checkedOverFontColor = p.textPrimary;
        style.disabledFontColor = p.textMuted;
        style.checkboxOff = UiDrawables.checkbox(skin, "check-off", p.background, p.borderStrong, null);
        style.checkboxOver = UiDrawables.checkbox(skin, "check-over", p.background, p.accentOnSurface, null);
        style.checkboxOn = UiDrawables.checkbox(skin, "check-on", p.accent, p.accentHover, p.accentText);
        style.checkboxOnOver = UiDrawables.checkbox(skin, "check-on-over", p.accentHover, p.accentHover, p.accentText);
        style.checkboxOffDisabled = UiDrawables.checkbox(skin, "check-off-disabled", p.surface, p.border, null);
        style.checkboxOnDisabled = UiDrawables.checkbox(skin, "check-on-disabled", p.surfacePressed, p.border, p.textMuted);
        skin.add("default", style, CheckBox.CheckBoxStyle.class);
    }

    private void buildScrollPanes() {
        ScrollPane.ScrollPaneStyle style = new ScrollPane.ScrollPaneStyle();
        style.vScroll = skin.getDrawable("scroll-track-v");
        style.vScrollKnob = skin.getDrawable("scroll-knob-v");
        style.hScroll = skin.getDrawable("scroll-track-h");
        style.hScrollKnob = skin.getDrawable("scroll-knob-h");
        skin.add("default", style, ScrollPane.ScrollPaneStyle.class);
    }

    private void buildWindowsAndTooltips() {
        Window.WindowStyle window = new Window.WindowStyle(headingFont, p.textPrimary, skin.getDrawable("window"));
        window.stageBackground = skin.getDrawable("window-scrim");
        skin.add("default", window, Window.WindowStyle.class);
        Window.WindowStyle dialog = new Window.WindowStyle(titleFont, p.textPrimary, skin.getDrawable("window"));
        dialog.stageBackground = skin.getDrawable("window-scrim");
        skin.add("dialog", dialog, Window.WindowStyle.class);
        // Non-modal floating panels (e.g. the AI copilot) do not dim the workspace behind them.
        Window.WindowStyle floating = new Window.WindowStyle(headingFont, p.textPrimary, skin.getDrawable("window"));
        floating.stageBackground = null;
        skin.add("floating", floating, Window.WindowStyle.class);

        TextTooltip.TextTooltipStyle tooltip = new TextTooltip.TextTooltipStyle();
        tooltip.label = new Label.LabelStyle(bodyFont, p.textPrimary);
        tooltip.background = skin.getDrawable("tooltip");
        tooltip.wrapWidth = 340f;
        skin.add("default", tooltip, TextTooltip.TextTooltipStyle.class);
    }

    private void buildListAndSlider() {
        List.ListStyle list = new List.ListStyle();
        list.font = bodyFont;
        list.fontColorSelected = p.textPrimary;
        list.fontColorUnselected = p.textSecondary;
        list.selection = skin.getDrawable("palette-item");
        list.background = skin.getDrawable("field");
        list.over = skin.getDrawable("row-hover");
        skin.add("default", list, List.ListStyle.class);

        SelectBox.SelectBoxStyle select = new SelectBox.SelectBoxStyle();
        select.font = bodyFont;
        select.fontColor = p.textPrimary;
        select.overFontColor = p.textPrimary;
        select.disabledFontColor = p.textMuted;
        select.background = skin.getDrawable("field");
        select.backgroundOver = skin.getDrawable("field-focused");
        select.backgroundOpen = skin.getDrawable("field-focused");
        select.backgroundDisabled = skin.getDrawable("field-disabled");
        select.scrollStyle = skin.get("default", ScrollPane.ScrollPaneStyle.class);
        select.listStyle = list;
        skin.add("default", select, SelectBox.SelectBoxStyle.class);

        Drawable track = panel("slider-track", p.background, p.border, 3, 1, 0, 0);
        track.setMinHeight(6f);
        track.setMinWidth(80f);
        Drawable fill = panel("slider-fill", p.accent, p.accent, 3, 1, 0, 0);
        fill.setMinHeight(6f);
        Drawable knob = panel("slider-knob", p.accent, p.accentText, 7, 1, 0, 0);
        knob.setMinWidth(14f);
        knob.setMinHeight(14f);
        Slider.SliderStyle slider = new Slider.SliderStyle();
        slider.background = track;
        slider.knobBefore = fill;
        slider.knob = knob;
        skin.add("default", slider, Slider.SliderStyle.class);

        ProgressBar.ProgressBarStyle progress = new ProgressBar.ProgressBarStyle();
        progress.background = skin.getDrawable("progress-track");
        progress.knobBefore = skin.getDrawable("progress-fill");
        skin.add("default", progress, ProgressBar.ProgressBarStyle.class);
    }
}
