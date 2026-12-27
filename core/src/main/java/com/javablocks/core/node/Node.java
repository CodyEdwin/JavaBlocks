package com.javablocks.core.node;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;
import com.javablocks.core.ecs.Entity;
import com.javablocks.core.ecs.components.NodeComponent;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.signal.Signal;

/**
 * Godot-inspired scene node fused with the JavaBlocks ECS. Nodes form a parent/child hierarchy,
 * carry local transforms that inherit from parents, emit lifecycle signals and own a lightweight
 * ECS entity while inside a {@link SceneTree}.
 */
public class Node {
    public enum ProcessMode {
        /** Inherit the mode from the parent; at the root this means idle and physics. */
        INHERIT,
        /** Run in idle and physics frames, even while paused. */
        ALWAYS,
        /** Run on the fixed physics step only. */
        PHYSICS,
        /** Run on variable idle frames only. */
        IDLE,
        /** Do not process. */
        DISABLED
    }

    private static final AtomicLong NEXT_ID = new AtomicLong(1);

    public final Signal<Node> treeEntered = new Signal<>();
    public final Signal<Node> treeExiting = new Signal<>();
    public final Signal<Node> ready = new Signal<>();
    public final Signal<Node> freed = new Signal<>();
    public final Signal<Node> renamed = new Signal<>();
    public final Signal<Node> childAdded = new Signal<>();
    public final Signal<Node> childRemoved = new Signal<>();

    private final long id = NEXT_ID.getAndIncrement();
    private String name;
    private Node parent;
    private final Array<Node> children = new Array<>(true, 4);
    private final Array<String> groups = new Array<>(false, 2);
    private final Transform3D localTransform = new Transform3D();
    private final ObjectMap<String, Object> properties = new ObjectMap<>();
    private SceneTree tree;
    private Entity entity;
    private boolean insideTree;
    private boolean readyFired;
    private boolean queuedForDeletion;
    private boolean freedFlag;
    private boolean processing = true;
    private boolean physicsProcessing = true;
    private boolean visible = true;
    private ProcessMode processMode = ProcessMode.INHERIT;

    public Node() {
        this("Node");
    }

    public Node(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    public long id() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Node setName(String name) {
        Objects.requireNonNull(name, "name");
        if (!this.name.equals(name)) {
            this.name = name;
            renamed.emit(this);
        }
        return this;
    }

    public Node getParent() {
        return parent;
    }

    /** Live child array. Mutate only through {@link #addChild(Node)} / {@link #removeChild(Node)}. */
    public Array<Node> getChildren() {
        return children;
    }

    public int getChildCount() {
        return children.size;
    }

    public Node getChild(int index) {
        return children.get(index);
    }

    public void addChild(Node child) {
        insertChild(children.size, child);
    }

    /**
     * Inserts/moves {@code child} so it ends up at {@code index} in this node's child list. The index
     * is interpreted in the list after removing the child from its previous slot.
     */
    public void insertChild(int index, Node child) {
        Objects.requireNonNull(child, "child");
        if (child == this) throw new IllegalArgumentException("A node cannot be its own child");
        for (Node p = this; p != null; p = p.parent) {
            if (p == child) throw new IllegalArgumentException("Adding this child would create a cycle");
        }
        if (child.parent == this) {
            int oldIndex = children.indexOf(child, true);
            if (oldIndex < 0) throw new IllegalStateException("Child list is out of sync");
            children.removeIndex(oldIndex);
        } else if (child.parent != null) {
            child.parent.removeChild(child);
        }
        child.parent = this;
        int clamped = Math.max(0, Math.min(index, children.size));
        children.insert(clamped, child);
        if (insideTree && tree != null && !child.insideTree) child.propagateEnterTree(tree);
        childAdded.emit(child);
    }

    public boolean removeChild(Node child) {
        if (child == null || child.parent != this) return false;
        if (child.insideTree) child.propagateExitTree();
        child.parent = null;
        children.removeValue(child, true);
        childRemoved.emit(child);
        return true;
    }

    /** Immediately detaches and frees this node and its subtree. */
    public void free() {
        if (freedFlag) return;
        if (parent != null) {
            parent.removeChild(this);
        } else if (insideTree) {
            propagateExitTree();
        }
        freedFlag = true;
        queuedForDeletion = false;
        freed.emit(this);
    }

    /** Queues this node for removal at the end of the current frame. */
    public void queueFree() {
        if (freedFlag || queuedForDeletion) return;
        if (tree == null) {
            free();
            return;
        }
        if (tree.getRoot() == this) throw new IllegalStateException("The scene tree root cannot be freed");
        queuedForDeletion = true;
        tree.queueDeletion(this);
    }

    public boolean isQueuedForDeletion() {
        return queuedForDeletion;
    }

    public boolean isFreed() {
        return freedFlag;
    }

    public boolean isInsideTree() {
        return insideTree;
    }

    public boolean isNodeReady() {
        return readyFired;
    }

    public Node getNode(String path) {
        Node found = findNode(path);
        if (found == null) throw new IllegalArgumentException("Node path not found: " + path);
        return found;
    }

    public Node findNode(String path) {
        if (path == null || path.isEmpty() || ".".equals(path)) return this;
        String[] parts = path.split("/");
        Node current;
        int startIndex = 0;
        if (path.startsWith("/")) {
            if (tree == null) return null;
            current = tree.getRoot();
            if (parts.length > 1 && parts[1].equals(current.name)) startIndex = 2;
            else startIndex = 1;
        } else {
            current = this;
            startIndex = 0;
        }
        for (int i = startIndex; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (current.parent == null) return null;
                current = current.parent;
                continue;
            }
            Node next = null;
            for (int c = 0; c < current.children.size; c++) {
                Node candidate = current.children.get(c);
                if (candidate.name.equals(part)) {
                    next = candidate;
                    break;
                }
            }
            if (next == null) return null;
            current = next;
        }
        return current;
    }

