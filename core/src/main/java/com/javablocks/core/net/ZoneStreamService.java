package com.javablocks.core.net;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.utils.ObjectMap;

/**
 * Seamless zone/region streaming for open worlds: as a player crosses into a new zone, shared assets
 * stay loaded while only the symmetric difference is streamed in or out.
 */
public final class ZoneStreamService {
    public record Zone(String id, float centerX, float centerZ, float radius, List<String> assets) {
        public Zone {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("zone id required");
            if (!(radius > 0f) || !Float.isFinite(radius)) throw new IllegalArgumentException("radius must be > 0");
            assets = assets == null ? List.of() : List.copyOf(assets);
        }
    }

    public record Transition(boolean changed, String fromZoneId, String toZoneId,
                             List<String> assetsToLoad, List<String> assetsToUnload) {
    }

    private static final class PlayerState {
        String zoneId;
        final Set<String> loaded = new LinkedHashSet<>();
    }

    private final ObjectMap<String, Zone> zones = new ObjectMap<>();
    private final ObjectMap<Integer, PlayerState> players = new ObjectMap<>();
    private float hysteresis = 1.15f;

    public ZoneStreamService register(Zone zone) {
        if (zone == null) throw new IllegalArgumentException("zone required");
        zones.put(zone.id(), zone);
        return this;
    }

    public float hysteresis() {
        return hysteresis;
    }

    public void setHysteresis(float hysteresis) {
        if (!(hysteresis >= 1f)) throw new IllegalArgumentException("hysteresis must be >= 1");
        this.hysteresis = hysteresis;
    }

    public Zone zone(String id) {
        return zones.get(id);
    }

    public int zoneCount() {
        return zones.size;
    }

    public Transition update(int playerId, float x, float z) {
        if (!Float.isFinite(x) || !Float.isFinite(z)) throw new IllegalArgumentException("position must be finite");
        PlayerState state = players.get(playerId);
        if (state == null) {
            state = new PlayerState();
            players.put(playerId, state);
        }
        Zone current = state.zoneId == null ? null : zones.get(state.zoneId);
        Zone next = chooseZone(current, x, z);
        String nextId = next == null ? null : next.id();
        if (nextId == null ? state.zoneId == null : nextId.equals(state.zoneId)) {
            return new Transition(false, state.zoneId, state.zoneId, List.of(), List.of());
        }
        Set<String> nextAssets = next == null ? Set.of() : new LinkedHashSet<>(next.assets());
        List<String> toLoad = new ArrayList<>();
        for (String asset : nextAssets) if (!state.loaded.contains(asset)) toLoad.add(asset);
        List<String> toUnload = new ArrayList<>();
        for (String asset : state.loaded) if (!nextAssets.contains(asset)) toUnload.add(asset);
        String fromId = state.zoneId;
        state.loaded.clear();
        state.loaded.addAll(nextAssets);
        state.zoneId = nextId;
        return new Transition(true, fromId, nextId, List.copyOf(toLoad), List.copyOf(toUnload));
    }

    private Zone chooseZone(Zone current, float x, float z) {
        if (current != null) {
            float dx = x - current.centerX();
            float dz = z - current.centerZ();
            float distance = (float) Math.sqrt(dx * dx + dz * dz);
            if (distance <= current.radius() * hysteresis) return current;
        }
        Zone best = null;
        float bestNormalized = Float.POSITIVE_INFINITY;
        for (Zone zone : zones.values()) {
            float dx = x - zone.centerX();
            float dz = z - zone.centerZ();
            float distance = (float) Math.sqrt(dx * dx + dz * dz);
            if (distance > zone.radius()) continue;
            float normalized = distance / zone.radius();
            if (normalized < bestNormalized) {
                bestNormalized = normalized;
                best = zone;
            }
        }
        return best;
    }

    public String currentZone(int playerId) {
        PlayerState state = players.get(playerId);
        return state == null ? null : state.zoneId;
    }

    public List<String> loadedAssets(int playerId) {
        PlayerState state = players.get(playerId);
        return state == null ? List.of() : List.copyOf(state.loaded);
    }

    public void removePlayer(int playerId) {
        players.remove(playerId);
    }
}
