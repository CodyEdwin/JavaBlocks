package com.javablocks.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.Input;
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
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Full-stage modal overlay for {@link UiCommandPalette}: scrim backdrop, search field, ranked
 * command list with icons/categories/shortcut hints and keyboard navigation
 * (Up/Down move, Enter run, Esc close, click outside closes). Add once to the {@code Stage};
 * call {@link #open()} / {@link #close()} or wire a shortcut to {@link #toggle()}.
 */
public final class UiCommandPaletteOverlay extends Table {
    private final Skin skin;
    private final UiTheme theme;
    private final UiCommandPalette model;
    private final Stage stage;
    private final Table panel;
    private final TextField searchField;
    private final Table searchPlaceholder;
    private final Table listTable;
    private final ScrollPane scrollPane;
    private final List<Table> rowActors = new ArrayList<>();
    private String lastSearchText = "";
    private int lastSelectedIndex = -1;

    public UiCommandPaletteOverlay(Skin skin, UiCommandPalette model, Stage stage) {
        if (skin == null || model == null || stage == null) throw new IllegalArgumentException("skin, model and stage required");
        this.skin = skin;
        this.theme = UiComponents.theme(skin);
        this.model = model;
        this.stage = stage;

        setFillParent(true);
        setBackground(skin.getDrawable("window-scrim"));
        setTouchable(Touchable.enabled);
        setVisible(false);

        panel = new Table();
        panel.setTouchable(Touchable.enabled);
        panel.setBackground(skin.getDrawable("palette"));
        panel.pad(10f);
        panel.top();
        // Swallow clicks inside the panel so only clicks on the scrim close the palette.
        panel.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                return true;
            }
        });

        Image searchIcon = UiComponents.icon(skin, "search", theme.palette.accentOnSurface, 18f);
        searchField = UiComponents.field(skin, "search", null);
        // LibGDX hides messageText while a field is focused, and the palette keeps focus in this
        // field; overlay our own placeholder that hides only when the query is non-empty.
        Label placeholder = UiComponents.muted(skin, "Type a command or search...");
        placeholder.setColor(theme.palette.textMuted);
        searchPlaceholder = new Table();
        searchPlaceholder.left();
        searchPlaceholder.setTouchable(Touchable.disabled);
        searchPlaceholder.add(placeholder).left().padLeft(14f);
        com.badlogic.gdx.scenes.scene2d.ui.Stack searchStack =
                new com.badlogic.gdx.scenes.scene2d.ui.Stack(searchField, searchPlaceholder);
        panel.add(searchIcon).size(18f).padLeft(8f).padRight(8f).padTop(4f).padBottom(4f);
        panel.add(searchStack).height(40f).growX().expandX().padRight(2f);
        panel.row();
        panel.add(UiComponents.divider(skin)).colspan(2).growX().height(1f).padTop(6f).padBottom(4f);
        panel.row();

        listTable = new Table();
        listTable.top().left();
        scrollPane = new ScrollPane(listTable, skin);
        scrollPane.setFadeScrollBars(false);
        scrollPane.setScrollingDisabled(true, false);
        scrollPane.setOverscroll(false, false);
        panel.add(scrollPane).colspan(2).growX().height(324f).padBottom(4f);
        panel.row();

        Table footer = new Table();
        footer.left();
        footer.add(UiComponents.keyHint(skin, "Up/Down", "Navigate")).padRight(16f);
        footer.add(UiComponents.keyHint(skin, "Enter", "Run command")).padRight(16f);
        footer.add(UiComponents.keyHint(skin, "Esc", "Close"));
        panel.add(footer).colspan(2).left().padLeft(6f).padTop(4f).padBottom(2f);

        add(panel).width(620f).expandY().top().padTop(86f);

        addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (event.getTarget() == UiCommandPaletteOverlay.this) close();
            }
        });
        // Capture key events before the focused search field consumes them.
        addCaptureListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (!model.isOpen() || !isVisible()) return false;
                switch (keycode) {
                    case Input.Keys.ESCAPE -> {
                        close();
                        event.stop();
                        return true;
                    }
                    case Input.Keys.UP -> {
                        model.moveSelection(-1);
                        refreshList();
                        event.stop();
                        return true;
                    }
                    case Input.Keys.DOWN -> {
                        model.moveSelection(1);
                        refreshList();
                        event.stop();
                        return true;
                    }
                    case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                        executeSelected();
                        event.stop();
                        return true;
                    }
                    default -> {
                        return false;
                    }
                }
            }
        });
    }

    public UiCommandPalette model() {
        return model;
    }

    public TextField searchField() {
        return searchField;
    }

    public Table panel() {
        return panel;
    }

    /** Opens the palette, clears the query and focuses the search field. */
    public void open() {
        model.open();
        lastSearchText = "";
        lastSelectedIndex = -1;
        searchField.setText("");
        searchPlaceholder.setVisible(true);
        refreshList();
        setVisible(true);
        toFront();
        stage.setKeyboardFocus(searchField);
    }

    public void close() {
        model.close();
        setVisible(false);
        if (stage.getKeyboardFocus() == searchField) stage.setKeyboardFocus(null);
    }

    public void toggle() {
        if (isVisible() && model.isOpen()) close();
        else open();
    }

    public boolean isOpen() {
        return model.isOpen() && isVisible();
    }

    private void executeSelected() {
        UiCommandPalette.Command command = model.selected();
        if (command == null) return;
        model.close();
        setVisible(false);
        if (stage.getKeyboardFocus() == searchField) stage.setKeyboardFocus(null);
        command.run();
    }

    @Override
    public void act(float delta) {
        if (isVisible() && model.isOpen()) {
            String text = searchField.getText() == null ? "" : searchField.getText();
            searchPlaceholder.setVisible(text.isEmpty());
            if (!text.equals(lastSearchText)) {
                lastSearchText = text;
                model.setQuery(text);
                refreshList();
            } else if (model.selectedIndex() != lastSelectedIndex) {
                refreshList();
            }
        }
        super.act(delta);
    }

    private void refreshList() {
        listTable.clearChildren();
        rowActors.clear();
        lastSelectedIndex = model.selectedIndex();
        List<UiCommandPalette.Command> commands = model.filtered();
        if (commands.isEmpty()) {
            Table empty = new Table();
            empty.add(UiComponents.icon(skin, "search", theme.palette.textMuted, 24f)).padBottom(8f);
            empty.row();
            String query = model.query().trim();
            empty.add(UiComponents.muted(skin, "No commands match \"" + query + "\"")).padBottom(4f);
            empty.row();
            empty.add(UiComponents.caption(skin, "Try a shorter word such as play, save, theme or undo"));
            listTable.add(empty).growX().padTop(40f).padBottom(40f);
            listTable.row();
        } else {
            for (int i = 0; i < commands.size(); i++) {
                Table row = buildRow(commands.get(i), i, i == model.selectedIndex());
                rowActors.add(row);
                listTable.add(row).growX().height(42f).padBottom(2f);
                listTable.row();
            }
        }
        listTable.invalidateHierarchy();
        int selected = model.selectedIndex();
        if (selected >= 0 && selected < rowActors.size()) {
            scrollPane.layout();
            Table row = rowActors.get(selected);
            scrollPane.scrollTo(0f, row.getY(), Math.max(1f, listTable.getWidth()), row.getHeight(), false, false);
        }
    }

    private Table buildRow(UiCommandPalette.Command command, int index, boolean selected) {
        Table row = new Table();
        row.setTouchable(Touchable.enabled);
        if (selected) row.setBackground(skin.getDrawable("palette-item"));
        row.pad(0f, 8f, 0f, 10f);

        String iconName = command.icon();
        if (iconName.isBlank() || skin.optional("icon-" + iconName, com.badlogic.gdx.scenes.scene2d.utils.Drawable.class) == null) {
            iconName = "terminal";
        }
        Image icon = UiComponents.icon(skin, iconName,
                selected ? theme.palette.accentOnSurface : theme.palette.textMuted, 18f);
        row.add(icon).size(20f).padRight(10f);

        Label title = new Label(command.title(), skin, "body");
        title.setColor(selected ? theme.palette.textPrimary : theme.palette.textSecondary);
        row.add(title).left().minWidth(0f);

        if (!command.category().isBlank()) {
            row.add(UiComponents.pill(skin, command.category().toUpperCase(Locale.ROOT), "neutral")).padLeft(8f);
        }
        row.add().expandX().fillX();
        if (!command.shortcut().isBlank()) {
            row.add(UiComponents.keyHint(skin, command.shortcut(), null));
        }

        row.addListener(new InputListener() {
            @Override
            public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                if (pointer == -1 && !selected) row.setBackground(skin.getDrawable("row-hover"));
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer, Actor toActor) {
                if (pointer == -1 && !selected) row.setBackground((com.badlogic.gdx.scenes.scene2d.utils.Drawable) null);
            }

            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                return button == Input.Buttons.LEFT;
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                if (button != Input.Buttons.LEFT) return;
                model.setSelectedIndex(index);
                executeSelected();
            }
        });
        return row;
    }
}
