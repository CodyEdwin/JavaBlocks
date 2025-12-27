package com.javablocks.core.scene;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the Scene class.
 * Tests cover scene management, node lifecycle, and scene operations.
 */
class SceneTest {
    
    private Scene scene;
    private Node root1;
    private Node root2;
    private Node child;
    
    @BeforeEach
    void setUp() {
        scene = new Scene("TestScene");
        root1 = new Node("Root1");
        root2 = new Node("Root2");
        child = new Node("Child");
    }
    
    @Test
    @DisplayName("Scene should have unique UUID")
    void testSceneUuid() {
        Scene scene1 = new Scene();
        Scene scene2 = new Scene();
        
        assertNotEquals(scene1.getUuid(), scene2.getUuid());
    }
    
    @Test
    @DisplayName("Scene should have custom name")
    void testCustomName() {
        assertEquals("TestScene", scene.getName());
    }
    
    // =========================================================================
    // Root Node Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should add root node successfully")
    void testAddRootNode() {
        assertTrue(scene.addRootNode(root1));
        assertEquals(1, scene.getRootNodeCount());
        assertEquals(root1, scene.getRootNode(0));
    }
    
    @Test
    @DisplayName("Should not add null root node")
    void testAddNullRootNode() {
        assertFalse(scene.addRootNode(null));
        assertEquals(0, scene.getRootNodeCount());
    }
    
    @Test
    @DisplayName("Should not add duplicate root node")
    void testAddDuplicateRootNode() {
        scene.addRootNode(root1);
        assertFalse(scene.addRootNode(root1));
        assertEquals(1, scene.getRootNodeCount());
    }
    
    @Test
    @DisplayName("Should remove root node successfully")
    void testRemoveRootNode() {
        scene.addRootNode(root1);
        assertTrue(scene.removeRootNode(root1));
        assertEquals(0, scene.getRootNodeCount());
    }
    
    @Test
    @DisplayName("Should not remove non-root node")
    void testRemoveNonRootNode() {
        assertFalse(scene.removeRootNode(root1));
    }
    
    @Test
    @DisplayName("Should remove all root nodes")
    void testRemoveAllRootNodes() {
        scene.addRootNode(root1);
        scene.addRootNode(root2);
        scene.removeAllRootNodes();
        assertEquals(0, scene.getRootNodeCount());
    }
    
    @Test
    @DisplayName("Should get root nodes as unmodifiable list")
    void testGetRootNodesUnmodifiable() {
        scene.addRootNode(root1);
        
        assertThrows(UnsupportedOperationException.class, () -> {
            scene.getRootNodes().add(new Node());
        });
    }
    
    @Test
    @DisplayName("Should find root node by name")
    void testFindRootNode() {
        scene.addRootNode(root1);
        assertEquals(root1, scene.findRootNode("Root1"));
        assertNull(scene.findRootNode("NonExistent"));
    }
    
    // =========================================================================
    // Node Finding Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should find node by name")
    void testFindNode() {
        scene.addRootNode(root1);
        root1.addChild(child);
        assertEquals(child, scene.findNode("Child"));
    }
    
    @Test
    @DisplayName("Should find node by UUID")
    void testFindNodeByUuid() {
        scene.addRootNode(root1);
        scene.load();
        assertEquals(root1, scene.findNodeByUuid(root1.getUuid()));
    }
    
    @Test
    @DisplayName("Should get all nodes")
    void testGetAllNodes() {
        scene.addRootNode(root1);
        scene.addRootNode(root2);
        root1.addChild(child);
        
        List<Node> allNodes = scene.getAllNodes();
        
        assertEquals(4, allNodes.size());
    }
    
    // =========================================================================
    // Lifecycle Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should load scene")
    void testLoad() {
        scene.addRootNode(root1);
        root1.addChild(child);
        
        scene.load();
        
        assertTrue(scene.isLoaded());
        assertTrue(root1.isAttached());
        assertTrue(child.isAttached());
    }
    
    @Test
    @DisplayName("Should not load twice")
    void testLoadTwice() {
        scene.addRootNode(root1);
        
        scene.load();
        scene.load();
        
        assertTrue(scene.isLoaded());
    }
    
    @Test
    @DisplayName("Should ready scene")
    void testReady() {
        scene.addRootNode(root1);
        
        scene.ready();
        
        assertTrue(scene.isReady());
        assertTrue(root1.isReady());
    }
    
    @Test
    @DisplayName("Should unload scene")
    void testUnload() {
        scene.addRootNode(root1);
        scene.load();
        scene.ready();
        
        scene.unload();
        
        assertFalse(scene.isLoaded());
        assertFalse(scene.isReady());
    }
    
    @Test
    @DisplayName("Should instantiate scene")
    void testInstantiate() {
        scene.addRootNode(root1);
        
        scene.instantiate();
        
        assertTrue(root1.isInstantiated());
    }
    
