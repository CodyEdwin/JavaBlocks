package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.javablocks.core.math.AABB;
import com.javablocks.core.math.Quat;
import com.javablocks.core.math.Ray;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.signal.Connection;
import com.javablocks.core.signal.Signal;

class MathAndSignalTest {
    private static final float EPS = 1.0e-4f;

    @Test
    void vectorAndQuaternionMath() {
        Vec3 a = new Vec3(1, 0, 0);
        Vec3 b = new Vec3(0, 1, 0);
        Vec3 cross = Vec3.cross(a, b, new Vec3());
        assertEquals(new Vec3(0, 0, 1), cross);
        assertEquals(2f, new Vec3(1, 1, 0).lengthSquared(), EPS);

        Quat yaw90 = new Quat().setEulerAngles(0, 90, 0);
        Vec3 rotated = yaw90.rotate(new Vec3(1, 0, 0));
        assertEquals(0f, rotated.x, EPS);
        assertEquals(0f, rotated.y, EPS);
        assertEquals(-1f, rotated.z, EPS);

        Quat slerped = new Quat().slerp(yaw90, 0.5f);
        Vec3 halfway = slerped.rotate(new Vec3(1, 0, 0));
        assertEquals(0.7071f, halfway.x, EPS);
        assertEquals(-0.7071f, halfway.z, EPS);
    }

    @Test
    void transformCompositionSupportsAliasing() {
        Transform3D parent = new Transform3D()
                .setPosition(10, 0, 0)
                .setRotationEuler(0, 90, 0)
                .setUniformScale(2);
        Transform3D child = new Transform3D()
                .setPosition(1, 0, 0)
                .setRotationEuler(0, 0, 0)
                .setUniformScale(0.5f);
        Transform3D out = new Transform3D();
        child.combine(parent, out);
        // Parent scale 2 rotates local (1,0,0)*2 to (0,0,-2), then adds (10,0,0).
        assertEquals(10f, out.position.x, EPS);
        assertEquals(0f, out.position.y, EPS);
        assertEquals(-2f, out.position.z, EPS);
        assertEquals(1f, out.scale.x, EPS);
        assertEquals(1f, out.scale.z, EPS);

        // Combining into the same object used as parent must not corrupt scale/rotation.
        Transform3D aliased = parent.cpy();
        child.combine(aliased, aliased);
        assertEquals(10f, aliased.position.x, EPS);
        assertEquals(-2f, aliased.position.z, EPS);
        assertEquals(1f, aliased.scale.x, EPS);
    }

    @Test
    void rayAabbAndSphereIntersections() {
        AABB box = new AABB(-1, -1, -5, 1, 1, -3);
        Ray ray = new Ray(new Vec3(0, 0, 0), new Vec3(0, 0, -1));
        float[] t = new float[1];
        assertTrue(ray.intersectAABB(box, 10f, t));
        assertEquals(3f, t[0], EPS);
        assertFalse(new Ray(new Vec3(5, 0, 0), new Vec3(0, 0, -1)).intersectAABB(box, 10f, t));
        assertTrue(ray.intersectSphere(new Vec3(0, 0, -4), 1.5f, 10f, t));
        assertEquals(2.5f, t[0], EPS);
        assertTrue(box.intersects(new AABB(-0.5f, -0.5f, -4.5f, 2, 2, -2)));
    }

    @Test
    void signalHonoursDisconnectDuringEmissionAndLateConnect() {
        Signal<String> signal = new Signal<>();
        List<String> calls = new ArrayList<>();
        Connection<String>[] self = new Connection[1];
        self[0] = signal.connect(value -> {
            calls.add("first:" + value);
            self[0].disconnect();
        });
        signal.connect(value -> {
            calls.add("second:" + value);
            if ("a".equals(value)) signal.connect(v -> calls.add("late:" + v));
        });

        assertEquals(2, signal.emit("a"));
        assertEquals(2, signal.emit("b"));
        assertEquals(List.of("first:a", "second:a", "second:b", "late:b"), calls);
        assertEquals(2, signal.connectionCount());
        signal.clear();
        assertEquals(0, signal.emit("c"));
    }

    @Test
    void signalDisconnectByListener() {
        Signal<Integer> signal = new Signal<>();
        List<Integer> seen = new ArrayList<>();
        com.javablocks.core.signal.SignalListener<Integer> listener = seen::add;
        Connection<Integer> c = signal.connect(listener);
        assertNotNull(c);
        signal.emit(4);
        assertTrue(signal.disconnect(listener));
        assertFalse(signal.disconnect(listener));
        signal.emit(5);
        assertEquals(List.of(4), seen);
    }
}
