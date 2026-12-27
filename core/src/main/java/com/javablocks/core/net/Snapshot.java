package com.javablocks.core.net;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;

/**
 * Delta-compressed world snapshot. {@code changed} contains entities created or modified since the
 * client's previous baseline; {@code removed} lists destroyed entity ids; {@code ackedInputSeq} is
 * the last input processed for the receiving player.
 */
public final class Snapshot {
    public final int tick;
    public final int ackedInputSeq;
    public final Array<EntityState> changed;
    public final IntArray removed;

    public Snapshot(int tick, int ackedInputSeq, Array<EntityState> changed, IntArray removed) {
        this.tick = tick;
        this.ackedInputSeq = ackedInputSeq;
        this.changed = changed;
        this.removed = removed;
    }

    public boolean containsEntity(int id) {
        for (int i = 0; i < changed.size; i++) if (changed.get(i).id() == id) return true;
        return false;
    }

    @Override
    public String toString() {
        return "Snapshot{tick=" + tick + ", ack=" + ackedInputSeq + ", changed=" + changed.size
                + ", removed=" + removed.size + "}";
    }
}
