package com.javablocks.core.net;

import java.util.ArrayDeque;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.ObjectMap;
import com.javablocks.core.math.Vec3;

/**
 * Authoritative server simulation state: owns entities, applies validated player inputs on ticks,
 * builds per-client delta snapshots, executes RPC handlers and tracks anti-cheat violations.
 * All public methods are synchronized so socket threads and the game tick can share one instance.
 */
public final class ReplicationServer {
    @FunctionalInterface
    public interface RpcHandler {
        String handle(int playerId, String args) throws Exception;
    }

    public static final int MAX_INPUTS_PER_TICK = 8;

    private static final class Session {
        final int playerId;
        final String name;
        final int entityId;
        final ArrayDeque<PlayerInput> inputs = new ArrayDeque<>();
        final ObjectMap<Integer, EntityState> baseline = new ObjectMap<>();
        int lastProcessedSeq;
        int violations;

        Session(int playerId, String name, int entityId) {
            this.playerId = playerId;
            this.name = name;
            this.entityId = entityId;
        }
    }

    private final ObjectMap<Integer, NetworkEntity> entities = new ObjectMap<>();
    private final ObjectMap<Integer, Session> sessions = new ObjectMap<>();
    private final ObjectMap<String, RpcHandler> rpcHandlers = new ObjectMap<>();
    private final int tickRate;
    private final float moveSpeed;
    private int tickNumber;
    private int nextEntityId = 1;
    private int nextPlayerId = 1;
    private int maxViolations = 3;
    private long processedInputs;

    public ReplicationServer(int tickRate, float moveSpeed) {
        if (tickRate < 1 || tickRate > 240) throw new IllegalArgumentException("tickRate must be in 1..240");
        if (!(moveSpeed > 0f) || !Float.isFinite(moveSpeed)) throw new IllegalArgumentException("moveSpeed must be > 0");
        this.tickRate = tickRate;
        this.moveSpeed = moveSpeed;
        registerRpc("ping", (playerId, args) -> "pong");
    }

    public int tickRate() {
        return tickRate;
    }

    public float moveSpeed() {
        return moveSpeed;
    }

    public synchronized int addPlayer(String name, float x, float z) {
        int playerId = nextPlayerId++;
        int entityId = nextEntityId++;
        NetworkEntity entity = new NetworkEntity(entityId, playerId, new Vec3(x, 0f, z), new Vec3(), 0f);
        entities.put(entityId, entity);
        Session session = new Session(playerId, name, entityId);
        sessions.put(playerId, session);
        return playerId;
    }

    public synchronized void removeClient(int playerId) {
        Session session = sessions.remove(playerId);
        if (session != null) entities.remove(session.entityId);
    }

    public synchronized int addEntity(int ownerId, float x, float y, float z) {
        int id = nextEntityId++;
        entities.put(id, new NetworkEntity(id, ownerId, new Vec3(x, y, z), new Vec3(), 0f));
        return id;
    }

    public synchronized boolean removeEntity(int entityId) {
        return entities.remove(entityId) != null;
    }

    public synchronized NetworkEntity entity(int entityId) {
        NetworkEntity entity = entities.get(entityId);
        return entity == null ? null : entity.copy();
    }

    public synchronized int entityCount() {
        return entities.size;
    }

    public synchronized int playerCount() {
        return sessions.size;
    }

    public synchronized int playerEntityId(int playerId) {
        Session session = sessions.get(playerId);
        return session == null ? -1 : session.entityId;
    }

    public synchronized String playerName(int playerId) {
        Session session = sessions.get(playerId);
        return session == null ? null : session.name;
    }

    public synchronized void enqueueInput(int playerId, PlayerInput input) {
        Session session = sessions.get(playerId);
        if (session == null || input == null) return;
        if (session.inputs.size() >= 64) session.inputs.removeFirst();
        session.inputs.addLast(input);
    }

    /** Advances one simulation tick, applying queued inputs (bounded to prevent backlog abuse). */
    public synchronized void tick() {
        tickNumber++;
        for (Session session : sessions.values()) {
            int processed = 0;
            while (!session.inputs.isEmpty() && processed < MAX_INPUTS_PER_TICK) {
                applyInput(session, session.inputs.removeFirst());
                processed++;
            }
        }
    }

