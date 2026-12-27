package com.javablocks.core.audio;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;

/** Named audio buses with gain multiplication along parent chains (Master -> Music/SFX/Voice/UI). */
public final class AudioMixer {
    public static final String MASTER = "Master";
    public static final String MUSIC = "Music";
    public static final String SFX = "SFX";
    public static final String VOICE = "Voice";
    public static final String UI = "UI";

    private static final class Bus {
        final String name;
        final String parent;
        float gain;
        boolean muted;
        boolean builtIn;

        Bus(String name, String parent, float gain, boolean muted, boolean builtIn) {
            this.name = name;
            this.parent = parent;
            this.gain = gain;
            this.muted = muted;
            this.builtIn = builtIn;
        }
    }

    private final ObjectMap<String, Bus> buses = new ObjectMap<>();
    private final Array<String> order = new Array<>(true, 8);

    public AudioMixer() {
        add(new Bus(MASTER, null, 1f, false, true));
        add(new Bus(MUSIC, MASTER, 0.8f, false, true));
        add(new Bus(SFX, MASTER, 0.9f, false, true));
        add(new Bus(VOICE, MASTER, 1f, false, true));
        add(new Bus(UI, MASTER, 0.75f, false, true));
    }

    private void add(Bus bus) {
        buses.put(bus.name, bus);
        order.add(bus.name);
    }

    public AudioMixer createBus(String name, String parent, float gain) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("bus name required");
        if (buses.containsKey(name)) throw new IllegalArgumentException("bus already exists: " + name);
        if (parent == null || !buses.containsKey(parent)) throw new IllegalArgumentException("unknown parent bus: " + parent);
        validateGain(gain);
        add(new Bus(name, parent, gain, false, false));
        return this;
    }

    public boolean removeBus(String name) {
        Bus bus = buses.get(name);
        if (bus == null) return false;
        if (bus.builtIn) throw new IllegalArgumentException("built-in bus cannot be removed: " + name);
        for (String other : order) {
            Bus candidate = buses.get(other);
            if (!other.equals(name) && name.equals(candidate.parent)) {
                throw new IllegalStateException("bus has children: " + other);
            }
        }
        buses.remove(name);
        order.removeValue(name, false);
        return true;
    }

    public void setGain(String name, float gain) {
        validateGain(gain);
        require(name).gain = gain;
    }

    public float getGain(String name) {
        return require(name).gain;
    }

    public void setMuted(String name, boolean muted) {
        require(name).muted = muted;
    }

    public boolean isMuted(String name) {
        return require(name).muted;
    }

    /** Effective gain after multiplying ancestor gains; a muted bus anywhere in the chain silences it. */
    public float effectiveGain(String name) {
        float gain = 1f;
        String current = name;
        int guard = 0;
        while (current != null) {
            Bus bus = require(current);
            if (bus.muted) return 0f;
            gain *= bus.gain;
            current = bus.parent;
            if (++guard > 64) throw new IllegalStateException("audio bus cycle detected");
        }
        return gain;
    }

    public Array<String> busNames() {
        return new Array<>(order);
    }

    private Bus require(String name) {
        Bus bus = buses.get(name);
        if (bus == null) throw new IllegalArgumentException("unknown audio bus: " + name);
        return bus;
    }

    private static void validateGain(float gain) {
        if (!Float.isFinite(gain) || gain < 0f) throw new IllegalArgumentException("gain must be finite and >= 0");
    }
}
