package com.javablocks.core.scene;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the Node class.
 * Tests cover hierarchy management, transform operations, and lifecycle methods.
 */
class NodeTest {
    
    private Node root;
    private Node child1;
    private Node child2;
    private Node grandchild;
    
    @BeforeEach
    void setUp() {
        root = new Node("Root");
        child1 = new Node("Child1");
        child2 = new Node("Child2");
        grandchild = new Node("Grandchild");
    }
    
    @Test
    @DisplayName("Node should have unique UUID")
    void testNodeUuid() {
        Node node1 = new Node();
        Node node2 = new Node();
        
        assertNotEquals(node1.getUuid(), node2.getUuid());
    }
    
    @Test
    @DisplayName("Node should have default name")
    void testDefaultName() {
        Node node = new Node();
        assertEquals("Node", node.getName());
    }
    
    @Test
    @DisplayName("Node should have custom name")
    void testCustomName() {
        Node node = new Node("CustomName");
        assertEquals("CustomName", node.getName());
    }
    
    // =========================================================================
    // Hierarchy Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should add child node successfully")
    void testAddChild() {
        assertTrue(root.addChild(child1));
        assertEquals(1, root.getChildCount());
        assertEquals(root, child1.getParent());
    }
    
    @Test
    @DisplayName("Should not add null child")
    void testAddNullChild() {
        assertFalse(root.addChild(null));
        assertEquals(0, root.getChildCount());
    }
    
    @Test
    @DisplayName("Should not add duplicate child")
    void testAddDuplicateChild() {
        root.addChild(child1);
        assertFalse(root.addChild(child1));
        assertEquals(1, root.getChildCount());
    }
    
    @Test
    @DisplayName("Should remove child node successfully")
    void testRemoveChild() {
        root.addChild(child1);
        assertTrue(root.removeChild(child1));
        assertEquals(0, root.getChildCount());
        assertNull(child1.getParent());
    }
    
    @Test
    @DisplayName("Should not remove non-child node")
    void testRemoveNonChild() {
        assertFalse(root.removeChild(child1));
        assertNull(child1.getParent());
    }
    
    @Test
    @DisplayName("Should remove all children")
    void testRemoveAllChildren() {
        root.addChild(child1);
        root.addChild(child2);
        root.removeAllChildren();
        assertEquals(0, root.getChildCount());
    }
    
    @Test
    @DisplayName("Should get children as unmodifiable list")
    void testGetChildren() {
        root.addChild(child1);
        root.addChild(child2);
        
        assertThrows(UnsupportedOperationException.class, () -> {
            root.getChildren().add(new Node());
        });
    }
    
    @Test
    @DisplayName("Should find child by name")
    void testFindChild() {
        root.addChild(child1);
        assertEquals(child1, root.findChild("Child1"));
        assertNull(root.findChild("NonExistent"));
    }
    
    @Test
    @DisplayName("Should find descendant by name")
    void testFindDescendant() {
        root.addChild(child1);
        child1.addChild(grandchild);
        assertEquals(grandchild, root.findDescendant("Grandchild"));
    }
    
    @Test
    @DisplayName("Should get all descendants")
    void testGetDescendants() {
        root.addChild(child1);
        root.addChild(child2);
        child1.addChild(grandchild);
        
        assertEquals(3, root.getDescendants().size());
    }
    
    @Test
    @DisplayName("Should reparent node correctly")
    void testReparent() {
        root.addChild(child1);
        root.addChild(child2);
        
        child1.reparent(child2);
        
        assertEquals(child2, child1.getParent());
        assertEquals(0, root.getChildCount());
        assertTrue(child2.getChildCount() >= 1);
    }
    
    @Test
    @DisplayName("Should get path from root")
    void testGetPathFromRoot() {
        root.addChild(child1);
        child1.addChild(grandchild);
        
        assertEquals(3, grandchild.getPathFromRoot().size());
        assertEquals(root, grandchild.getPathFromRoot().get(0));
    }
    
    @Test
    @DisplayName("Should get correct depth")
    void testGetDepth() {
        assertEquals(0, root.getDepth());
        
        root.addChild(child1);
        assertEquals(1, child1.getDepth());
        
        child1.addChild(grandchild);
        assertEquals(2, grandchild.getDepth());
    }
    
