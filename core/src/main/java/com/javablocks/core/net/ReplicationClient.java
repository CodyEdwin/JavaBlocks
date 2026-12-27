package com.javablocks.core.net;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;
import com.javablocks.core.math.Vec3;

/**
 * Client-side replication model: applies server delta snapshots, reconciles the local player against
 * authoritative state and replays unacknowledged inputs to keep movement responsive on laggy links.
 */
public final class ReplicationClient {
    private final int localPlayerId;
    private final float moveSpeed;
    private final ObjectMap<Integer, NetworkEntity> entities = new ObjectMap<>();
    private final Array<PlayerInput> pending = new Array<>(true, 16);
    private final Vec3 authoritativePosition = new Vec3();
    private final Vec3 predictedPosition = new Vec3();
    private final Vec3 previousPrediction = new Vec3();
    private final Vec3 reconciled = new Vec3();

    private int nextSequence;
    private int lastAckedSequence;
    private int snapshotsApplied;
    private int hardCorrections;
    private float lastPredictionError;
    private float maxPredictionError;
    private boolean hasAuthoritative;

    public ReplicationClient(int localPlayerId, float moveSpeed, float spawnX, float spawnZ) {
        if (!(moveSpeed > 0f) || !Float.isFinite(moveSpeed)) throw new IllegalArgumentException("moveSpeed must be > 0");
        this.localPlayerId = localPlayerId;
        this.moveSpeed = moveSpeed;
        authoritativePosition.set(spawnX, 0f, spawnZ);
        predictedPosition.set(spawnX, 0f, spawnZ);
    }

    public int localPlayerId() {
        return localPlayerId;
    }

    /**
     * Assigns the next sequence number, advances the predicted local position and records the input
     * as pending until the server acknowledges it.
     */
    public synchronized PlayerInput predictInput(float moveX, float moveZ, float yaw, float dt) {
        int sequence = ++nextSequence;
        applyMove(predictedPosition, moveX, moveZ, dt);
        PlayerInput input = new PlayerInput(sequence, moveX, moveZ, yaw, dt,
                predictedPosition.x, predictedPosition.y, predictedPosition.z);
        pending.add(input);
        return input;
    }

    private void applyMove(Vec3 position, float moveX, float moveZ, float dt) {
        float mx = Float.isFinite(moveX) ? moveX : 0f;
        float mz = Float.isFinite(moveZ) ? moveZ : 0f;
        float step = Float.isFinite(dt) ? Math.max(0f, Math.min(0.1f, dt)) : 0f;
        float length = (float) Math.sqrt(mx * mx + mz * mz);
        if (length > 1.0001f) {
            mx /= length;
            mz /= length;
        }
        position.x += mx * moveSpeed * step;
        position.z += mz * moveSpeed * step;
    }

    /** Applies a server delta snapshot, discards acknowledged inputs and replays the rest. */
    public synchronized void applySnapshot(Snapshot snapshot) {
        snapshotsApplied++;
        for (int i = 0; i < snapshot.changed.size; i++) {
            EntityState state = snapshot.changed.get(i);
            entities.put(state.id(), new NetworkEntity(state.id(), state.ownerId(),
                    new Vec3(state.x(), state.y(), state.z()), new Vec3(state.vx(), state.vy(), state.vz()), state.yaw()));
        }
        for (int i = 0; i < snapshot.removed.size; i++) entities.remove(snapshot.removed.get(i));

        NetworkEntity own = null;
        for (NetworkEntity entity : entities.values()) {
            if (entity.ownerId() == localPlayerId) {
                own = entity;
                break;
            }
        }
        if (own == null) return;
        lastAckedSequence = Math.max(lastAckedSequence, snapshot.ackedInputSeq);
        for (int i = pending.size - 1; i >= 0; i--) {
            if (pending.get(i).sequence() <= lastAckedSequence) pending.removeIndex(i);
        }
        previousPrediction.set(predictedPosition);
        authoritativePosition.set(own.position());
        reconciled.set(authoritativePosition);
        for (int i = 0; i < pending.size; i++) {
            PlayerInput input = pending.get(i);
            applyMove(reconciled, input.moveX(), input.moveZ(), input.dt());
        }
        predictedPosition.set(reconciled);
        lastPredictionError = (float) Math.sqrt(
                (reconciled.x - previousPrediction.x) * (reconciled.x - previousPrediction.x)
                        + (reconciled.y - previousPrediction.y) * (reconciled.y - previousPrediction.y)
                        + (reconciled.z - previousPrediction.z) * (reconciled.z - previousPrediction.z));
        if (lastPredictionError > maxPredictionError) maxPredictionError = lastPredictionError;
        if (lastPredictionError > 1.0f) hardCorrections++;
        hasAuthoritative = true;
    }

    public synchronized int entityCount() {
        return entities.size;
    }

    public synchronized NetworkEntity entity(int id) {
        NetworkEntity entity = entities.get(id);
        return entity == null ? null : entity.copy();
    }

    public synchronized Array<NetworkEntity> entities() {
        Array<NetworkEntity> copies = new Array<>(false, entities.size);
        for (NetworkEntity entity : entities.values()) copies.add(entity.copy());
        return copies;
    }

    public synchronized Vec3 localPosition() {
        return predictedPosition.cpy();
    }

    public synchronized Vec3 authoritativePosition() {
        return authoritativePosition.cpy();
    }

    public synchronized int pendingInputCount() {
        return pending.size;
    }

    public synchronized int nextSequence() {
        return nextSequence;
    }

    public synchronized int lastAckedSequence() {
        return lastAckedSequence;
    }

    public synchronized int snapshotsApplied() {
        return snapshotsApplied;
    }

    public synchronized float lastPredictionError() {
        return lastPredictionError;
    }

    public synchronized float maxPredictionError() {
        return maxPredictionError;
    }

    public synchronized int hardCorrections() {
        return hardCorrections;
    }

    public synchronized boolean hasAuthoritativeState() {
        return hasAuthoritative;
    }
}
