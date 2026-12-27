package com.javablocks.editor;

import com.javablocks.core.node.Node;

/** Removes a node from its parent; undo re-inserts the original instance at its former index. */
public final class RemoveNodeCommand implements Command {
    private final Node parent;
    private final Node child;
    private int index;

    public RemoveNodeCommand(Node parent, Node child) {
        if (parent == null || child == null) throw new IllegalArgumentException("parent and child required");
        this.parent = parent;
        this.child = child;
        this.index = parent.getChildren().indexOf(child, true);
    }

    @Override
    public void execute() {
        index = parent.getChildren().indexOf(child, true);
        if (index < 0) throw new IllegalStateException("Node is not a child of the expected parent");
        parent.removeChild(child);
    }

    @Override
    public void undo() {
        parent.insertChild(Math.max(0, index), child);
    }

    @Override
    public String description() {
        return "Delete " + child.getName();
    }
}
