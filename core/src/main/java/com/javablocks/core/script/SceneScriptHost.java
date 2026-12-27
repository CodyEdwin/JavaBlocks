package com.javablocks.core.script;

import java.util.List;

import com.javablocks.core.node.Node;
import com.javablocks.core.node.SceneTree;

/**
 * Host bridge that exposes safe scene operations to JB Script: {@code host("spawn", ...)},
 * {@code host("spawn_mesh", ...)}, {@code host("move", ...)}, {@code host("set_property", ...)},
 * {@code host("get_property", ...)}, {@code host("remove", ...)}, {@code host("node_exists", ...)}.
 */
public final class SceneScriptHost implements JbScript.ScriptHost {
    private final SceneTree tree;
    private int spawnCounter;

    public SceneScriptHost(SceneTree tree) {
        if (tree == null) throw new IllegalArgumentException("tree required");
        this.tree = tree;
    }

    @Override
    public Object invoke(String function, List<Object> args) {
        switch (function) {
            case "spawn" -> {
                require(args, 4, "spawn(name, x, y, z)");
                String name = string(args.get(0));
                Node node = new Node(name).setPosition(number(args.get(1)), number(args.get(2)), number(args.get(3)));
                container().addChild(node);
                return name;
            }
            case "spawn_mesh" -> {
                require(args, 6, "spawn_mesh(name, mesh, material, x, y, z)");
                String name = string(args.get(0));
                Node node = new Node(name).setPosition(number(args.get(3)), number(args.get(4)), number(args.get(5)));
                node.setProperty("mesh", string(args.get(1)));
                node.setProperty("material", string(args.get(2)));
                container().addChild(node);
                spawnCounter++;
                return name;
            }
            case "move" -> {
                require(args, 4, "move(name, x, y, z)");
                Node node = requireNode(args.get(0));
                node.setPosition(number(args.get(1)), number(args.get(2)), number(args.get(3)));
                return null;
            }
            case "set_property" -> {
                require(args, 3, "set_property(name, key, value)");
                Node node = requireNode(args.get(0));
                Object value = args.get(2);
                if (value instanceof Number n) value = n.floatValue();
                node.setProperty(string(args.get(1)), value);
                return null;
            }
            case "get_property" -> {
                require(args, 2, "get_property(name, key)");
                return requireNode(args.get(0)).getProperty(string(args.get(1)), null);
            }
            case "remove" -> {
                require(args, 1, "remove(name)");
                requireNode(args.get(0)).queueFree();
                return null;
            }
            case "node_exists" -> {
                require(args, 1, "node_exists(name)");
                return findNode(string(args.get(0))) != null;
            }
            case "spawn_count" -> {
                return spawnCounter;
            }
            default -> throw new IllegalArgumentException("Unknown scene host function: " + function);
        }
    }

    private Node container() {
        Node scene = tree.getCurrentScene();
        return scene != null ? scene : tree.getRoot();
    }

    private Node requireNode(Object value) {
        Node node = findNode(string(value));
        if (node == null) throw new IllegalArgumentException("Node not found: " + value);
        return node;
    }

    private Node findNode(String nameOrPath) {
        Node direct = tree.getRoot().findNode(nameOrPath);
        if (direct != null) return direct;
        Node scene = tree.getCurrentScene();
        if (scene != null) {
            Node relative = scene.findNode(nameOrPath);
            if (relative != null) return relative;
        }
        return findByName(tree.getRoot(), nameOrPath);
    }

    private static Node findByName(Node node, String name) {
        if (node.getName().equals(name)) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            Node found = findByName(node.getChild(i), name);
            if (found != null) return found;
        }
        return null;
    }

    private static void require(List<Object> args, int count, String signature) {
        if (args.size() != count) throw new IllegalArgumentException("Expected " + signature + ", got " + args.size() + " args");
    }

    private static String string(Object value) {
        if (value == null) throw new IllegalArgumentException("Expected string, got null");
        return String.valueOf(value);
    }

    private static float number(Object value) {
        if (value instanceof Number n) return n.floatValue();
        throw new IllegalArgumentException("Expected number, got " + value);
    }
}