    @Test
    @DisplayName("Should update scene")
    void testUpdate() {
        scene.update(0.016f);
        // No exception means success
    }
    
    @Test
    @DisplayName("Should update all nodes in scene")
    void testUpdateAllNodes() {
        scene.addRootNode(root1);
        root1.addChild(child);
        
        final boolean[] root1Updated = {false};
        final boolean[] childUpdated = {false};
        
        root1.addComponent(new com.javablocks.core.component.Component() {
            @Override
            protected void onUpdate(float delta) {
                root1Updated[0] = true;
            }
        });
        
        child.addComponent(new com.javablocks.core.component.Component() {
            @Override
            protected void onUpdate(float delta) {
                childUpdated[0] = true;
            }
        });
        
        scene.load();
        scene.update(0.016f);
        
        assertTrue(root1Updated[0]);
        assertTrue(childUpdated[0]);
    }
    
    // =========================================================================
    // Nested Scene Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should add child scene")
    void testAddChildScene() {
        Scene childScene = new Scene("ChildScene");
        
        assertTrue(scene.addChild(childScene));
        assertEquals(1, scene.getChildren().size());
        assertEquals(scene, childScene.getParent());
    }
    
    @Test
    @DisplayName("Should not add duplicate child scene")
    void testAddDuplicateChildScene() {
        Scene childScene = new Scene();
        scene.addChild(childScene);
        assertFalse(scene.addChild(childScene));
    }
    
    @Test
    @DisplayName("Should remove child scene")
    void testRemoveChildScene() {
        Scene childScene = new Scene();
        scene.addChild(childScene);
        
        assertTrue(scene.removeChild(childScene));
        assertEquals(0, scene.getChildren().size());
    }
    
    @Test
    @DisplayName("Should load child scene with parent")
    void testChildSceneLoad() {
        Scene childScene = new Scene();
        scene.addChild(childScene);
        scene.load();
        
        assertTrue(childScene.isLoaded());
    }
    
    // =========================================================================
    // State Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should set scene active")
    void testSetActive() {
        scene.setActive(true);
        assertTrue(scene.isActive());
    }
    
    @Test
    @DisplayName("Should pause scene")
    void testPause() {
        scene.setPaused(true);
        assertTrue(scene.isPaused());
    }
    
    @Test
    @DisplayName("Should set time scale")
    void testTimeScale() {
        scene.setTimeScale(0.5f);
        assertEquals(0.5f, scene.getTimeScale());
    }
    
    @Test
    @DisplayName("Time scale should not be negative")
    void testTimeScaleNegative() {
        scene.setTimeScale(-1.0f);
        assertEquals(0.0f, scene.getTimeScale());
    }
    
    @Test
    @DisplayName("Should enable/disable physics")
    void testPhysicsEnabled() {
        scene.setPhysicsEnabled(false);
        assertFalse(scene.isPhysicsEnabled());
    }
    
    // =========================================================================
    // Copy Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should copy scene")
    void testCopy() {
        scene.addRootNode(root1);
        root1.addChild(child);
        
        Scene copy = scene.copy();
        
        assertNotEquals(scene.getUuid(), copy.getUuid());
        assertEquals(scene.getName(), copy.getName());
        assertEquals(1, copy.getRootNodeCount());
        assertEquals(2, copy.getAllNodes().size());
    }
    
    // =========================================================================
    // Count Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should return correct node count")
    void testGetNodeCount() {
        scene.addRootNode(root1);
        root1.addChild(child);
        
        assertEquals(2, scene.getNodeCount());
    }
    
    @Test
    @DisplayName("Should return correct component count")
    void testGetComponentCount() {
        scene.addRootNode(root1);
        root1.addComponent(new TestComponent());
        scene.load();
        
        assertEquals(1, scene.getComponentCount());
    }
    
    // =========================================================================
    // Equality Tests
    // =========================================================================
    
    @Test
    @DisplayName("Scenes should be equal by UUID")
    void testEquality() {
        Scene scene1 = new Scene();
        Scene scene2 = new Scene();
        
        assertNotEquals(scene1, scene2);
        assertEquals(scene1, scene1);
    }
    
    @Test
    @DisplayName("Scene hash code should be based on UUID")
    void testHashCode() {
        Scene scene1 = new Scene();
        Scene scene2 = new Scene();
        
        assertNotEquals(scene1.hashCode(), scene2.hashCode());
    }
    
    @Test
    @DisplayName("Scene toString should contain info")
    void testToString() {
        scene.addRootNode(root1);
        
        String str = scene.toString();
        
        assertTrue(str.contains("TestScene"));
        assertTrue(str.contains("rootNodeCount=1"));
    }
    
    // =========================================================================
    // Test Component Helper Class
    // =========================================================================
    
    private static class TestComponent extends com.javablocks.core.component.Component {
    }
}