    public String getPath() {
        if (parent == null) return insideTree && tree != null ? "/" + name : name;
        return parent.getPath() + "/" + name;
    }

    public SceneTree getTree() {
        return tree;
    }

    /** ECS entity backing this node while it is inside a scene tree, or null otherwise. */
    public Entity getEntity() {
        return entity;
    }

    public Transform3D getTransform() {
        return localTransform;
    }

    public Node setPosition(float x, float y, float z) {
        localTransform.position.set(x, y, z);
        return this;
    }

    public Node setRotationEuler(float pitch, float yaw, float roll) {
        localTransform.setRotationEuler(pitch, yaw, roll);
        return this;
    }

    public Node setScale(float x, float y, float z) {
        localTransform.scale.set(x, y, z);
        return this;
    }

    /** Computes world-space transform by composing all ancestor transforms. */
    public Transform3D getGlobalTransform(Transform3D out) {
        if (parent == null) return out.set(localTransform);
        parent.getGlobalTransform(out);
        return localTransform.combine(out, out);
    }

    public Transform3D getGlobalTransform() {
        return getGlobalTransform(new Transform3D());
    }

    public Vec3 getGlobalPosition() {
        return getGlobalTransform(new Transform3D()).position;
    }

    public boolean isVisible() {
        return visible;
    }

    public Node setVisible(boolean visible) {
        this.visible = visible;
        return this;
    }

    public boolean isVisibleInTree() {
        for (Node n = this; n != null; n = n.parent) {
            if (!n.visible) return false;
        }
        return true;
    }

    public ProcessMode getProcessMode() {
        return processMode;
    }

    public Node setProcessMode(ProcessMode processMode) {
        this.processMode = Objects.requireNonNull(processMode, "processMode");
        return this;
    }

    /** Resolves INHERIT up the tree. Returns INHERIT if no ancestor overrides it. */
    public ProcessMode getEffectiveProcessMode() {
        for (Node n = this; n != null; n = n.parent) {
            if (n.processMode != ProcessMode.INHERIT) return n.processMode;
        }
        return ProcessMode.INHERIT;
    }

    public boolean isProcessing() {
        return processing;
    }

    public Node setProcessing(boolean processing) {
        this.processing = processing;
        return this;
    }

    public boolean isPhysicsProcessing() {
        return physicsProcessing;
    }

    public Node setPhysicsProcessing(boolean physicsProcessing) {
        this.physicsProcessing = physicsProcessing;
        return this;
    }

    public Node addToGroup(String group) {
        Objects.requireNonNull(group, "group");
        if (group.isEmpty()) throw new IllegalArgumentException("group must not be empty");
        if (groups.contains(group, false)) return this;
        groups.add(group);
        if (insideTree && tree != null) tree.registerGroupNode(group, this);
        return this;
    }

