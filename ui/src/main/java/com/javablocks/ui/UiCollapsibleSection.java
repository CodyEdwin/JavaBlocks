package com.javablocks.ui;

import java.util.Locale;

import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

/**
 * Collapsible inspector card: a clickable header with an animated disclosure chevron, optional
 * leading icon, uppercase caption title and right-aligned summary, plus a content table that is
 * inserted only while expanded (so collapsed sections consume no vertical space).
 *
 * <pre>{@code
 * UiCollapsibleSection transform = new UiCollapsibleSection(skin, "Transform", "camera", true);
 * transform.content().add(field).growX();
 * inspector.add(transform).growX().padBottom(8);
 * }</pre>
 */
public final class UiCollapsibleSection extends Table {
    private final Skin skin;
    private final UiTheme theme;
    private final Table header;
    private final Table contentTable;
    private final Image chevron;
    private final Label titleLabel;
    private final Label summaryLabel;
    private boolean expanded;

    public UiCollapsibleSection(Skin skin, String title, String iconName, boolean initiallyExpanded) {
        this(skin, title, iconName, initiallyExpanded, "");
    }

    public UiCollapsibleSection(Skin skin, String title, String iconName, boolean initiallyExpanded, String summary) {
        if (skin == null) throw new IllegalArgumentException("skin required");
        this.skin = skin;
        this.theme = UiComponents.theme(skin);
        this.expanded = initiallyExpanded;
        top().left();
        setBackground(skin.getDrawable("section"));

        header = new Table();
        header.setTouchable(Touchable.enabled);
        header.left();
        chevron = UiComponents.icon(skin, "chevronRight", theme.palette.textMuted, 12f);
        chevron.setSize(14f, 14f);
        chevron.setOrigin(Align.center);
        chevron.setRotation(expanded ? 90f : 0f);
        header.add(chevron).size(14f).padTop(8f).padBottom(8f).padLeft(10f).padRight(7f);

        if (iconName != null && !iconName.isBlank()) {
            header.add(UiComponents.icon(skin, iconName, theme.palette.accentOnSurface, 15f))
                    .size(18f).padTop(8f).padBottom(8f).padRight(7f);
        }
        titleLabel = new Label(title == null ? "" : title.toUpperCase(Locale.ROOT), skin, "caption");
        titleLabel.setColor(theme.palette.textSecondary);
        header.add(titleLabel).left().growX().minWidth(0f).padTop(8f).padBottom(8f);
        summaryLabel = new Label(summary == null ? "" : summary, skin, "caption");
        summaryLabel.setColor(theme.palette.textMuted);
        header.add(summaryLabel).right().padLeft(6f).padTop(8f).padBottom(8f).padRight(10f);

        header.addListener(new ClickListener() {
            @Override
            public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                super.enter(event, x, y, pointer, fromActor);
                if (pointer == -1) header.setBackground(skin.getDrawable("row-hover"));
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer, Actor toActor) {
                super.exit(event, x, y, pointer, toActor);
                if (pointer == -1) header.setBackground((com.badlogic.gdx.scenes.scene2d.utils.Drawable) null);
            }

            @Override
            public void clicked(InputEvent event, float x, float y) {
                toggle();
            }
        });

        contentTable = new Table();
        contentTable.top().left();
        contentTable.pad(2f, 8f, 6f, 8f);
        rebuild(false);
    }

    /** Table to populate with the section's content rows. */
    public Table content() {
        return contentTable;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void setExpanded(boolean expanded) {
        setExpanded(expanded, true);
    }

    public void setExpanded(boolean expanded, boolean animate) {
        if (this.expanded == expanded) {
            rebuild(animate);
            return;
        }
        this.expanded = expanded;
        rebuild(animate);
    }

    public void toggle() {
        setExpanded(!expanded);
    }

    public void setTitle(String title) {
        titleLabel.setText(title == null ? "" : title.toUpperCase(Locale.ROOT));
    }

    /** Short right-aligned value shown in the header (e.g. node count or material name). */
    public void setSummary(String summary) {
        summaryLabel.setText(summary == null ? "" : summary);
    }

    public Table header() {
        return header;
    }

    public Label titleLabel() {
        return titleLabel;
    }

    public Label summaryLabel() {
        return summaryLabel;
    }

    private void rebuild(boolean animate) {
        clearChildren();
        top().left();
        add(header).growX().padTop(1f).padBottom(1f);
        row();
        if (expanded) {
            add(contentTable).growX();
        }
        chevron.clearActions();
        float target = expanded ? 90f : 0f;
        if (animate) {
            chevron.addAction(Actions.rotateTo(target, 0.12f, Interpolation.pow2Out));
        } else {
            chevron.setRotation(target);
        }
        invalidateHierarchy();
    }
}
