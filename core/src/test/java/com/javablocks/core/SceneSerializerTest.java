package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.core.math.Vec3;
import com.javablocks.core.node.Node;
import com.javablocks.core.scene.NodeRegistry;
import com.javablocks.core.scene.SceneSerializer;

class SceneSerializerTest {
    static final class MeshNode extends Node {
        MeshNode() {
            super("Mesh");
        }
    }

    @Test
    void roundTripPreservesHierarchyTransformsGroupsAndProperties(@TempDir Path tempDir) throws Exception {
        NodeRegistry registry = NodeRegistry.defaultRegistry();
        registry.register("MeshNode", MeshNode::new);

        Node root = new MeshNode().setName("Arena");
        root.setPosition(1.5f, 2.5f, -3.5f).setRotationEuler(15, 30, 45).setScale(2, 2, 2);
        root.addToGroup("level").addToGroup("root_group");
        root.setProperty("title", "Neon Arena");
        root.setProperty("gravity", -19.6f);
        root.setProperty("maxPlayers", 16);
        root.setProperty("ranked", true);
        root.setProperty("spawnPoints", List.of(List.of(1, 0, 2), List.of(-4, 0, 8)));
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("fog", true);
        nested.put("density", 0.25f);
        root.setProperty("environment", nested);

        Node child = new Node("Platform");
        child.setPosition(0, -2, 0).setVisible(false);
        child.setProcessMode(Node.ProcessMode.PHYSICS).setPhysicsProcessing(false);
        child.addToGroup("colliders");
        child.setProperty("material", "res://materials/neon.jbmat");
        Node grandchild = new Node("Spawn");
        grandchild.setPosition(0, 1, 0);
        child.addChild(grandchild);
        root.addChild(child);

        String json = SceneSerializer.toJson(root, registry);
        assertTrue(json.contains("\"format\": \"javablocks-scene\""));
        assertTrue(json.contains("\"type\": \"MeshNode\""));

        Path file = tempDir.resolve("scenes/arena.jbs");
        SceneSerializer.save(file, root, registry);
        Node loaded = SceneSerializer.load(file, registry);

        assertInstanceOf(MeshNode.class, loaded);
        assertEquals("Arena", loaded.getName());
        assertTrue(loaded.isInsideTree() == false);
        assertEquals(1.5f, loaded.getTransform().position.x, 1.0e-5f);
        assertEquals(2, loaded.getTransform().scale.x, 1.0e-5f);
        Vec3 rotated = loaded.getTransform().rotation.rotate(new Vec3(1, 0, 0));
        Vec3 expected = root.getTransform().rotation.rotate(new Vec3(1, 0, 0));
        assertEquals(expected.x, rotated.x, 1.0e-4f);
        assertEquals(expected.y, rotated.y, 1.0e-4f);
        assertEquals(expected.z, rotated.z, 1.0e-4f);
        assertEquals(2, loaded.getGroups().size);
        assertEquals("level", loaded.getGroups().get(0));
        assertEquals("root_group", loaded.getGroups().get(1));
        assertEquals("Neon Arena", loaded.getString("title", ""));
        assertEquals(-19.6f, loaded.getFloat("gravity", 0), 1.0e-4f);
        assertEquals(16, loaded.getInt("maxPlayers", 0));
        assertTrue(loaded.getBoolean("ranked", false));
        assertInstanceOf(List.class, loaded.getProperty("spawnPoints", null));
        @SuppressWarnings("unchecked")
        Map<String, Object> env = (Map<String, Object>) loaded.getProperty("environment", null);
        assertNotNull(env);
        assertEquals(true, env.get("fog"));
        assertEquals(0.25, ((Number) env.get("density")).doubleValue(), 1.0e-5);

        assertEquals(1, loaded.getChildCount());
        Node loadedChild = loaded.getChild(0);
        assertEquals("Platform", loadedChild.getName());
        assertEquals(-2f, loadedChild.getTransform().position.y, 1.0e-5f);
        assertEquals(false, loadedChild.isVisible());
        assertEquals(Node.ProcessMode.PHYSICS, loadedChild.getProcessMode());
        assertEquals(false, loadedChild.isPhysicsProcessing());
        assertEquals(1, loadedChild.getChildCount());
        assertEquals("Spawn", loadedChild.getChild(0).getName());
        assertTrue(loadedChild.isInGroup("colliders"));
        assertTrue(loaded.isInGroup("level"));
        assertFalse(loaded.isInGroup("colliders"));
    }

    @Test
    void rejectsUnknownFormatsAndUnknownTypes() {
        NodeRegistry registry = NodeRegistry.defaultRegistry();
        assertThrows(IllegalArgumentException.class, () -> SceneSerializer.fromJson("{\"format\":\"other\"}", registry));
        assertThrows(IllegalArgumentException.class, () -> registry.create("DoesNotExist"));
        assertThrows(IllegalArgumentException.class, () -> SceneSerializer.fromJson(
                "{\"format\":\"javablocks-scene\",\"version\":1,\"type\":\"Nope\",\"name\":\"x\"}", registry));
    }
}
