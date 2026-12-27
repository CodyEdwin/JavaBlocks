package com.javablocks.core.resource;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Canonical Godot-style resource path ({@code res://folder/name.ext}). Paths are normalized,
 * validated and usable as stable asset identity/versioning keys.
 */
public final class ResourcePath {
    public static final String SCHEME = "res://";

    private final String normalized;

    private ResourcePath(String normalized) {
        this.normalized = normalized;
    }

    public static ResourcePath of(String raw) {
        if (raw == null) throw new IllegalArgumentException("Resource path must not be null");
        String value = raw.trim().replace('\\', '/');
        if (value.startsWith(SCHEME)) value = value.substring(SCHEME.length());
        while (value.startsWith("/")) value = value.substring(1);
        if (value.isEmpty()) throw new IllegalArgumentException("Resource path must not be empty");
        if (value.indexOf(':') >= 0) throw new IllegalArgumentException("Resource path must not contain ':'");
        if (value.indexOf('\0') >= 0) throw new IllegalArgumentException("Resource path contains NUL");
        Deque<String> segments = new ArrayDeque<>();
        for (String segment : value.split("/")) {
            if (segment.isEmpty() || ".".equals(segment)) continue;
            if ("..".equals(segment)) throw new IllegalArgumentException("Resource path must not contain '..': " + raw);
            if (!segment.matches("[A-Za-z0-9._@+-]+")) {
                throw new IllegalArgumentException("Resource path contains unsupported characters: " + raw);
            }
            segments.addLast(segment);
        }
        if (segments.isEmpty()) throw new IllegalArgumentException("Resource path has no file segment");
        StringBuilder sb = new StringBuilder(SCHEME);
        boolean first = true;
        for (String s : segments) {
            if (!first) sb.append('/');
            sb.append(s);
            first = false;
        }
        return new ResourcePath(sb.toString());
    }

    /** Resolves a relative path against the directory of {@code base} (which may be a file or folder). */
    public static ResourcePath resolve(String base, String relative) {
        ResourcePath basePath = of(base);
        if (relative == null || relative.isBlank()) return basePath;
        String rel = relative.replace('\\', '/');
        if (rel.startsWith(SCHEME)) return of(rel);
        String baseNoScheme = basePath.normalized.substring(SCHEME.length());
        StringBuilder combined = new StringBuilder();
        if (rel.startsWith("/")) {
            combined.append(rel.substring(1));
        } else {
            String dir = basePath.isDirectoryLike() ? baseNoScheme : basePath.parentRaw();
            if (!dir.isEmpty()) combined.append(dir).append('/');
            combined.append(rel);
        }
        // Resolve '.' and '..' lexically for relative references, never escaping the virtual root.
        Deque<String> stack = new ArrayDeque<>();
        for (String segment : combined.toString().split("/")) {
            if (segment.isEmpty() || ".".equals(segment)) continue;
            if ("..".equals(segment)) {
                if (stack.isEmpty()) throw new IllegalArgumentException("Relative path escapes res:// root: " + relative);
                stack.removeLast();
            } else {
                stack.addLast(segment);
            }
        }
        StringBuilder out = new StringBuilder();
        for (String segment : stack) {
            if (out.length() > 0) out.append('/');
            out.append(segment);
        }
        return of(out.toString());
    }

    private boolean isDirectoryLike() {
        String last = normalized.substring(normalized.lastIndexOf('/') + 1);
        return !last.contains(".");
    }

    private String parentRaw() {
        String noScheme = normalized.substring(SCHEME.length());
        int slash = noScheme.lastIndexOf('/');
        return slash < 0 ? "" : noScheme.substring(0, slash);
    }

    public String raw() {
        return normalized.substring(SCHEME.length());
    }

    public String fileName() {
        return normalized.substring(normalized.lastIndexOf('/') + 1);
    }

    public String parent() {
        return SCHEME + parentRaw();
    }

    /** Extension without the dot, lower-cased, or empty when the file has none. */
    public String extension() {
        String file = fileName();
        int dot = file.lastIndexOf('.');
        return dot < 0 ? "" : file.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public String baseName() {
        String file = fileName();
        int dot = file.lastIndexOf('.');
        return dot < 0 ? file : file.substring(0, dot);
    }

    public ResourcePath sibling(String fileName) {
        if (fileName.contains("/") || fileName.contains("\\") || "..".equals(fileName)) {
            throw new IllegalArgumentException("sibling requires a simple file name");
        }
        String p = parentRaw();
        return of((p.isEmpty() ? "" : p + "/") + fileName);
    }

    @Override
    public String toString() {
        return normalized;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ResourcePath other && normalized.equals(other.normalized);
    }

    @Override
    public int hashCode() {
        return normalized.hashCode();
    }
}
