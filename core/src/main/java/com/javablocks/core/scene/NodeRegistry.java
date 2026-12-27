package com.javablocks.core.scene;

import java.util.Objects;
import java.util.function.Supplier;

import com.badlogic.gdx.utils.ObjectMap;
import com.javablocks.core.node.Node;

/** Maps stable scene-file type names to node constructors. */
public final class NodeRegistry {
    private final ObjectMap<String, Supplier<? extends Node>> suppliers = new ObjectMap<>();
    private final ObjectMap<Class<?>, String> typeNames = new ObjectMap<>();

    public static NodeRegistry defaultRegistry() {
        NodeRegistry registry = new NodeRegistry();
        registry.register("Node", Node::new);
        BuiltInNodes.registerAll(registry);
        return registry;
    }

    public synchronized NodeRegistry register(String typeName, Supplier<? extends Node> supplier) {
        Objects.requireNonNull(typeName, "typeName");
        Objects.requireNonNull(supplier, "supplier");
        if (typeName.isBlank()) throw new IllegalArgumentException("typeName must not be blank");
        Node sample = supplier.get();
        if (sample == null) throw new IllegalArgumentException("supplier returned null for " + typeName);
        suppliers.put(typeName, supplier);
        typeNames.put(sample.getClass(), typeName);
        return this;
    }

    public synchronized boolean isRegistered(String typeName) {
        return suppliers.containsKey(typeName);
    }

    public synchronized Node create(String typeName) {
        Supplier<? extends Node> supplier = suppliers.get(typeName);
        if (supplier == null) throw new IllegalArgumentException("Unknown node type: " + typeName);
        return supplier.get();
    }

    /** Finds the nearest registered type for the node's runtime class. */
    public synchronized String typeOf(Node node) {
        Class<?> c = node.getClass();
        while (c != null) {
            String name = typeNames.get(c);
            if (name != null) return name;
            c = c.getSuperclass();
        }
        return "Node";
    }

    public synchronized int size() {
        return suppliers.size;
    }
}
