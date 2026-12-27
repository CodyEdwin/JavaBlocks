package com.javablocks.editor;

/** Undoable editor operation. */
public interface Command {
    void execute();

    void undo();

    String description();
}
