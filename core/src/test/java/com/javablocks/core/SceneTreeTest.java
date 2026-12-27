package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.javablocks.core.ecs.Component;
import com.javablocks.core.ecs.ComponentType;
import com.javablocks.core.ecs.Entity;
import com.javablocks.core.ecs.EntitySystem;
import com.javablocks.core.ecs.World;
import com.javablocks.core.ecs.components.NodeComponent;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.node.Node;
import com.javablocks.core.node.SceneTree;

class SceneTreeTest {
    private static final float EPS = 1.0e-4f;

    static final class LifecycleNode extends Node {
        final List<String> log;

        LifecycleNode(String name, List<String> log) {
            super(name);
            this.log = log;
        }

        @Override
        protected void _enterTree() {
            log.add("enter:" + getName());
        }

        @Override
        protected void _ready() {
            log.add("ready:" + getName());
        }

        @Override
        protected void _exitTree() {
            log.add("exit:" + getName());
        }
    }

    static final class ProbeNode extends Node {
        int idle;
        int physics;

        ProbeNode(String name) {
            super(name);
        }

        @Override
        protected void _process(float delta) {
            idle++;
        }

        @Override
        protected void _physicsProcess(float delta) {
            physics++;
        }
    }

    @Test
    void lifecycleSignalsOrderAndGroups() {
        SceneTree tree = new SceneTree();
        List<String> log = new ArrayList<>();
        LifecycleNode parent = new LifecycleNode("Parent", log);
        LifecycleNode child = new LifecycleNode("Child", log);
        parent.addChild(child);
        parent.addToGroup("actors");
        child.addToGroup("actors").addToGroup("targets");
        parent.treeEntered.connect(n -> log.add("signal:entered:" + n.getName()));
        child.ready.connect(n -> log.add("signal:ready:" + n.getName()));
        parent.freed.connect(n -> log.add("signal:freed:" + n.getName()));

        assertEquals(0, tree.getNodesInGroup("actors").size);
        tree.getRoot().addChild(parent);
        assertEquals(List.of("signal:entered:Parent", "enter:Parent", "enter:Child", "ready:Child",
                "signal:ready:Child", "ready:Parent"), log);
        assertTrue(parent.isInsideTree());
        assertTrue(parent.isNodeReady());
        assertNotNull(parent.getEntity());
        assertNotNull(parent.getEntity().get(NodeComponent.TYPE));
        assertEquals(parent, parent.getEntity().get(NodeComponent.TYPE).node);
        assertEquals("/root/Parent/Child", child.getPath());
        assertEquals(child, tree.getRoot().findNode("Parent/Child"));
        assertEquals(parent, child.findNode(".."));
        assertEquals(2, tree.getNodesInGroup("actors").size);
        assertEquals(1, tree.getNodesInGroup("targets").size);
        assertEquals(3, tree.world().entityCount());

        parent.removeChild(child);
        assertEquals(List.of("signal:entered:Parent", "enter:Parent", "enter:Child", "ready:Child",
                "signal:ready:Child", "ready:Parent", "exit:Child"), log);
        assertFalse(child.isInsideTree());
        assertNull(child.getEntity());
        assertEquals(1, tree.getNodesInGroup("actors").size);
        assertEquals(0, tree.getNodesInGroup("targets").size);

        parent.addChild(child);
        assertTrue(child.isInsideTree());
        assertNotNull(child.getEntity());
        assertEquals(3, tree.world().entityCount(), "root, parent and the re-entered child");

        parent.free();
        assertEquals(1, log.stream().filter(s -> s.equals("signal:freed:Parent")).count());
        assertEquals(0, tree.getNodesInGroup("actors").size, "both parent and its child leave the group on exit");
        assertEquals(1, tree.world().entityCount(), "only the tree root remains");
    }

    @Test
    void globalTransformInheritsParentHierarchy() {
        SceneTree tree = new SceneTree();
        Node parent = new Node("Parent").setPosition(10, 5, 0).setRotationEuler(0, 90, 0).setScale(2, 2, 2);
        Node child = new Node("Child").setPosition(1, 0, 0).setScale(0.5f, 0.5f, 0.5f);
        parent.addChild(child);
        tree.getRoot().addChild(parent);

        Vec3 global = child.getGlobalPosition();
        assertEquals(10f, global.x, EPS);
        assertEquals(5f, global.y, EPS);
        assertEquals(-2f, global.z, EPS);
        assertEquals(1f, child.getGlobalTransform().scale.x, EPS);

        parent.setPosition(0, 0, 0);
        assertEquals(-2f, child.getGlobalPosition().z, EPS);
        assertEquals(0f, child.getGlobalPosition().x, EPS);
    }

