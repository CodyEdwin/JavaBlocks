package com.javablocks.client.html;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class HtmlPlatformAdapterTest {
    @Test
    void derivesWebSocketUrlsAndDescribesGwtExport() {
        assertEquals("ws://localhost:8080/ws", HtmlPlatformAdapter.websocketUrl("http://localhost:8080/play", 0, "ws"));
        assertEquals("wss://game.javablocks.example/ws/game", HtmlPlatformAdapter.websocketUrl("https://game.javablocks.example/play?x=1", 0, "/ws/game"));
        assertEquals("ws://127.0.0.1:9000/game", HtmlPlatformAdapter.websocketUrl("http://127.0.0.1:8080/", 9000, "game"));
        assertEquals("wss://play.example.com:8443/ws", HtmlPlatformAdapter.websocketUrl("https://play.example.com/", 8443, "/ws"));
        assertEquals("wss://play.example.com/", HtmlPlatformAdapter.websocketUrl("https://play.example.com/", 443, null));
        assertEquals("ws://example.com/", HtmlPlatformAdapter.websocketUrl("http://example.com/", 80, ""));
        assertThrows(IllegalArgumentException.class, () -> HtmlPlatformAdapter.websocketUrl("ftp://example.com", 0, "/ws"));
        assertThrows(IllegalArgumentException.class, () -> HtmlPlatformAdapter.websocketUrl("", 0, "/ws"));
        assertThrows(IllegalArgumentException.class, () -> HtmlPlatformAdapter.websocketUrl("not a url", 0, "/ws"));

        Map<String, Object> profile = HtmlPlatformAdapter.exportProfile();
        assertEquals("html", profile.get("platform"));
        assertEquals("gdx-backend-gwt", profile.get("backend"));
        assertEquals(false, profile.get("availableInThisEnvironment"));
        assertTrue(profile.get("networking").toString().contains("WebSocket"));
    }
}
