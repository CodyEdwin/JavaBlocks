package com.javablocks.editor;

import com.javablocks.core.node.Node;

/** Adds a node to a parent at a known child index; undo removes it without freeing the node. */
public final class AddNodeCommand implements Command {
    private final Node parent;
    private final Node child;
    private final int index;

    public AddNodeCommand(Node parent, Node child, int index) {
        if (parent == null || child == null) throw new IllegalArgumentException("parent and child required");
        this.parent = parent;
        this.child = child;
        this.index = index;
    }

    @Override
    public void execute() {
        parent.insertChild(index, child);
    }

    @Override
    public void undo() {
        parent.removeChild(child);
    }

    @Override
    public String description() {
        return "Add " + child.getName();
    }
}
