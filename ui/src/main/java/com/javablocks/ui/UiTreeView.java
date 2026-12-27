package com.javablocks.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

/**
 * Scene2D tree widget driven by {@link UiTreeModel}. Rows show a disclosure chevron, icon, label
 * and optional badge, with hover/selected states and indentation by depth. Includes an optional
 * inline search field and full keyboard navigation (Up/Down/Left/Right/Enter) when the tree has
 * keyboard focus (clicking a row focuses it).
 */
public final class UiTreeView extends Table {
    private final Skin skin;
    private final UiTheme theme;
    private final UiTreeModel model;
    private final Consumer<UiTreeModel.Row> onSelect;
    private final TextField searchField;
    private final Table rowsTable;
    private final ScrollPane scrollPane;
    private final List<UiTreeModel.Row> renderedRows = new ArrayList<>();
    private final List<Table> rowActors = new ArrayList<>();
    private String lastSearchText = "";

    public UiTreeView(Skin skin, UiTreeModel model, Consumer<UiTreeModel.Row> onSelect) {
        this(skin, model, onSelect, true);
    }

    public UiTreeView(Skin skin, UiTreeModel model, Consumer<UiTreeModel.Row> onSelect, boolean withSearch) {
        if (skin == null || model == null) throw new IllegalArgumentException("skin and model are required");
        this.skin = skin;
        this.theme = UiComponents.theme(skin);
        this.model = model;
        this.onSelect = onSelect == null ? row -> { } : onSelect;
        top().left();

        if (withSearch) {
            searchField = UiComponents.field(skin, "search", "Search nodes...");
            Table searchRow = new Table();
            searchRow.add(UiComponents.icon(skin, "search", theme.palette.textMuted, 14f)).padRight(4f);
            searchRow.add(searchField).height(30f).growX();
            add(searchRow).growX().pad(8f, 8f, 6f, 8f);
            row();
        } else {
            searchField = null;
        }

        rowsTable = new Table();
        rowsTable.top().left();
        scrollPane = new ScrollPane(rowsTable, skin);
        scrollPane.setFadeScrollBars(false);
        scrollPane.setScrollingDisabled(true, false);
        scrollPane.setOverscroll(false, false);
        scrollPane.setForceScroll(false, false);
        add(scrollPane).grow().pad(0f, 4f, 4f, 4f);
        setTouchable(Touchable.enabled);

        addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                return handleKey(keycode);
            }
        });
    }

    public UiTreeModel model() {
        return model;
    }

    public TextField searchField() {
        return searchField;
    }

    public ScrollPane scrollPane() {
        return scrollPane;
    }

    public Table rowsTable() {
        return rowsTable;
    }

    public int visibleRowCount() {
        return renderedRows.size();
    }

    /** Row actor for the visible row at {@code index} (for automation, tooltips or tests), or null. */
    public Table rowActor(int index) {
        return index >= 0 && index < rowActors.size() ? rowActors.get(index) : null;
    }

    /** Visible row metadata at {@code index}, or null. */
    public UiTreeModel.Row row(int index) {
        return index >= 0 && index < renderedRows.size() ? renderedRows.get(index) : null;
    }

    /** Rebuilds row actors from the current model state and keeps the selection visible. */
    public void refresh() {
        rowsTable.clearChildren();
        renderedRows.clear();
        rowActors.clear();
        List<UiTreeModel.Row> rows = model.rows();
        for (UiTreeModel.Row row : rows) {
            Table actor = buildRow(row);
            rowsTable.add(actor).growX().height(29f).padTop(1f).padBottom(1f);
            rowsTable.row();
            renderedRows.add(row);
            rowActors.add(actor);
        }
        rowsTable.invalidateHierarchy();
        scrollToSelection();
    }

    private void scrollToSelection() {
        int index = model.selectedRowIndex();
        if (index < 0 || index >= rowActors.size()) return;
        scrollPane.layout();
        Table actor = rowActors.get(index);
        scrollPane.scrollTo(0f, actor.getY(), Math.max(1f, rowsTable.getWidth()), actor.getHeight(), false, false);
    }

    private Table buildRow(UiTreeModel.Row row) {
        boolean selected = row.entry() == model.selected();
        Table actor = new Table();
        actor.left();
        actor.setTouchable(Touchable.enabled);
        if (selected) actor.setBackground(skin.getDrawable("row-selected"));

        float indent = 8f + row.depth() * 16f;
        actor.add().width(indent);

        if (row.hasChildren()) {
            Image chevron = UiComponents.icon(skin, row.expanded() ? "chevronDown" : "chevronRight",
                    selected ? theme.palette.textPrimary : theme.palette.textMuted, 12f);
            actor.add(chevron).size(14f).padRight(2f);
        } else {
            actor.add().width(14f).padRight(2f);
        }

        String iconName = row.entry().icon();
        if (iconName == null || iconName.isBlank() || skin.optional("icon-" + iconName, Drawable.class) == null) {
            iconName = "dot";
        }
        Color iconColor = selected || row.depth() == 0 ? theme.palette.accentOnSurface
                : row.entry() == model.selected() ? theme.palette.accentOnSurface : theme.palette.textMuted;
        actor.add(UiComponents.icon(skin, iconName, iconColor, 16f)).size(18f).padRight(6f);

        Label label = new Label(row.entry().label(), skin, "body");
        if (selected) label.setColor(theme.palette.textPrimary);
        else if (row.matchesFilter()) label.setColor(theme.palette.accentOnSurface);
        else label.setColor(theme.palette.textSecondary);
        actor.add(label).growX().left().minWidth(0f);

        if (!row.entry().badge().isBlank()) {
            actor.add(UiComponents.pill(skin, row.entry().badge(), "neutral")).padLeft(4f).padRight(4f);
        }
        actor.add().width(6f);

        final float chevronLimit = indent + 22f;
        actor.addListener(new InputListener() {
            private float downX;
            private boolean downOnChevron;

            @Override
            public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                if (pointer == -1 && row.entry() != model.selected()) actor.setBackground(skin.getDrawable("row-hover"));
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer, Actor toActor) {
                if (pointer == -1 && row.entry() != model.selected()) actor.setBackground((com.badlogic.gdx.scenes.scene2d.utils.Drawable) null);
            }

            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (button != Input.Buttons.LEFT) return false;
                downX = x;
                downOnChevron = row.hasChildren() && downX <= chevronLimit;
                Stage stage = getStage();
                if (stage != null) stage.setKeyboardFocus(UiTreeView.this);
                return true;
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                if (button != Input.Buttons.LEFT) return;
                if (downOnChevron) {
                    model.toggle(row.entry());
                    refresh();
                    return;
                }
                if (!model.select(row.entry())) return;
                refresh();
                UiTreeModel.Row selectedRow = renderedRows.isEmpty() ? row : renderedRows.get(Math.max(0, model.selectedRowIndex()));
                onSelect.accept(selectedRow);
            }
        });
        return actor;
    }

    private boolean handleKey(int keycode) {
        switch (keycode) {
            case Input.Keys.UP -> {
                if (!model.moveSelection(-1)) return false;
                selectFromKeyboard();
                return true;
            }
            case Input.Keys.DOWN -> {
                if (!model.moveSelection(1)) return false;
                selectFromKeyboard();
                return true;
            }
            case Input.Keys.LEFT -> {
                if (!model.collapseOrSelectParent()) return false;
                refresh();
                UiTreeModel.Row row = selectedRow();
                if (row != null) onSelect.accept(row);
                return true;
            }
            case Input.Keys.RIGHT -> {
                if (!model.expandOrSelectFirstChild()) return false;
                refresh();
                UiTreeModel.Row row = selectedRow();
                if (row != null) onSelect.accept(row);
                return true;
            }
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                UiTreeModel.Row row = selectedRow();
                if (row == null) return false;
                onSelect.accept(row);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private UiTreeModel.Row selectedRow() {
        int index = model.selectedRowIndex();
        return index >= 0 && index < renderedRows.size() ? renderedRows.get(index) : null;
    }

    private void selectFromKeyboard() {
        refresh();
        UiTreeModel.Row row = selectedRow();
        if (row != null) onSelect.accept(row);
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        if (searchField != null) {
            String text = searchField.getText();
            if (text == null) text = "";
            if (!text.equals(lastSearchText)) {
                lastSearchText = text;
                model.setFilter(text);
                refresh();
            }
        }
    }
}
