package com.javablocks.editor;

import java.util.ArrayDeque;
import java.util.Deque;

/** Bounded undo/redo history. Executing a new command clears the redo stack. */
public final class UndoRedoStack {
    private final int capacity;
    private final Deque<Command> undoStack = new ArrayDeque<>();
    private final Deque<Command> redoStack = new ArrayDeque<>();
    private int executed;

    public UndoRedoStack() {
        this(200);
    }

    public UndoRedoStack(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be >= 1");
        this.capacity = capacity;
    }

    public void execute(Command command) {
        if (command == null) throw new IllegalArgumentException("command required");
        command.execute();
        undoStack.push(command);
        while (undoStack.size() > capacity) undoStack.removeLast();
        redoStack.clear();
        executed++;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public boolean undo() {
        if (undoStack.isEmpty()) return false;
        Command command = undoStack.pop();
        command.undo();
        redoStack.push(command);
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) return false;
        Command command = redoStack.pop();
        command.execute();
        undoStack.push(command);
        return true;
    }

    public String undoDescription() {
        return undoStack.isEmpty() ? null : undoStack.peek().description();
    }

    public String redoDescription() {
        return redoStack.isEmpty() ? null : redoStack.peek().description();
    }

    public int undoDepth() {
        return undoStack.size();
    }

    public int redoDepth() {
        return redoStack.size();
    }

    public int executedCount() {
        return executed;
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }
}
