package com.javablocks.core.physics;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.BodyDef.BodyType;
import com.badlogic.gdx.physics.box2d.CircleShape;
import com.badlogic.gdx.physics.box2d.FixtureDef;
import com.badlogic.gdx.physics.box2d.Joint;
import com.badlogic.gdx.physics.box2d.PolygonShape;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.physics.box2d.joints.DistanceJointDef;
import com.badlogic.gdx.physics.box2d.joints.RevoluteJointDef;

/**
 * Godot PhysicsBody2D-inspired facade over Box2D. Units are meters and radians; y-up.
 * All world mutation happens on the game thread.
 */
public final class PhysicsWorld2D implements AutoCloseable {
    public record RaycastResult(boolean hit, Body body, float fraction, float x, float y, float normalX, float normalY) {
        public static RaycastResult miss() {
            return new RaycastResult(false, null, 1f, 0f, 0f, 0f, 0f);
        }
    }

    private final World world;
    private final Vector2 tmpFrom = new Vector2();
    private final Vector2 tmpTo = new Vector2();

    public PhysicsWorld2D() {
        this(0f, -9.81f);
    }

    public PhysicsWorld2D(float gravityX, float gravityY) {
        world = new World(new Vector2(gravityX, gravityY), true);
    }

    public World rawWorld() {
        return world;
    }

    public Vector2 gravity() {
        return world.getGravity();
    }

    public void setGravity(float x, float y) {
        world.setGravity(new Vector2(x, y));
        com.badlogic.gdx.utils.Array<Body> bodies = new com.badlogic.gdx.utils.Array<>();
        world.getBodies(bodies);
        for (Body body : bodies) body.setAwake(true);
    }

    public Body createBody(BodyType type, float x, float y, float angleRadians) {
        BodyDef def = new BodyDef();
        def.type = type;
        def.position.set(x, y);
        def.angle = angleRadians;
        return world.createBody(def);
    }

    public Body addBox(BodyType type, float x, float y, float width, float height,
                       float density, float friction, float restitution) {
        Body body = createBody(type, x, y, 0f);
        PolygonShape shape = new PolygonShape();
        shape.setAsBox(width * 0.5f, height * 0.5f);
        attach(body, shape, density, friction, restitution, false);
        shape.dispose();
        return body;
    }

    public Body addCircle(BodyType type, float x, float y, float radius,
                          float density, float friction, float restitution) {
        Body body = createBody(type, x, y, 0f);
        CircleShape shape = new CircleShape();
        shape.setRadius(radius);
        attach(body, shape, density, friction, restitution, false);
        shape.dispose();
        return body;
    }

    /** Adds a Box2D fixture without creating a new body (useful for compound colliders and triggers). */
    public void addBoxFixture(Body body, float offsetX, float offsetY, float width, float height,
                              float density, float friction, float restitution, boolean sensor) {
        PolygonShape shape = new PolygonShape();
        shape.setAsBox(width * 0.5f, height * 0.5f, new Vector2(offsetX, offsetY), 0f);
        attach(body, shape, density, friction, restitution, sensor);
        shape.dispose();
    }

    public void addCircleFixture(Body body, float offsetX, float offsetY, float radius,
                                 float density, float friction, float restitution, boolean sensor) {
        CircleShape shape = new CircleShape();
        shape.setRadius(radius);
        shape.setPosition(new Vector2(offsetX, offsetY));
        attach(body, shape, density, friction, restitution, sensor);
        shape.dispose();
    }

    private static void attach(Body body, com.badlogic.gdx.physics.box2d.Shape shape, float density,
                               float friction, float restitution, boolean sensor) {
        FixtureDef fixture = new FixtureDef();
        fixture.shape = shape;
        fixture.density = Math.max(0f, density);
        fixture.friction = Math.max(0f, friction);
        fixture.restitution = Math.max(0f, restitution);
        fixture.isSensor = sensor;
        body.createFixture(fixture);
    }

    /** Fixed-step friendly helper. Caller controls the time step. */
    public void step(float deltaSeconds) {
        if (!Float.isFinite(deltaSeconds) || deltaSeconds < 0f) {
            throw new IllegalArgumentException("deltaSeconds must be finite and >= 0");
        }
        if (deltaSeconds == 0f) return;
        world.step(deltaSeconds, 8, 3);
    }

    public void step(float deltaSeconds, int velocityIterations, int positionIterations) {
        if (!Float.isFinite(deltaSeconds) || deltaSeconds < 0f) {
            throw new IllegalArgumentException("deltaSeconds must be finite and >= 0");
        }
        if (velocityIterations < 1 || positionIterations < 1) {
            throw new IllegalArgumentException("solver iterations must be >= 1");
        }
        if (deltaSeconds == 0f) return;
        world.step(deltaSeconds, velocityIterations, positionIterations);
    }

    /** Closest hit along a segment. Returns a miss result when nothing intersects. */
    public RaycastResult raycast(float fromX, float fromY, float toX, float toY) {
        tmpFrom.set(fromX, fromY);
        tmpTo.set(toX, toY);
        final RaycastResult[] closest = {RaycastResult.miss()};
        world.rayCast((fixture, point, normal, fraction) -> {
            if (fraction < closest[0].fraction()) {
                closest[0] = new RaycastResult(true, fixture.getBody(), fraction, point.x, point.y, normal.x, normal.y);
            }
            return fraction;
        }, tmpFrom, tmpTo);
        return closest[0];
    }

    public Joint addDistanceJoint(Body a, Body b, float anchorAx, float anchorAy, float anchorBx, float anchorBy,
                                  float frequencyHz, float dampingRatio) {
        DistanceJointDef def = new DistanceJointDef();
        def.initialize(a, b, new Vector2(anchorAx, anchorAy), new Vector2(anchorBx, anchorBy));
        def.frequencyHz = frequencyHz;
        def.dampingRatio = dampingRatio;
        return world.createJoint(def);
    }

    public Joint addRevoluteJoint(Body a, Body b, float anchorX, float anchorY,
                                  boolean enableMotor, float motorSpeed, float maxMotorTorque) {
        RevoluteJointDef def = new RevoluteJointDef();
        def.initialize(a, b, new Vector2(anchorX, anchorY));
        def.enableMotor = enableMotor;
        def.motorSpeed = motorSpeed;
        def.maxMotorTorque = maxMotorTorque;
        return world.createJoint(def);
    }

    public void destroyBody(Body body) {
        if (body != null) world.destroyBody(body);
    }

    public int bodyCount() {
        return world.getBodyCount();
    }

    public int jointCount() {
        return world.getJointCount();
    }

    @Override
    public void close() {
        world.dispose();
    }
}