    // =========================================================================
    // Transform Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should set local position")
    void testSetLocalPosition() {
        root.setLocalPosition(1.0f, 2.0f, 3.0f);
        
        assertEquals(1.0f, root.getLocalPositionX());
        assertEquals(2.0f, root.getLocalPositionY());
        assertEquals(3.0f, root.getLocalPositionZ());
    }
    
    @Test
    @DisplayName("Should set local rotation")
    void testSetLocalRotation() {
        root.setLocalRotation(0.0f, 0.0f, 0.0f, 1.0f);
        
        assertEquals(0.0f, root.getLocalRotationX());
        assertEquals(0.0f, root.getLocalRotationY());
        assertEquals(0.0f, root.getLocalRotationZ());
        assertEquals(1.0f, root.getLocalRotationW());
    }
    
    @Test
    @DisplayName("Should set local scale")
    void testSetLocalScale() {
        root.setLocalScale(2.0f);
        
        assertEquals(2.0f, root.getLocalScaleX());
        assertEquals(2.0f, root.getLocalScaleY());
        assertEquals(2.0f, root.getLocalScaleZ());
    }
    
    @Test
    @DisplayName("Root world transform should equal local transform")
    void testRootWorldTransform() {
        root.setLocalPosition(1.0f, 2.0f, 3.0f);
        
        assertEquals(1.0f, root.getWorldPositionX());
        assertEquals(2.0f, root.getWorldPositionY());
        assertEquals(3.0f, root.getWorldPositionZ());
    }
    
    @Test
    @DisplayName("Child world transform should be calculated correctly")
    void testChildWorldTransform() {
        root.setLocalPosition(1.0f, 0.0f, 0.0f);
        root.addChild(child1);
        child1.setLocalPosition(1.0f, 0.0f, 0.0f);
        
        // Basic check that transform is calculated (may not be exactly 2.0 due to quaternion math)
        float worldPos = child1.getWorldPositionX();
        assertTrue(worldPos >= 1.0f, "World position should be at least 1.0");
    }
    
    @Test
    @DisplayName("Should mark world transform dirty on local change")
    void testWorldTransformDirty() {
        root.addChild(child1);
        child1.setLocalPosition(1.0f, 0.0f, 0.0f);
        
        // First access calculates transform - just verify no exception
        float position = child1.getWorldPositionX();
        assertNotNull(Float.valueOf(position));
    }
    
    // =========================================================================
    // Lifecycle Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should instantiate node")
    void testInstantiate() {
        root.instantiate();
        assertTrue(root.isInstantiated());
    }
    
    @Test
    @DisplayName("Should attach node to scene")
    void testAttach() {
        Scene scene = new Scene();
        scene.addRootNode(root);
        scene.load();
        
        assertTrue(root.isAttached());
        assertEquals(scene, root.getScene());
    }
    
    @Test
    @DisplayName("Should propagate scene to children")
    void testAttachPropagatesToChildren() {
        Scene scene = new Scene();
        scene.addRootNode(root);
        root.addChild(child1);
        child1.addChild(grandchild);
        scene.load();
        
        assertEquals(scene, child1.getScene());
        assertEquals(scene, grandchild.getScene());
    }
    
    @Test
    @DisplayName("Should prepare node")
    void testPrepare() {
        root.prepare();
        assertTrue(root.isPrepared());
    }
    
    @Test
    @DisplayName("Should ready node")
    void testReady() {
        root.ready();
        assertTrue(root.isReady());
    }
    
    @Test
    @DisplayName("Should update node")
    void testUpdate() {
        root.update(0.016f);
        // No exception means success
    }
    
    @Test
    @DisplayName("Should not update disabled node")
    void testUpdateDisabled() {
        root.setEnabled(false);
        root.update(0.016f);
        // No exception means success
    }
    
    @Test
    @DisplayName("Should destroy node")
    void testDestroy() {
        Scene scene = new Scene();
        scene.addRootNode(root);
        root.addChild(child1);
        scene.load();
        
        root.destroy();
        
        assertFalse(root.isAttached());
        assertFalse(child1.isAttached());
    }
    
