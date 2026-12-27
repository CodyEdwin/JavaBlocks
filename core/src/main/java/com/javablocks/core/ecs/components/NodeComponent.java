package com.javablocks.core.ecs.components;

import com.javablocks.core.ecs.Component;
import com.javablocks.core.ecs.ComponentType;
import com.javablocks.core.node.Node;

/** Bridges a Godot-style scene node into the ECS world. */
public final class NodeComponent implements Component {
    public static final ComponentType<NodeComponent> TYPE = ComponentType.of(NodeComponent.class);

    public final Node node;

    public NodeComponent(Node node) {
        this.node = node;
    }
}