    @Test
    void processModesPauseAndPhysicsStepping() {
        SceneTree tree = new SceneTree();
        ProbeNode normal = new ProbeNode("Normal");
        ProbeNode always = new ProbeNode("Always");
        always.setProcessMode(Node.ProcessMode.ALWAYS);
        ProbeNode idleOnly = new ProbeNode("Idle");
        idleOnly.setProcessMode(Node.ProcessMode.IDLE);
        ProbeNode physicsOnly = new ProbeNode("Physics");
        physicsOnly.setProcessMode(Node.ProcessMode.PHYSICS);
        ProbeNode disabled = new ProbeNode("Disabled");
        disabled.setProcessMode(Node.ProcessMode.DISABLED);
        ProbeNode childOfPhysics = new ProbeNode("ChildOfPhysics");
        physicsOnly.addChild(childOfPhysics);
        tree.getRoot().addChild(normal);
        tree.getRoot().addChild(always);
        tree.getRoot().addChild(idleOnly);
        tree.getRoot().addChild(physicsOnly);
        tree.getRoot().addChild(disabled);
        assertEquals(Node.ProcessMode.PHYSICS, childOfPhysics.getEffectiveProcessMode());

        tree.process(1f / 60f);
        assertEquals(1, normal.idle);
        assertEquals(1, normal.physics);
        assertEquals(1, always.idle);
        assertEquals(1, always.physics);
        assertEquals(1, idleOnly.idle);
        assertEquals(0, idleOnly.physics);
        assertEquals(0, physicsOnly.idle);
        assertEquals(1, physicsOnly.physics);
        assertEquals(1, childOfPhysics.physics);
        assertEquals(0, disabled.idle);
        assertEquals(0, disabled.physics);

        tree.setPaused(true);
        tree.process(1f / 60f);
        assertEquals(1, normal.idle);
        assertEquals(1, normal.physics);
        assertEquals(2, always.idle);
        assertEquals(2, always.physics);
        assertEquals(1, idleOnly.idle);
        assertEquals(1, physicsOnly.physics);

        // Large frames are clamped, and catch-up steps are bounded.
        tree.setPaused(false);
        tree.process(10f);
        assertEquals(3, tree.getFrame());
        // 0.25s is clamped and capped at eight 60 Hz catch-up steps.
        assertEquals(2, normal.idle);
        assertEquals(9, normal.physics);
        assertEquals(3, always.idle);
        assertEquals(10, always.physics);
        assertEquals(2, idleOnly.idle);
        assertEquals(0, idleOnly.physics);
        assertEquals(0, physicsOnly.idle);
        assertEquals(9, physicsOnly.physics);
        assertEquals(9, childOfPhysics.physics);
        tree.setPhysicsTicksPerSecond(120);
        assertEquals(1f / 120f, tree.getFixedDelta(), 1.0e-7f);
        assertThrows(IllegalArgumentException.class, () -> tree.setPhysicsTicksPerSecond(0));
    }

    @Test
    void queueFreeIsFlushedAtFrameEndAndGroupsStayClean() {
        SceneTree tree = new SceneTree();
        Node parent = new Node("Parent");
        Node child = new Node("Child");
        Node bystander = new Node("Bystander");
        parent.addChild(child);
        parent.addToGroup("things");
        child.addToGroup("things");
        bystander.addToGroup("things");
        tree.getRoot().addChild(parent);
        tree.getRoot().addChild(bystander);

        child.queueFree();
        assertTrue(child.isQueuedForDeletion());
        assertTrue(child.isInsideTree());
        tree.process(1f / 60f);
        assertFalse(child.isInsideTree());
        assertEquals(0, parent.getChildCount());
        assertEquals(2, tree.getNodesInGroup("things").size);

        parent.queueFree();
        parent.queueFree();
        assertThrows(IllegalStateException.class, () -> tree.getRoot().queueFree());
        tree.process(1f / 60f);
        assertFalse(parent.isInsideTree());
        assertEquals(1, tree.getNodesInGroup("things").size);
        assertEquals(2, tree.world().entityCount(), "root + bystander remain");
    }

    @Test
    void cycleAndDuplicateProtection() {
        Node a = new Node("A");
        Node b = new Node("B");
        a.addChild(b);
        a.addChild(b);
        assertEquals(1, a.getChildCount());
        assertThrows(IllegalArgumentException.class, () -> b.addChild(a));
        assertThrows(IllegalArgumentException.class, () -> a.addChild(a));
        assertThrows(IllegalArgumentException.class, () -> a.getNode("missing"));
    }

    @Test
    void ecsEntitiesBackNodesAndSurviveSceneChanges() {
        SceneTree tree = new SceneTree();
        Node scene = new Node("Scene");
        Node a = new Node("A");
        scene.addChild(a);
        tree.setCurrentScene(scene);
        Entity first = a.getEntity();
        assertNotNull(first);
        assertTrue(first.isAlive());
        scene.setProperty("health", 100);
        scene.setProperty("title", "Arena");
        assertEquals(100, scene.getInt("health", 0));
        assertEquals("Arena", scene.getString("title", ""));
        assertEquals(3, tree.world().entityCount());

        tree.setCurrentScene(new Node("Next"));
        assertFalse(first.isAlive());
        assertEquals(2, tree.world().entityCount());
    }
}
