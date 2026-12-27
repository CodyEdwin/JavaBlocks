package com.javablocks.client.html;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure-Java browser platform adapter: WebSocket endpoint derivation for the JavaBlocks game server
 * and GWT/WebGL export metadata. Producing the browser bundle requires the LibGDX GWT backend and a
 * GWT SDK, which are external to this pure-JVM build.
 */
public final class HtmlPlatformAdapter {
    public static final String PLATFORM = "html";

    private HtmlPlatformAdapter() {
    }

    /**
     * Derives a WebSocket URL from the page URL: https -> wss, http -> ws; an explicit port overrides
     * the page port and {@code path} is normalized to start with '/'.
     */
    public static String websocketUrl(String pageUrl, int port, String path) {
        if (pageUrl == null || pageUrl.isBlank()) throw new IllegalArgumentException("pageUrl required");
        URI uri;
        try {
            uri = URI.create(pageUrl.trim());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid page URL: " + pageUrl);
        }
        String scheme = uri.getScheme() == null ? "http" : uri.getScheme().toLowerCase();
        String wsScheme = switch (scheme) {
            case "https", "wss" -> "wss";
            case "http", "ws" -> "ws";
            default -> throw new IllegalArgumentException("Unsupported web scheme: " + scheme);
        };
        String host = uri.getHost();
        if (host == null || host.isBlank()) throw new IllegalArgumentException("URL has no host");
        int chosenPort = port > 0 ? port : (uri.getPort() > 0 ? uri.getPort() : (wsScheme.equals("wss") ? 443 : 80));
        boolean defaultPort = (wsScheme.equals("ws") && chosenPort == 80) || (wsScheme.equals("wss") && chosenPort == 443);
        String normalizedPath = path == null || path.isBlank() ? "/" : (path.startsWith("/") ? path : "/" + path);
        return wsScheme + "://" + host + (defaultPort ? "" : ":" + chosenPort) + normalizedPath;
    }

    public static Map<String, Object> exportProfile() {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("platform", PLATFORM);
        profile.put("backend", "gdx-backend-gwt");
        profile.put("artifact", "HTML/JS/WASM web bundle");
        profile.put("toolchain", "GWT SDK + LibGDX GWT backend (TeaVM optional)");
        profile.put("availableInThisEnvironment", false);
        profile.put("rendering", "WebGL 2 via GWT canvas");
        profile.put("networking", "WebSocket + REST");
        profile.put("notes", "Use GWT modules under html/ and serve the compiled war/ with correct MIME types; core stays pure Java.");
        return profile;
    }
}
