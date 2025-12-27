package com.javablocks.core.system;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import com.javablocks.core.scene.Scene;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the System and SystemManager classes.
 * Tests cover system lifecycle, registration, and update ordering.
 */
class SystemTest {
    
    private SystemManager manager;
    private TestSystem system1;
    private TestSystem system2;
    private TestSystem system3;
    
    @BeforeEach
    void setUp() {
        manager = SystemManager.getInstance();
        manager.shutdown();
        
        system1 = new TestSystem("System1", 1);
        system2 = new TestSystem("System2", 2);
        system3 = new TestSystem("System3", 3);
    }
    
    // =========================================================================
    // System Lifecycle Tests
    // =========================================================================
    
    @Test
    @DisplayName("System should have name and priority")
    void testSystemNameAndPriority() {
        assertEquals("TestSystem", system1.getName());
        assertEquals(1, system1.getPriority());
    }
    
    @Test
    @DisplayName("System should initialize once")
    void testSystemInitialize() {
        system1.initialize();
        system1.initialize();
        
        assertTrue(system1.isInitialized());
        assertEquals(1, system1.initCount);
    }
    
    @Test
    @DisplayName("System should shutdown")
    void testSystemShutdown() {
        system1.initialize();
        system1.shutdown();
        
        assertFalse(system1.isInitialized());
    }
    
    @Test
    @DisplayName("System should update when active")
    void testSystemUpdate() {
        system1.initialize();
        system1.update(0.016f);
        
        assertEquals(1, system1.updateCount);
    }
    
    @Test
    @DisplayName("System should not update when inactive")
    void testSystemUpdateInactive() {
        system1.setActive(false);
        system1.initialize();
        system1.update(0.016f);
        
        assertEquals(0, system1.updateCount);
    }
    
    @Test
    @DisplayName("System should not update when uninitialized")
    void testSystemUpdateUninitialized() {
        system1.update(0.016f);
        
        assertEquals(0, system1.updateCount);
    }
    
    @Test
    @DisplayName("System should have active state")
    void testSystemActive() {
        assertTrue(system1.isActive());
        
        system1.setActive(false);
        assertFalse(system1.isActive());
    }
    
    // =========================================================================
    // SystemManager Registration Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should register system successfully")
    void testRegisterSystem() {
        assertTrue(manager.registerSystem(system1));
        assertEquals(1, manager.getSystemCount());
    }
    
    @Test
    @DisplayName("Should not register null system")
    void testRegisterNullSystem() {
        assertFalse(manager.registerSystem(null));
        assertEquals(0, manager.getSystemCount());
    }
    
    @Test
    @DisplayName("Should not register duplicate system type")
    void testRegisterDuplicate() {
        manager.registerSystem(system1);
        assertFalse(manager.registerSystem(new TestSystem("Duplicate", 0)));
        assertEquals(1, manager.getSystemCount());
    }
    
    @Test
    @DisplayName("Should unregister system successfully")
    void testUnregisterSystem() {
        manager.registerSystem(system1);
        assertTrue(manager.unregisterSystem(system1));
        assertEquals(0, manager.getSystemCount());
    }
    
    @Test
    @DisplayName("Should unregister system by class")
    void testUnregisterSystemByClass() {
        manager.registerSystem(system1);
        manager.unregisterSystem(TestSystem.class);
        assertEquals(0, manager.getSystemCount());
    }
    
    @Test
    @DisplayName("Should get system by class")
    void testGetSystem() {
        manager.registerSystem(system1);
        
        TestSystem retrieved = manager.getSystem(TestSystem.class);
        
        assertNotNull(retrieved);
        assertEquals(system1, retrieved);
    }
    
    @Test
    @DisplayName("Should get system by name")
    void testGetSystemByName() {
        manager.registerSystem(system1);
        
        System retrieved = manager.getSystem("System1");
        
        assertNotNull(retrieved);
        assertEquals(system1, retrieved);
    }
    
    @Test
    @DisplayName("Should get all systems")
    void testGetSystems() {
        manager.registerSystem(system1);
        manager.registerSystem(system2);
        
        assertEquals(2, manager.getSystems().size());
    }
    
    // =========================================================================
    // SystemManager Initialization Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should initialize all systems")
    void testManagerInitialize() {
        manager.registerSystem(system1);
        manager.registerSystem(system2);
        
        manager.initialize();
        
        assertTrue(system1.isInitialized());
        assertTrue(system2.isInitialized());
    }
    
    @Test
    @DisplayName("Should shutdown all systems")
    void testManagerShutdown() {
        manager.registerSystem(system1);
        manager.initialize();
        manager.shutdown();
        
        assertFalse(system1.isInitialized());
        assertEquals(0, manager.getSystemCount());
    }
    
