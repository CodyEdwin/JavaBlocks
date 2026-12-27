package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef.BodyType;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.physics.BodyType3D;
import com.javablocks.core.physics.FluidVolume;
import com.javablocks.core.physics.PhysicsBody3D;
import com.javablocks.core.physics.PhysicsWorld2D;
import com.javablocks.core.physics.PhysicsWorld3D;
import com.javablocks.core.physics.RaycastHit3D;

class PhysicsTest {
    @BeforeAll
    static void loadNatives() {
        com.badlogic.gdx.utils.GdxNativesLoader.load();
    }

    @Test
    void box2dGravityCollisionRaycastAndJoints() {
        try (PhysicsWorld2D world = new PhysicsWorld2D(0f, -9.81f)) {
            Body ground = world.addBox(BodyType.StaticBody, 0f, 0f, 20f, 1f, 0f, 0.8f, 0f);
            Body box = world.addBox(BodyType.DynamicBody, 0f, 5f, 1f, 1f, 1f, 0.5f, 0.05f);
            Body circle = world.addCircle(BodyType.DynamicBody, 3f, 5f, 0.5f, 1f, 0.6f, 0.1f);
            assertEquals(3, world.bodyCount());
            for (int i = 0; i < 180; i++) world.step(1f / 60f);
            float boxY = box.getPosition().y;
            assertTrue(boxY > 0.85f && boxY < 1.3f, "box should settle on ground, y=" + boxY);
            assertTrue(Math.abs(box.getLinearVelocity().y) < 0.25f, "box should be at rest");
            float circleY = circle.getPosition().y;
            assertTrue(circleY > 0.85f && circleY < 1.3f, "circle should settle on ground, y=" + circleY);

            PhysicsWorld2D.RaycastResult hit = world.raycast(-20f, 0.3f, 20f, 0.3f);
            assertTrue(hit.hit());
            assertSame(ground, hit.body());
            assertEquals(0.25f, hit.fraction(), 1.0e-4f);
            assertEquals(-10f, hit.x(), 1.0e-3f);
            assertFalse(world.raycast(-20f, 10f, 20f, 10f).hit());

            world.setGravity(0f, -3f);
            assertEquals(-3f, world.gravity().y, 1.0e-5f);
            world.destroyBody(circle);
            assertEquals(2, world.bodyCount());
        }

        try (PhysicsWorld2D world = new PhysicsWorld2D(0f, -9.81f)) {
            Body a = world.addCircle(BodyType.DynamicBody, -2f, 5f, 0.3f, 1f, 0.2f, 0f);
            Body b = world.addCircle(BodyType.DynamicBody, 2f, 5f, 0.3f, 1f, 0.2f, 0f);
            world.addDistanceJoint(a, b, -2f, 5f, 2f, 5f, 0f, 0f);
            assertEquals(1, world.jointCount());
            for (int i = 0; i < 60; i++) world.step(1f / 60f);
            assertEquals(4f, a.getPosition().dst(b.getPosition()), 0.05f);
            assertTrue(a.getPosition().y < 5f);
            Body pivot = world.addBox(BodyType.StaticBody, 0f, 10f, 0.5f, 0.5f, 0f, 0.5f, 0f);
            world.addRevoluteJoint(pivot, a, 0f, 9f, true, 1f, 10f);
            assertEquals(2, world.jointCount());
        }
        assertThrows(IllegalArgumentException.class, () -> new PhysicsWorld2D(0, -1).step(-1f));
    }

    @Test
    void rigidBodiesFallLandAndRestOnGround() {
        PhysicsWorld3D world = new PhysicsWorld3D();
        PhysicsBody3D box = world.addBox(BodyType3D.DYNAMIC, 0, 10, 0, 0.5f, 0.5f, 0.5f, 1f, 0f, 0.6f);
        for (int i = 0; i < 60; i++) world.step(1f / 60f);
        assertTrue(box.position.y < 5.15f && box.position.y > 4.9f, "y=" + box.position.y);
        assertTrue(box.velocity.y < -9.5f);
        assertEquals(0, world.lastCandidatePairs());

        world.bodies().clear();
        PhysicsBody3D ground = world.addBox(BodyType3D.STATIC, 0, -0.5f, 0, 12f, 0.5f, 12f, 0f, 0f, 0.8f);
        PhysicsBody3D boxOnGround = world.addBox(BodyType3D.DYNAMIC, 0, 3, 0, 0.5f, 0.5f, 0.5f, 1f, 0f, 0.6f);
        PhysicsBody3D sphereOnGround = world.addSphere(BodyType3D.DYNAMIC, 3, 3, 0, 0.5f, 1f, 0f, 0.6f);
        for (int i = 0; i < 180; i++) world.step(1f / 60f);
        assertTrue(boxOnGround.position.y > 0.42f && boxOnGround.position.y < 0.75f, "box y=" + boxOnGround.position.y);
        assertTrue(sphereOnGround.position.y > 0.42f && sphereOnGround.position.y < 0.75f, "sphere y=" + sphereOnGround.position.y);
        assertTrue(boxOnGround.onGround);
        assertTrue(sphereOnGround.onGround);
        assertTrue(Math.abs(sphereOnGround.velocity.y) < 0.2f, "sphere should rest, vy=" + sphereOnGround.velocity.y);
        assertTrue(ground.getBounds().contains(new Vec3(0, 0, 0)) || ground.getBounds().intersects(boxOnGround.getBounds()));
        assertTrue(world.lastCandidatePairs() >= 2);
    }