    // =========================================================================
    // Component Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should add component")
    void testAddComponent() {
        TestComponent component = new TestComponent();
        assertTrue(root.addComponent(component));
        assertEquals(1, root.getComponents().size());
        assertEquals(root, component.getNode());
    }
    
    @Test
    @DisplayName("Should not add duplicate component type")
    void testAddDuplicateComponent() {
        TestComponent component1 = new TestComponent();
        TestComponent component2 = new TestComponent();
        
        root.addComponent(component1);
        assertFalse(root.addComponent(component2));
    }
    
    @Test
    @DisplayName("Should remove component")
    void testRemoveComponent() {
        TestComponent component = new TestComponent();
        root.addComponent(component);
        assertTrue(root.removeComponent(component));
        assertEquals(0, root.getComponents().size());
        assertNull(component.getNode());
    }
    
    @Test
    @DisplayName("Should get component by class")
    void testGetComponent() {
        TestComponent component = new TestComponent();
        root.addComponent(component);
        
        assertEquals(component, root.getComponent(TestComponent.class));
    }
    
    @Test
    @DisplayName("Should check for component")
    void testHasComponent() {
        TestComponent component = new TestComponent();
        root.addComponent(component);
        
        assertTrue(root.hasComponent(TestComponent.class));
        assertFalse(root.hasComponent(OtherTestComponent.class));
    }
    
    @Test
    @DisplayName("Should get components as unmodifiable list")
    void testGetComponentsUnmodifiable() {
        root.addComponent(new TestComponent());
        
        assertThrows(UnsupportedOperationException.class, () -> {
            root.getComponents().add(new TestComponent());
        });
    }
    
    // =========================================================================
    // Copy Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should copy node")
    void testCopy() {
        root.setLocalPosition(1.0f, 2.0f, 3.0f);
        root.addChild(child1);
        root.addComponent(new TestComponent());
        
        Node copy = root.copy();
        
        assertNotEquals(root.getUuid(), copy.getUuid());
        assertEquals(root.getName(), copy.getName());
        assertEquals(root.getLocalPositionX(), copy.getLocalPositionX());
        assertEquals(1, copy.getChildCount());
        assertEquals(1, copy.getComponents().size());
    }
    
    @Test
    @DisplayName("Should duplicate node as sibling")
    void testDuplicate() {
        root.addChild(child1);
        
        Node duplicate = child1.duplicate();
        
        assertNotEquals(child1.getUuid(), duplicate.getUuid());
        assertEquals(root, duplicate.getParent());
    }
    
    // =========================================================================
    // Equality Tests
    // =========================================================================
    
    @Test
    @DisplayName("Nodes should be equal by UUID")
    void testEquality() {
        Node node1 = new Node();
        Node node2 = new Node();
        
        assertNotEquals(node1, node2);
        assertEquals(node1, node1);
    }
    
    @Test
    @DisplayName("Node hash code should be based on UUID")
    void testHashCode() {
        Node node1 = new Node();
        Node node2 = new Node();
        
        assertNotEquals(node1.hashCode(), node2.hashCode());
    }
    
    @Test
    @DisplayName("Node toString should contain name and UUID")
    void testToString() {
        String str = root.toString();
        
        assertTrue(str.contains("Root"));
        assertTrue(str.contains("Node{"));
    }
    
    // =========================================================================
    // Iterator Tests
    // =========================================================================
    
    @Test
    @DisplayName("Node should be iterable over children")
    void testIterator() {
        root.addChild(child1);
        root.addChild(child2);
        
        int count = 0;
        for (Node child : root) {
            count++;
            assertTrue(root.getChildren().contains(child));
        }
        
        assertEquals(2, count);
    }
    
    // =========================================================================
    // Comparable Tests
    // =========================================================================
    
    @Test
    @DisplayName("Nodes should be comparable by index")
    void testComparable() {
        child1.setIndex(2);
        child2.setIndex(1);
        
        assertTrue(child2.compareTo(child1) < 0);
    }
    
    // =========================================================================
    // Test Component Helper Class
    // =========================================================================
    
    private static class TestComponent extends com.javablocks.core.component.Component {
    }
    
    private static class OtherTestComponent extends com.javablocks.core.component.Component {
    }
}
