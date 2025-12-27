package com.javablocks.core.signal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the Signal class.
 * Tests cover signal connection, emission, disconnection, and grouping.
 */
class SignalTest {
    
    private Signal<String> signal;
    private AtomicInteger callCount;
    private String lastValue;
    
    @BeforeEach
    void setUp() {
        signal = new Signal<>();
        callCount = new AtomicInteger(0);
        lastValue = null;
    }
    
    // =========================================================================
    // Connection Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should connect handler successfully")
    void testConnect() {
        SignalHandler<String> handler = createHandler();
        
        SignalConnection connection = signal.connect(handler);
        
        assertNotNull(connection);
        assertEquals(1, signal.getHandlerCount());
        assertTrue(signal.isConnected(handler));
    }
    
    @Test
    @DisplayName("Should connect consumer successfully")
    void testConnectConsumer() {
        SignalConnection connection = signal.connect(value -> {
            callCount.incrementAndGet();
            lastValue = value;
        });
        
        assertNotNull(connection);
        assertEquals(1, signal.getHandlerCount());
    }
    
    @Test
    @DisplayName("Should connect handler with group")
    void testConnectWithGroup() {
        signal.connect(value -> {}, "testGroup");
        
        assertEquals(1, signal.getGroup("testGroup").size());
    }
    
    @Test
    @DisplayName("Should connect once handler")
    void testConnectOnce() {
        signal.connectOnce(value -> callCount.incrementAndGet());
        
        signal.emit("test1");
        signal.emit("test2");
        
        assertEquals(1, callCount.get());
    }
    
    @Test
    @DisplayName("Should not connect null handler")
    void testConnectNull() {
        assertThrows(IllegalArgumentException.class, () -> {
            signal.connect((SignalHandler<String>) null);
        });
    }
    
    // =========================================================================
    // Disconnection Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should disconnect handler successfully")
    void testDisconnect() {
        SignalHandler<String> handler = createHandler();
        signal.connect(handler);
        
        signal.disconnect(handler);
        
        assertEquals(0, signal.getHandlerCount());
        assertFalse(signal.isConnected(handler));
    }
    
    @Test
    @DisplayName("Should disconnect by ID")
    void testDisconnectById() {
        SignalHandler<String> handler = createHandler();
        SignalConnection connection = signal.connect(handler);
        
        signal.disconnect(connection.getHandlerId());
        
        assertEquals(0, signal.getHandlerCount());
    }
    
    @Test
    @DisplayName("Should disconnect all handlers")
    void testDisconnectAll() {
        signal.connect(value -> {});
        signal.connect(value -> {});
        
        signal.disconnectAll();
        
        assertEquals(0, signal.getHandlerCount());
    }
    
    @Test
    @DisplayName("Should disconnect group")
    void testDisconnectGroup() {
        signal.connect(value -> {}, "group1");
        signal.connect(value -> {}, "group2");
        
        signal.disconnectGroup("group1");
        
        assertEquals(1, signal.getHandlerCount());
        assertEquals(0, signal.getGroup("group1").size());
        assertEquals(1, signal.getGroup("group2").size());
    }
    
    @Test
    @DisplayName("Should handle disconnect of non-connected handler")
    void testDisconnectNonConnected() {
        SignalHandler<String> handler = createHandler();
        
        // Should not throw
        signal.disconnect(handler);
        
        assertEquals(0, signal.getHandlerCount());
    }
    
    // =========================================================================
    // Emission Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should emit signal to connected handlers")
    void testEmit() {
        signal.connect(value -> {
            callCount.incrementAndGet();
            lastValue = value;
        });
        
        signal.emit("testValue");
        
        assertEquals(1, callCount.get());
        assertEquals("testValue", lastValue);
    }
    
    @Test
    @DisplayName("Should emit signal with null data")
    void testEmitNull() {
        AtomicBoolean called = new AtomicBoolean(false);
        signal.connect(value -> {
            called.set(true);
        });
        
        signal.emit();
        
        assertTrue(called.get());
    }
    
    @Test
    @DisplayName("Should emit signal to multiple handlers")
    void testEmitMultipleHandlers() {
        signal.connect(value -> callCount.incrementAndGet());
        signal.connect(value -> callCount.incrementAndGet());
        signal.connect(value -> callCount.incrementAndGet());
        
        signal.emit("test");
        
        assertEquals(3, callCount.get());
    }
    
    @Test
    @DisplayName("Should not emit to disconnected handlers")
    void testEmitToDisconnectedHandler() {
        SignalHandler<String> handler = createHandler();
        signal.connect(handler);
        signal.disconnect(handler);
        
        signal.emit("test");
        
        assertFalse(handler.isConnected());
    }
    
    @Test
    @DisplayName("Should not emit if no handlers connected")
    void testEmitNoHandlers() {
        // Should not throw
        signal.emit("test");
    }
    