    @Test
    void sphereSphereAndImpulseWakeBodies() {
        PhysicsWorld3D world = new PhysicsWorld3D();
        world.setGravity(0f, 0f, 0f);
        PhysicsBody3D a = world.addSphere(BodyType3D.DYNAMIC, -0.4f, 0, 0, 0.5f, 1f, 0.2f, 0f);
        PhysicsBody3D b = world.addSphere(BodyType3D.DYNAMIC, 0.4f, 0, 0, 0.5f, 1f, 0.2f, 0f);
        a.velocity.set(2f, 0f, 0f);
        boolean sawContact = false;
        for (int i = 0; i < 20; i++) {
            world.step(1f / 120f);
            if (world.lastContacts() > 0) sawContact = true;
        }
        assertTrue(sawContact);
        assertTrue(a.position.x < b.position.x);
        assertTrue(a.velocity.x < b.velocity.x);
        float before = b.position.x;
        b.applyImpulse(3f, 0f, 0f);
        assertTrue(b.velocity.x > 0f);
        world.step(1f / 60f);
        assertTrue(b.position.x > before);

        PhysicsBody3D far = world.addBox(BodyType3D.DYNAMIC, 100, 0, 0, 0.5f, 0.5f, 0.5f, 1f, 0f, 0.5f);
        far.applyForce(-10f, 0f, 0f);
        world.step(1f / 60f);
        assertTrue(far.position.x < 100f);
        assertTrue(far.getBounds().contains(new Vec3(100, 0, 0)) || far.getBounds().max.x >= 100f);
    }

    @Test
    void buoyancyDragAndWaveSurface() {
        PhysicsWorld3D world = new PhysicsWorld3D();
        world.setGravity(0f, -10f, 0f);
        FluidVolume water = world.addFluid(-10, 0, -10, 10, 4, 10);
        water.linearDrag = 0f;
        PhysicsBody3D floater = world.addBox(BodyType3D.DYNAMIC, 0, 1, 0, 0.5f, 0.5f, 0.5f, 1f, 0f, 0.5f);
        for (int i = 0; i < 60; i++) world.step(1f / 60f);
        assertEquals(0f, floater.velocity.y, 0.15f, "neutral buoyancy cancels gravity");
        assertEquals(1f, floater.position.y, 0.2f);

        PhysicsBody3D dense = world.addBox(BodyType3D.DYNAMIC, 4, 1, 0, 0.5f, 0.5f, 0.5f, 2f, 0f, 0.5f);
        PhysicsBody3D light = world.addBox(BodyType3D.DYNAMIC, -4, 1, 0, 0.5f, 0.5f, 0.5f, 0.5f, 0f, 0.5f);
        float lightStartY = light.position.y;
        world.step(0.25f);
        assertTrue(dense.position.y < 1f, "dense body sinks");
        assertTrue(light.position.y > lightStartY, "light body floats upward");
        assertTrue(light.velocity.y > 0f);

        water.waveHeight = 0.3f;
        water.waveSpeed = 2f;
        assertTrue(Math.abs(water.surfaceHeight(2f, 3f, 0f) - 4f) <= 0.45f + 1.0e-5f);
        assertThrows(IllegalArgumentException.class, () -> world.addBox(BodyType3D.DYNAMIC, 0, 0, 0, 0, 1, 1, 1, 0, 0.5f));
        assertThrows(IllegalArgumentException.class, () -> world.addSphere(BodyType3D.DYNAMIC, 0, 0, 0, 1, 0, 0, 0.5f));
    }

    @Test
    void raycastsHitSpheresAndBoxes() {
        PhysicsWorld3D world = new PhysicsWorld3D();
        PhysicsBody3D sphere = world.addSphere(BodyType3D.STATIC, 0, 0, -6, 1f, 0f, 0.2f, 0.5f);
        RaycastHit3D hit = world.raycast(new Vec3(0, 0, 0), new Vec3(0, 0, -1), 20f);
        assertTrue(hit.hit());
        assertSame(sphere, hit.body());
        assertEquals(5f, hit.distance(), 1.0e-4f);
        assertEquals(0f, hit.x(), 1.0e-4f);
        assertEquals(-5f, hit.z(), 1.0e-4f);
        assertEquals(1f, hit.normalZ(), 1.0e-4f);

        PhysicsBody3D box = world.addBox(BodyType3D.STATIC, 4, 0, 0, 1f, 1f, 1f, 0f, 0.2f, 0.5f);
        RaycastHit3D boxHit = world.raycast(new Vec3(0, 0, 0), new Vec3(1, 0, 0), 20f);
        assertTrue(boxHit.hit());
        assertSame(box, boxHit.body());
        assertEquals(3f, boxHit.distance(), 1.0e-4f);
        assertEquals(-1f, boxHit.normalX(), 1.0e-4f);
        assertFalse(world.raycast(new Vec3(0, 10, 0), new Vec3(0, 1, 0), 20f).hit());
        assertFalse(world.raycast(new Vec3(0, 0, 0), new Vec3(0, 0, -1), 3f).hit());
        assertNotNull(hit.toString());
    }
}