    @Test
    @DisplayName("Should initialize on first update")
    void testInitializeOnUpdate() {
        manager.registerSystem(system1);
        
        manager.update(0.016f);
        
        assertTrue(system1.isInitialized());
    }
    
    // =========================================================================
    // SystemManager Update Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should update all systems")
    void testManagerUpdate() {
        manager.registerSystem(system1);
        manager.registerSystem(system2);
        manager.initialize();
        
        manager.update(0.016f);
        
        assertEquals(1, system1.updateCount);
        assertEquals(1, system2.updateCount);
    }
    
    @Test
    @DisplayName("Should update systems in priority order")
    void testUpdateOrder() {
        manager.registerSystem(system3);
        manager.registerSystem(system1);
        manager.registerSystem(system2);
        manager.initialize();
        
        manager.update(0.016f);
        
        // Systems should be updated in priority order
        assertTrue(system1.updateOrder[0] < system2.updateOrder[0]);
        assertTrue(system2.updateOrder[0] < system3.updateOrder[0]);
    }
    
    @Test
    @DisplayName("Should update physics on all systems")
    void testManagerPhysicsUpdate() {
        manager.registerSystem(system1);
        manager.initialize();
        
        manager.physicsUpdate(0.016f);
        
        assertEquals(1, system1.physicsUpdateCount);
    }
    
    // =========================================================================
    // Scene Management Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should set current scene")
    void testSetScene() {
        Scene scene = new Scene();
        
        manager.setScene(scene);
        
        assertEquals(scene, manager.getScene());
    }
    
    @Test
    @DisplayName("Should notify scene loaded")
    void testNotifySceneLoaded() {
        manager.registerSystem(system1);
        manager.initialize();
        
        Scene scene = new Scene();
        manager.notifySceneLoaded(scene);
        
        assertEquals(1, system1.sceneLoadedCount);
    }
    
    @Test
    @DisplayName("Should notify scene unloaded")
    void testNotifySceneUnloaded() {
        manager.registerSystem(system1);
        manager.initialize();
        
        Scene scene = new Scene();
        manager.notifySceneUnloaded(scene);
        
        assertEquals(1, system1.sceneUnloadedCount);
    }
    
    @Test
    @DisplayName("Should call onSceneAttached")
    void testOnSceneAttached() {
        manager.registerSystem(system1);
        manager.initialize();
        
        Scene scene = new Scene();
        manager.setScene(scene);
        
        assertEquals(1, system1.sceneAttachedCount);
        assertEquals(scene, system1.currentScene);
    }
    
    @Test
    @DisplayName("Should call onSceneDetached")
    void testOnSceneDetached() {
        manager.registerSystem(system1);
        manager.initialize();
        
        Scene scene = new Scene();
        manager.setScene(scene);
        manager.setScene(null);
        
        assertEquals(1, system1.sceneDetachedCount);
    }
    
    // =========================================================================
    // Utility Tests
    // =========================================================================
    
    @Test
    @DisplayName("Manager should report initialized state")
    void testManagerInitialized() {
        assertFalse(manager.isInitialized());
        
        manager.initialize();
        
        assertTrue(manager.isInitialized());
    }
    
    @Test
    @DisplayName("SystemManager toString should contain info")
    void testManagerToString() {
        manager.registerSystem(system1);
        
        String str = manager.toString();
        
        assertTrue(str.contains("systemCount=1"));
    }
    
    // =========================================================================
    // Test System Helper Class
    // =========================================================================
    
    private static class TestSystem extends System {
        int initCount = 0;
        int updateCount = 0;
        int physicsUpdateCount = 0;
        int sceneLoadedCount = 0;
        int sceneUnloadedCount = 0;
        int sceneAttachedCount = 0;
        int sceneDetachedCount = 0;
        int[] updateOrder = new int[1];
        int orderCounter = 0;
        Scene currentScene = null;
        
        TestSystem(String name, int priority) {
            super(name, priority);
        }
        
        @Override
        protected void onInitialize() {
            initCount++;
        }
        
        @Override
        protected void onUpdate(float delta) {
            updateOrder[0] = orderCounter++;
            updateCount++;
        }
        
        @Override
        protected void onPhysicsUpdate(float delta) {
            physicsUpdateCount++;
        }
        
        @Override
        public void onSceneLoaded(Scene scene) {
            sceneLoadedCount++;
        }
        
        @Override
        public void onSceneUnloaded(Scene scene) {
            sceneUnloadedCount++;
        }
        
        @Override
        public void onSceneAttached(Scene scene) {
            sceneAttachedCount++;
            currentScene = scene;
        }
        
        @Override
        public void onSceneDetached() {
            sceneDetachedCount++;
            currentScene = null;
        }
    }
}