    public boolean removeFromGroup(String group) {
        if (!groups.removeValue(group, false)) return false;
        if (insideTree && tree != null) tree.unregisterGroupNode(group, this);
        return true;
    }

    public boolean isInGroup(String group) {
        return groups.contains(group, false);
    }

    public Array<String> getGroups() {
        return new Array<>(groups);
    }

    public Node setProperty(String key, Object value) {
        Objects.requireNonNull(key, "key");
        if (value == null) properties.remove(key);
        else properties.put(key, value);
        return this;
    }

    public Object getProperty(String key, Object defaultValue) {
        Object value = properties.get(key);
        return value == null ? defaultValue : value;
    }

    public String getString(String key, String defaultValue) {
        Object value = properties.get(key);
        return value instanceof String s ? s : defaultValue;
    }

    public float getFloat(String key, float defaultValue) {
        Object value = properties.get(key);
        return value instanceof Number n ? n.floatValue() : defaultValue;
    }

    public int getInt(String key, int defaultValue) {
        Object value = properties.get(key);
        return value instanceof Number n ? n.intValue() : defaultValue;
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        Object value = properties.get(key);
        return value instanceof Boolean b ? b : defaultValue;
    }

    public Object removeProperty(String key) {
        return properties.remove(key);
    }

    /** Live property map used by serialization and the inspector. */
    public ObjectMap<String, Object> getProperties() {
        return properties;
    }

    // ---- Lifecycle hooks for subclasses ------------------------------------------------------

    protected void _enterTree() {
    }

    protected void _ready() {
    }

    protected void _exitTree() {
    }

    /** Called once per variable frame when processing is enabled for this node. */
    protected void _process(float delta) {
    }

    /** Called once per fixed physics step when physics processing is enabled. */
    protected void _physicsProcess(float delta) {
    }

    // ---- Internal tree propagation ------------------------------------------------------------

    void propagateEnterTree(SceneTree newTree) {
        if (insideTree || freedFlag) return;
        this.tree = newTree;
        this.insideTree = true;
        this.entity = newTree.world().createEntity();
        this.entity.set(NodeComponent.TYPE, new NodeComponent(this));
        for (int i = 0; i < groups.size; i++) newTree.registerGroupNode(groups.get(i), this);
        treeEntered.emit(this);
        _enterTree();
        Array<Node> snapshot = new Array<>(children);
        for (int i = 0; i < snapshot.size; i++) snapshot.get(i).propagateEnterTree(newTree);
        if (!freedFlag && insideTree) {
            readyFired = true;
            _ready();
            ready.emit(this);
        }
    }

    void propagateExitTree() {
        if (!insideTree) return;
        Array<Node> snapshot = new Array<>(children);
        for (int i = 0; i < snapshot.size; i++) snapshot.get(i).propagateExitTree();
        _exitTree();
        treeExiting.emit(this);
        if (entity != null) {
            entity.destroy();
            entity = null;
        }
        if (tree != null) {
            for (int i = 0; i < groups.size; i++) tree.unregisterGroupNode(groups.get(i), this);
        }
        readyFired = false;
        insideTree = false;
        tree = null;
    }

    void propagateProcess(float delta, boolean physicsPhase, boolean paused, SceneTree callerTree) {
        if (freedFlag || !insideTree || tree != callerTree) return;
        ProcessMode mode = getEffectiveProcessMode();
        boolean allow;
        if (mode == ProcessMode.DISABLED) {
            allow = false;
        } else if (paused) {
            allow = mode == ProcessMode.ALWAYS;
        } else if (physicsPhase) {
            allow = mode != ProcessMode.IDLE;
        } else {
            allow = mode != ProcessMode.PHYSICS;
        }
        if (allow) {
            if (physicsPhase) {
                if (physicsProcessing) _physicsProcess(delta);
            } else if (processing) {
                _process(delta);
            }
        }
        // Iterate by index with an initial count: children added during processing start next frame.
        int count = children.size;
        for (int i = 0; i < count; i++) {
            if (i < children.size) children.get(i).propagateProcess(delta, physicsPhase, paused, callerTree);
        }
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "(" + name + ", id=" + id + ")";
    }
}
