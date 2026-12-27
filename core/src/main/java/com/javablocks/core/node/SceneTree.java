package com.javablocks.core.node;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;
import com.javablocks.core.ecs.World;

/**
 * Owns the active scene root, node groups, fixed-step physics clock and ECS world.
 * Deletions queued with {@link Node#queueFree()} are flushed at the end of each frame.
 */
public final class SceneTree {
    private static final float MAX_FRAME_DELTA = 0.25f;
    private static final float PHYSICS_EPSILON = 1.0e-6f;

    private final Node root;
    private final World world = new World();
    private final ObjectMap<String, Array<Node>> groups = new ObjectMap<>();
    private final Array<Node> pendingDeletions = new Array<>(false, 16);
    private float fixedDelta = 1f / 60f;
    private int maxPhysicsStepsPerFrame = 8;
    private double physicsAccumulator;
    private boolean paused;
    private long frame;
    private float totalTime;
    private Node currentScene;

    public SceneTree() {
        this.root = new Node("root");
        this.root.propagateEnterTree(this);
    }

    public Node getRoot() {
        return root;
    }

    public World world() {
        return world;
    }

    public void setCurrentScene(Node scene) {
        Array<Node> old = new Array<>(root.getChildren());
        for (int i = 0; i < old.size; i++) old.get(i).free();
        currentScene = scene;
        if (scene != null) {
            if (scene == root) throw new IllegalArgumentException("root cannot be the current scene");
            if (scene.getParent() != null) scene.getParent().removeChild(scene);
            root.addChild(scene);
        }
    }

    public Node getCurrentScene() {
        return currentScene;
    }

    /** Advances idle processing, fixed physics steps and deferred deletions. */
    public void process(float delta) {
        float clamped = Math.max(0f, Math.min(MAX_FRAME_DELTA, delta));
        for (int i = 0; i < root.getChildCount(); i++) {
            root.getChild(i).propagateProcess(clamped, false, paused, this);
        }
        physicsAccumulator += clamped;
        int steps = 0;
        while (physicsAccumulator + PHYSICS_EPSILON >= fixedDelta && steps < maxPhysicsStepsPerFrame) {
            for (int i = 0; i < root.getChildCount(); i++) {
                root.getChild(i).propagateProcess(fixedDelta, true, paused, this);
            }
            physicsAccumulator -= fixedDelta;
            steps++;
        }
        if (steps >= maxPhysicsStepsPerFrame) physicsAccumulator = 0.0;
        flushDeletions();
        totalTime += clamped;
        frame++;
    }

    /** Processes queued nodes immediately; called automatically at the end of {@link #process(float)}. */
    public void flushDeletions() {
        if (pendingDeletions.size == 0) return;
        Array<Node> batch = new Array<>(pendingDeletions);
        pendingDeletions.clear();
        for (int i = 0; i < batch.size; i++) {
            Node node = batch.get(i);
            if (!node.isFreed() && node.isQueuedForDeletion()) {
                node.free();
            }
        }
    }

    void queueDeletion(Node node) {
        pendingDeletions.add(node);
    }

    void registerGroupNode(String group, Node node) {
        Array<Node> nodes = groups.get(group);
        if (nodes == null) {
            nodes = new Array<>(false, 4);
            groups.put(group, nodes);
        }
        if (!nodes.contains(node, true)) nodes.add(node);
    }

    void unregisterGroupNode(String group, Node node) {
        Array<Node> nodes = groups.get(group);
        if (nodes == null) return;
        nodes.removeValue(node, true);
        if (nodes.size == 0) groups.remove(group);
    }

    /** Returns a snapshot of nodes in a group, safe to mutate while iterating. */
    public Array<Node> getNodesInGroup(String group) {
        Array<Node> nodes = groups.get(group);
        return nodes == null ? new Array<>() : new Array<>(nodes);
    }

    public int getGroupCount() {
        return groups.size;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public float getFixedDelta() {
        return fixedDelta;
    }

    public void setPhysicsTicksPerSecond(int ticksPerSecond) {
        if (ticksPerSecond <= 0 || ticksPerSecond > 1000) {
            throw new IllegalArgumentException("ticksPerSecond must be in 1..1000");
        }
        this.fixedDelta = 1f / ticksPerSecond;
    }

    public int getMaxPhysicsStepsPerFrame() {
        return maxPhysicsStepsPerFrame;
    }

    public void setMaxPhysicsStepsPerFrame(int maxPhysicsStepsPerFrame) {
        if (maxPhysicsStepsPerFrame <= 0) throw new IllegalArgumentException("must be positive");
        this.maxPhysicsStepsPerFrame = maxPhysicsStepsPerFrame;
    }

    public long getFrame() {
        return frame;
    }

    public float getTotalTime() {
        return totalTime;
    }

    /** Frees all scene nodes and resets the clock. The tree can still be reused. */
    public void clear() {
        Array<Node> children = new Array<>(root.getChildren());
        for (int i = 0; i < children.size; i++) children.get(i).free();
        pendingDeletions.clear();
        currentScene = null;
        paused = false;
        physicsAccumulator = 0.0;
        frame = 0;
        totalTime = 0f;
        world.clear();
    }
}
