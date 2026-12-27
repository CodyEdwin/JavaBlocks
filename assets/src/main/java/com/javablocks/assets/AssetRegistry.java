package com.javablocks.assets;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.javablocks.core.resource.ResourcePath;

/**
 * Versioned resource registry with dependency graph, history snapshots, rollback and topological
 * resolution. Paths are canonical {@code res://} ids, mirroring Godot's resource identity model.
 */
public final class AssetRegistry {
    private final Map<ResourcePath, AssetRecord> current = new LinkedHashMap<>();
    private final Map<ResourcePath, List<AssetRecord>> history = new LinkedHashMap<>();

    public synchronized AssetRecord put(ResourcePath path, String type, Map<String, Object> metadata,
                                        byte[] data, List<ResourcePath> dependencies) {
        if (path == null) throw new IllegalArgumentException("path required");
        AssetRecord previous = current.get(path);
        int version = previous == null ? 1 : previous.version() + 1;
        AssetRecord record = new AssetRecord(path, version, type, metadata, data, dependencies == null ? List.of() : dependencies);
        current.put(path, record);
        history.computeIfAbsent(path, key -> new ArrayList<>()).add(record);
        return record;
    }

    public synchronized AssetRecord find(ResourcePath path) {
        return current.get(path);
    }

    public synchronized AssetRecord find(String rawPath) {
        return current.get(ResourcePath.of(rawPath));
    }

    public synchronized AssetRecord require(ResourcePath path) {
        AssetRecord record = current.get(path);
        if (record == null) throw new IllegalArgumentException("Asset not found: " + path);
        return record;
    }

    public synchronized AssetRecord require(String rawPath) {
        return require(ResourcePath.of(rawPath));
    }

    public synchronized AssetRecord version(ResourcePath path, int version) {
        List<AssetRecord> versions = history.get(path);
        if (versions != null) {
            for (AssetRecord record : versions) if (record.version() == version) return record;
        }
        return null;
    }

    /** Returns all historical records (including the current one), oldest first. */
    public synchronized List<AssetRecord> history(ResourcePath path) {
        List<AssetRecord> versions = history.get(path);
        return versions == null ? List.of() : List.copyOf(versions);
    }

    /** Restores an older record's content under a new monotonically increasing version. */
    public synchronized AssetRecord rollback(ResourcePath path, int targetVersion) {
        AssetRecord target = version(path, targetVersion);
        if (target == null) throw new IllegalArgumentException("No version " + targetVersion + " for " + path);
        AssetRecord head = current.get(path);
        AssetRecord restored = target.withVersion(head.version() + 1);
        current.put(path, restored);
        history.computeIfAbsent(path, key -> new ArrayList<>()).add(restored);
        return restored;
    }

    public synchronized boolean remove(ResourcePath path) {
        if (!current.containsKey(path)) return false;
        for (AssetRecord record : current.values()) {
            if (!record.path().equals(path) && record.dependencies().contains(path)) {
                throw new IllegalStateException("Cannot remove " + path + ": required by " + record.path());
            }
        }
        current.remove(path);
        return true;
    }

    public synchronized int size() {
        return current.size();
    }

    public synchronized List<ResourcePath> paths() {
        return List.copyOf(current.keySet());
    }

    public synchronized List<AssetRecord> all() {
        return List.copyOf(current.values());
    }

    /** Direct dependents that declare {@code path} as a dependency. */
    public synchronized List<ResourcePath> dependentsOf(ResourcePath path) {
        List<ResourcePath> dependents = new ArrayList<>();
        for (AssetRecord record : current.values()) {
            if (record.dependencies().contains(path)) dependents.add(record.path());
        }
        return dependents;
    }

    /** Transitive dependents, breadth-first, excluding the starting path. */
    public synchronized List<ResourcePath> allDependentsOf(ResourcePath path) {
        Set<ResourcePath> seen = new LinkedHashSet<>();
        Deque<ResourcePath> queue = new ArrayDeque<>();
        queue.add(path);
        while (!queue.isEmpty()) {
            ResourcePath next = queue.removeFirst();
            for (ResourcePath dependent : dependentsOf(next)) {
                if (seen.add(dependent)) queue.addLast(dependent);
            }
        }
        seen.remove(path);
        return List.copyOf(seen);
    }

    /**
     * Dependency-first topological order for loading {@code root}. Throws when a dependency is
     * missing or a cycle exists.
     */
    public synchronized List<ResourcePath> resolutionOrder(ResourcePath root) {
        List<ResourcePath> order = new ArrayList<>();
        Set<ResourcePath> visiting = new LinkedHashSet<>();
        Set<ResourcePath> visited = new HashSet<>();
        resolve(root, visiting, visited, order);
        return List.copyOf(order);
    }

    private void resolve(ResourcePath path, Set<ResourcePath> visiting, Set<ResourcePath> visited, List<ResourcePath> order) {
        if (visited.contains(path)) return;
        if (!visiting.add(path)) throw new IllegalStateException("Dependency cycle detected at " + path);
        AssetRecord record = current.get(path);
        if (record == null) throw new IllegalStateException("Missing dependency: " + path);
        for (ResourcePath dependency : record.dependencies()) {
            resolve(dependency, visiting, visited, order);
        }
        visiting.remove(path);
        visited.add(path);
        order.add(path);
    }
}