    private void applyInput(Session session, PlayerInput input) {
        processedInputs++;
        NetworkEntity entity = entities.get(session.entityId);
        if (entity == null) return;
        float moveX = input.moveX();
        float moveZ = input.moveZ();
        float dt = input.dt();
        if (!Float.isFinite(moveX) || !Float.isFinite(moveZ)) {
            violation(session);
            moveX = 0f;
            moveZ = 0f;
        }
        if (!Float.isFinite(dt) || dt < 0f) {
            violation(session);
            dt = 0f;
        } else if (dt > 0.1f) {
            violation(session);
            dt = 0.1f;
        }
        float length = (float) Math.sqrt(moveX * moveX + moveZ * moveZ);
        if (length > 1.0001f) {
            violation(session);
            moveX /= length;
            moveZ /= length;
        }
        float claimedX = input.claimedX();
        float claimedZ = input.claimedZ();
        if (!Float.isFinite(claimedX) || !Float.isFinite(claimedZ)) {
            violation(session);
        } else {
            float dx = claimedX - entity.position().x;
            float dz = claimedZ - entity.position().z;
            float claimedDistance = (float) Math.sqrt(dx * dx + dz * dz);
            float allowedDistance = moveSpeed * dt * 1.15f + 0.35f;
            if (claimedDistance > allowedDistance + 1.0e-3f) violation(session);
        }
        float oldX = entity.position().x;
        float oldZ = entity.position().z;
        entity.position().x += moveX * moveSpeed * dt;
        entity.position().z += moveZ * moveSpeed * dt;
        if (dt > 0f) {
            entity.velocity().set((entity.position().x - oldX) / dt, 0f, (entity.position().z - oldZ) / dt);
        } else {
            entity.velocity().set(0f, 0f, 0f);
        }
        if (Float.isFinite(input.yaw())) entity.setYaw(input.yaw());
        session.lastProcessedSeq = Math.max(session.lastProcessedSeq, input.sequence());
    }

    private void violation(Session session) {
        session.violations++;
    }

    /**
     * Builds a delta snapshot for one client based on that client's previous acknowledged baseline.
     * The baseline is updated atomically with snapshot creation.
     */
    public synchronized Snapshot buildSnapshotFor(int playerId) {
        Session session = sessions.get(playerId);
        if (session == null) throw new IllegalArgumentException("unknown player: " + playerId);
        Array<EntityState> changed = new Array<>(false, 8);
        for (NetworkEntity entity : entities.values()) {
            EntityState state = entity.state();
            EntityState previous = session.baseline.get(state.id());
            if (previous == null || !previous.equals(state)) {
                changed.add(state);
                session.baseline.put(state.id(), state);
            }
        }
        IntArray removed = new IntArray(0);
        for (Integer id : session.baseline.keys().toArray()) {
            if (!entities.containsKey(id)) {
                removed.add(id);
                session.baseline.remove(id);
            }
        }
        return new Snapshot(tickNumber, session.lastProcessedSeq, changed, removed);
    }

    public synchronized void registerRpc(String method, RpcHandler handler) {
        if (method == null || method.isBlank() || handler == null) throw new IllegalArgumentException("method and handler required");
        rpcHandlers.put(method, handler);
    }

    /** Executes a registered RPC handler on behalf of a connected player. */
    public synchronized String invokeRpc(int playerId, String method, String args) {
        if (!sessions.containsKey(playerId)) return "error: unknown player";
        RpcHandler handler = rpcHandlers.get(method);
        if (handler == null) return "error: unknown rpc " + method;
        try {
            String result = handler.handle(playerId, args == null ? "" : args);
            return result == null ? "" : result;
        } catch (Exception e) {
            return "error: " + e.getMessage();
        }
    }

    public synchronized int violations(int playerId) {
        Session session = sessions.get(playerId);
        return session == null ? 0 : session.violations;
    }

    public synchronized boolean isFlagged(int playerId) {
        return violations(playerId) > maxViolations;
    }

    public synchronized void setMaxViolations(int maxViolations) {
        if (maxViolations < 0) throw new IllegalArgumentException("maxViolations must be >= 0");
        this.maxViolations = maxViolations;
    }

    public synchronized int tickCount() {
        return tickNumber;
    }

    public synchronized long processedInputs() {
        return processedInputs;
    }
}
