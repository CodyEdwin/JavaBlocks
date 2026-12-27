package com.javablocks.ui;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

/**
 * Renders {@link UiToastQueue} entries as stacked, auto-dismissing cards (oldest on top, newest
 * nearest the bottom edge). Add the host directly to the {@code Stage} (not to a layout cell) and
 * call {@link #dock(float, float, float)} on resize, then {@link #tick(float)} every frame so time
 * advances.
 */
public final class UiToastHost extends Table {
    /** Width of each toast card in pixels. */
    public static final float CARD_WIDTH = 344f;

    private final Skin skin;
    private final UiTheme theme;
    private final UiToastQueue queue;
    private final Map<Long, Table> cards = new LinkedHashMap<>();

    public UiToastHost(Skin skin) {
        this(skin, new UiToastQueue(4));
    }

    public UiToastHost(Skin skin, UiToastQueue queue) {
        if (skin == null || queue == null) throw new IllegalArgumentException("skin and queue required");
        this.skin = skin;
        this.theme = UiComponents.theme(skin);
        this.queue = queue;
        bottom().left();
        setTouchable(Touchable.childrenOnly);
        setSize(CARD_WIDTH, 480f);
    }

    public UiToastQueue queue() {
        return queue;
    }

    /** Positions the host so cards stack upward from {@code bottomEdge} toward {@code topEdge}, left-aligned at {@code leftEdge}. */
    public void dock(float leftEdge, float bottomEdge, float topEdge) {
        float height = Math.max(120f, topEdge - bottomEdge);
        setSize(CARD_WIDTH, height);
        setPosition(leftEdge, bottomEdge);
    }

    public void show(UiToastQueue.Level level, String message) {
        show(level, null, message);
    }

    public void show(UiToastQueue.Level level, String title, String message) {
        queue.show(level, title, message);
        syncCards();
    }

    public void show(UiToastQueue.Level level, String title, String message, float durationSeconds) {
        queue.show(level, title, message, durationSeconds);
        syncCards();
    }

    /** Advances toast timers and removes expired cards. Call once per frame with delta seconds. */
    public void tick(float delta) {
        if (queue.isEmpty() && cards.isEmpty()) return;
        queue.tick(delta);
        syncCards();
    }

    public void dismissAll() {
        queue.clear();
        syncCards();
    }

    public int visibleCardCount() {
        return cards.size();
    }

    private void syncCards() {
        List<UiToastQueue.Toast> active = queue.active();
        Set<Long> activeIds = new HashSet<>();
        for (UiToastQueue.Toast toast : active) activeIds.add(toast.id());
        Iterator<Map.Entry<Long, Table>> iterator = cards.entrySet().iterator();
        while (iterator.hasNext()) {
            if (!activeIds.contains(iterator.next().getKey())) iterator.remove();
        }
        clearChildren();
        bottom().left();
        // Oldest on top, newest nearest the bottom edge so the stack grows upward from the dock.
        for (int i = 0; i < active.size(); i++) {
            UiToastQueue.Toast toast = active.get(i);
            Table card = cards.get(toast.id());
            if (card == null) {
                card = buildCard(toast);
                cards.put(toast.id(), card);
            }
            add(card).width(CARD_WIDTH).padTop(8f);
            row();
        }
        invalidateHierarchy();
    }

    private Table buildCard(UiToastQueue.Toast toast) {
        String tone = switch (toast.level()) {
            case INFO -> "info";
            case SUCCESS -> "success";
            case WARNING -> "warning";
            case ERROR -> "error";
        };
        Table card = new Table();
        card.setTouchable(Touchable.enabled);
        card.setBackground(skin.getDrawable("toast-" + tone));
        card.pad(11f, 12f, 11f, 7f);
        card.left();

        Image icon = UiComponents.icon(skin, toast.level().icon(), toneColor(toast.level()), 20f);
        card.add(icon).top().size(20f).padRight(9f).padTop(1f);

        Table text = new Table();
        text.top().left();
        Label title = new Label(toast.title(), skin, "body");
        title.setColor(theme.palette.textPrimary);
        title.setEllipsis(true);
        text.add(title).left().growX().minWidth(0f);
        if (toast.message() != null && !toast.message().isBlank()) {
            text.row();
            Label message = new Label(toast.message(), skin, "caption");
            message.setWrap(true);
            message.setColor(theme.palette.textSecondary);
            text.add(message).left().growX().width(254f).padTop(2f);
        }
        card.add(text).top().left().growX().growY().minWidth(0f);

        ImageButton close = UiComponents.iconButton(skin, "close", null, () -> {
            queue.dismiss(toast.id());
            syncCards();
        });
        close.getImage().setColor(theme.palette.textMuted);
        close.getImageCell().size(12f);
        card.add(close).top().right().width(24f).height(24f).padLeft(4f);

        card.getColor().a = 0f;
        card.addAction(Actions.fadeIn(0.18f, Interpolation.fade));
        return card;
    }

    private com.badlogic.gdx.graphics.Color toneColor(UiToastQueue.Level level) {
        UiPalette p = theme.palette;
        return switch (level) {
            case INFO -> p.info;
            case SUCCESS -> p.success;
            case WARNING -> p.warning;
            case ERROR -> p.danger;
        };
    }
}