    // =========================================================================
    // Query Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should return correct handler count")
    void testGetHandlerCount() {
        assertEquals(0, signal.getHandlerCount());
        
        signal.connect(value -> {});
        assertEquals(1, signal.getHandlerCount());
        
        signal.connect(value -> {});
        assertEquals(2, signal.getHandlerCount());
    }
    
    @Test
    @DisplayName("Should report has handlers correctly")
    void testHasHandlers() {
        assertFalse(signal.hasHandlers());
        
        signal.connect(value -> {});
        assertTrue(signal.hasHandlers());
    }
    
    @Test
    @DisplayName("Should get all handlers")
    void testGetHandlers() {
        SignalHandler<String> handler1 = createHandler();
        SignalHandler<String> handler2 = createHandler();
        
        signal.connect(handler1);
        signal.connect(handler2);
        
        assertEquals(2, signal.getHandlers().size());
    }
    
    @Test
    @DisplayName("Should get all group names")
    void testGetGroupNames() {
        signal.connect(value -> {}, "group1");
        signal.connect(value -> {}, "group2");
        
        assertTrue(signal.getGroupNames().contains("group1"));
        assertTrue(signal.getGroupNames().contains("group2"));
    }
    
    // =========================================================================
    // Metadata Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should set signal name")
    void testSetName() {
        signal.setName("TestSignal");
        assertEquals("TestSignal", signal.getName());
    }
    
    @Test
    @DisplayName("Should set signal description")
    void testSetDescription() {
        signal.setDescription("A test signal");
        assertEquals("A test signal", signal.getDescription());
    }
    
    // =========================================================================
    // SignalConnection Tests
    // =========================================================================
    
    @Test
    @DisplayName("Should create connection object")
    void testConnectionObject() {
        SignalHandler<String> handler = createHandler();
        SignalConnection connection = signal.connect(handler);
        
        assertNotNull(connection);
        assertTrue(connection.isConnected());
    }
    
    @Test
    @DisplayName("Should disconnect via connection object")
    void testConnectionDisconnect() {
        SignalHandler<String> handler = createHandler();
        SignalConnection connection = signal.connect(handler);
        
        connection.disconnect();
        
        assertFalse(connection.isConnected());
        assertFalse(signal.hasHandlers());
    }
    
    @Test
    @DisplayName("Connection should track auto-disconnect")
    void testConnectionAutoDisconnect() {
        SignalConnection connection = signal.connectOnce(value -> {});
        
        assertTrue(connection.isAutoDisconnect());
    }
    
    @Test
    @DisplayName("Connection equals should work by handler ID")
    void testConnectionEquality() {
        SignalHandler<String> handler = createHandler();
        SignalConnection connection1 = signal.connect(handler);
        
        // Create another connection to same handler
        SignalConnection connection2 = new SignalConnection(signal, handler);
        
        assertEquals(connection1, connection2);
    }
    
    // =========================================================================
    // Iterable Tests
    // =========================================================================
    
    @Test
    @DisplayName("Signal should be iterable over handlers")
    void testIterable() {
        SignalHandler<String> handler1 = createHandler();
        SignalHandler<String> handler2 = createHandler();
        
        signal.connect(handler1);
        signal.connect(handler2);
        
        int count = 0;
        for (SignalHandler<String> handler : signal) {
            count++;
            assertTrue(signal.getHandlers().contains(handler));
        }
        
        assertEquals(2, count);
    }
    
    // =========================================================================
    // ToString Tests
    // =========================================================================
    
    @Test
    @DisplayName("Signal toString should contain info")
    void testToString() {
        signal.setName("TestSignal");
        signal.connect(value -> {});
        
        String str = signal.toString();
        
        assertTrue(str.contains("TestSignal"));
        assertTrue(str.contains("handlerCount=1"));
    }
    
    // =========================================================================
    // Helper Methods
    // =========================================================================
    
    private SignalHandler<String> createHandler() {
        return new SignalHandler<String>() {
            private final UUID id = UUID.randomUUID();
            private final AtomicBoolean connected = new AtomicBoolean(true);
            private final AtomicBoolean autoDisconnect = new AtomicBoolean(false);
            private int priority = 0;
            private final Object owner = null;
            
            @Override
            public UUID getId() {
                return id;
            }
            
            @Override
            public void invoke(String data) {
                callCount.incrementAndGet();
                lastValue = data;
            }
            
            @Override
            public boolean isConnected() {
                return connected.get();
            }
            
            @Override
            public void setConnected(boolean connected) {
                this.connected.set(connected);
            }
            
            @Override
            public boolean isAutoDisconnect() {
                return autoDisconnect.get();
            }
            
            @Override
            public void setAutoDisconnect(boolean autoDisconnect) {
                this.autoDisconnect.set(autoDisconnect);
            }
            
            @Override
            public int getPriority() {
                return priority;
            }
            
            @Override
            public void setPriority(int priority) {
                this.priority = priority;
            }
            
            @Override
            public Object getOwner() {
                return owner;
            }
        };
    }
}
