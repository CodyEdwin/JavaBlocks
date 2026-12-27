package com.javablocks.ui;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Window;

/**
 * Themed modal dialog helpers built on the generated skin. Dialogs use the {@code dialog} window
 * style (rounded surface, strong border, scrim stage background), are centred on the stage, and
 * close on the primary button, Esc or Enter.
 */
public final class UiDialogs {
    private UiDialogs() {
    }

    /** Creates an empty modal window with the {@code dialog} style and standard padding. */
    public static Window dialog(Skin skin, String title) {
        Window window = new Window(title == null ? "" : title, skin, "dialog");
        window.setModal(true);
        window.setMovable(true);
        window.setResizable(false);
        window.setKeepWithinStage(true);
        // Reserve vertical space for the title bar drawn by Scene2D's Window at the top.
        window.pad(46f, 20f, 16f, 20f);
        return window;
    }

    /** Centres a window on the stage, clamped so it stays visible. */
    public static void center(Window window, Stage stage) {
        window.pack();
        float x = Math.max(12f, (stage.getWidth() - window.getWidth()) * 0.5f);
        float y = Math.max(12f, (stage.getHeight() - window.getHeight()) * 0.5f);
        window.setPosition(x, y);
    }

    /**
     * Shows a simple modal message dialog with a single primary dismiss button. Returns the added
     * window; {@code onClose} (optional) runs once after the dialog is removed.
     */
    public static Window message(Skin skin, Stage stage, String title, String body, Runnable onClose) {
        UiTheme theme = UiComponents.theme(skin);
        Window window = dialog(skin, title);
        Label message = UiComponents.wrappedMuted(skin, body == null ? "" : body);
        message.setColor(theme.palette.textSecondary);
        window.add(message).width(440f).left().padBottom(16f);
        window.row();

        Runnable[] dismiss = new Runnable[1];
        dismiss[0] = () -> {
            if (window.getParent() == null) return;
            window.remove();
            if (onClose != null) onClose.run();
        };
        window.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) {
                    dismiss[0].run();
                    return true;
                }
                return false;
            }
        });

        Table actions = new Table();
        actions.right();
        actions.add(UiComponents.primaryButton(skin, "Got it", null, dismiss[0])).width(116f).height(34f);
        window.add(actions).growX().right();
        stage.addActor(window);
        center(window, stage);
        stage.setKeyboardFocus(window);
        return window;
    }
}
