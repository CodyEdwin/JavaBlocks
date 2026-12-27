package com.javablocks.core.physics;

import com.badlogic.gdx.utils.Array;
import com.javablocks.core.math.AABB;
import com.javablocks.core.math.Ray;
import com.javablocks.core.math.Vec3;

/**
 * Pure-Java 3D rigid body solver for characters, props and buoyancy. Broadphase uses sweep-and-prune
 * along X; narrowphase covers AABB boxes and spheres; impulses resolve restitution and Coulomb
 * friction. It intentionally favours predictable, low-allocation behaviour over full convex hull or
 * rotational rigid body dynamics (documented extension point for JBullet).
 */
public final class PhysicsWorld3D {
    private static final float SLEEP_LINEAR_SQ = 0.0009f;
    private static final int SLEEP_FRAMES = 90;

    private final Vec3 gravity = new Vec3(0f, -9.81f, 0f);
    private final Array<PhysicsBody3D> bodies = new Array<>(false, 32);
    private final Array<PhysicsBody3D> sweep = new Array<>(false, 32);
    private final Array<FluidVolume> fluids = new Array<>(false, 4);
    private final Vec3 normal = new Vec3();
    private final Vec3 relativeVelocity = new Vec3();
    private final Vec3 tangent = new Vec3();
    private final Vec3 tmpDelta = new Vec3();
    private final Vec3 closest = new Vec3();
    private final float[] penetration = new float[1];
    private int nextId = 1;
    private int maxSubSteps = 8;
    private float fixedSubStep = 1f / 120f;
    private int candidatePairs;
    private int contacts;
    private float simulationTime;

    public Vec3 gravity() {
        return gravity;
    }

    public void setGravity(float x, float y, float z) {
        gravity.set(x, y, z);
        for (int i = 0; i < bodies.size; i++) bodies.get(i).wake();
    }

    public Array<PhysicsBody3D> bodies() {
        return bodies;
    }

    public Array<FluidVolume> fluids() {
        return fluids;
    }

    public FluidVolume addFluid(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        FluidVolume fluid = new FluidVolume(minX, minY, minZ, maxX, maxY, maxZ);
        fluids.add(fluid);
        return fluid;
    }

    public PhysicsBody3D addBox(BodyType3D type, float x, float y, float z,
                                float halfX, float halfY, float halfZ,
                                float mass, float restitution, float friction) {
        if (!(halfX > 0f) || !(halfY > 0f) || !(halfZ > 0f)) throw new IllegalArgumentException("box half extents must be > 0");
        PhysicsBody3D body = new PhysicsBody3D(this, nextId++, type, Shape3D.BOX);
        body.position.set(x, y, z);
        body.halfExtents.set(halfX, halfY, halfZ);
        configureMass(body, type, mass, restitution, friction);
        bodies.add(body);
        updateBounds(body);
        return body;
    }

    public PhysicsBody3D addSphere(BodyType3D type, float x, float y, float z, float radius,
                                   float mass, float restitution, float friction) {
        if (!(radius > 0f)) throw new IllegalArgumentException("radius must be > 0");
        PhysicsBody3D body = new PhysicsBody3D(this, nextId++, type, Shape3D.SPHERE);
        body.position.set(x, y, z);
        body.radius = radius;
        body.halfExtents.set(radius, radius, radius);
        configureMass(body, type, mass, restitution, friction);
        bodies.add(body);
        updateBounds(body);
        return body;
    }

    private static void configureMass(PhysicsBody3D body, BodyType3D type, float mass, float restitution, float friction) {
        if (!Float.isFinite(restitution) || restitution < 0f) throw new IllegalArgumentException("restitution must be >= 0");
        if (!Float.isFinite(friction) || friction < 0f || friction > 1f) throw new IllegalArgumentException("friction must be in [0,1]");
        body.restitution = Math.min(1f, restitution);
        body.friction = friction;
        if (type == BodyType3D.DYNAMIC) {
            if (!(mass > 0f) || !Float.isFinite(mass)) throw new IllegalArgumentException("dynamic mass must be > 0");
            body.mass = mass;
            body.inverseMass = 1f / mass;
        } else {
            body.mass = 0f;
            body.inverseMass = 0f;
        }
    }

    public boolean remove(PhysicsBody3D body) {
        boolean removed = bodies.removeValue(body, true);
        if (removed) sweep.removeValue(body, true);
        return removed;
    }

    public int bodyCount() {
        return bodies.size;
    }

    public int fluidCount() {
        return fluids.size;
    }

    public int lastCandidatePairs() {
        return candidatePairs;
    }

    public int lastContacts() {
        return contacts;
    }

    public float simulationTime() {
        return simulationTime;
    }

    public int maxSubSteps() {
        return maxSubSteps;
    }

    public void setMaxSubSteps(int maxSubSteps) {
        if (maxSubSteps < 1 || maxSubSteps > 32) throw new IllegalArgumentException("maxSubSteps must be in 1..32");
        this.maxSubSteps = maxSubSteps;
    }

    public float fixedSubStep() {
        return fixedSubStep;
    }

    public void setFixedSubStep(float fixedSubStep) {
        if (!(fixedSubStep > 0f) || fixedSubStep > 0.1f) throw new IllegalArgumentException("fixedSubStep must be in (0, 0.1]");
        this.fixedSubStep = fixedSubStep;
    }

    /** Advances the simulation with one to {@code maxSubSteps} deterministic sub-steps. */
    public void step(float deltaSeconds) {
        if (deltaSeconds < 0f || !Float.isFinite(deltaSeconds)) throw new IllegalArgumentException("delta must be finite and >= 0");
        if (deltaSeconds == 0f) return;
        int steps = Math.max(1, Math.min(maxSubSteps, (int) Math.ceil(deltaSeconds / fixedSubStep)));
        float sub = deltaSeconds / steps;
        for (int i = 0; i < steps; i++) stepFixed(sub);
        simulationTime += deltaSeconds;
    }

    private void stepFixed(float dt) {
        candidatePairs = 0;
        contacts = 0;

        // 1. Integrate velocities and positions.
        for (int i = 0; i < bodies.size; i++) {
            PhysicsBody3D body = bodies.get(i);
            if (body.type == BodyType3D.STATIC) continue;
            if (body.type == BodyType3D.DYNAMIC) {
                if (body.sleeping) continue;
                body.onGround = false;
                if (body.useGravity) {
                    body.velocity.x += gravity.x * body.gravityScale * dt;
                    body.velocity.y += gravity.y * body.gravityScale * dt;
                    body.velocity.z += gravity.z * body.gravityScale * dt;
                }
                if (body.pendingForce.lengthSquared() > 0f) {
                    body.velocity.x += body.pendingForce.x * body.inverseMass * dt;
                    body.velocity.y += body.pendingForce.y * body.inverseMass * dt;
                    body.velocity.z += body.pendingForce.z * body.inverseMass * dt;
                    body.pendingForce.set(0f, 0f, 0f);
                }
                float damping = 1f / (1f + Math.max(0f, body.linearDamping) * dt);
                body.velocity.mul(damping);
                body.angularVelocity.mul(1f / (1f + Math.max(0f, body.linearDamping) * 1.5f * dt));
            }
            body.position.addScaled(body.velocity, dt);
            updateBounds(body);
        }

        // 2. Fluid buoyancy and drag.
        if (fluids.size > 0) {
            for (int i = 0; i < bodies.size; i++) {
                PhysicsBody3D body = bodies.get(i);
                if (body.type != BodyType3D.DYNAMIC || body.sleeping) continue;
                applyFluidForces(body, dt);
            }
        }

        // 3. Broadphase: sweep-and-prune on X.
        sweep.clear();
        for (int i = 0; i < bodies.size; i++) {
            PhysicsBody3D body = bodies.get(i);
            updateBounds(body);
            sweep.add(body);
        }
        for (int i = 1; i < sweep.size; i++) {
            PhysicsBody3D key = sweep.get(i);
            int j = i - 1;
            while (j >= 0 && sweep.get(j).bounds.min.x > key.bounds.min.x) {
                sweep.set(j + 1, sweep.get(j));
                j--;
            }
            sweep.set(j + 1, key);
        }

        // 4. Narrowphase and impulse resolution.
        for (int i = 0; i < sweep.size; i++) {
            PhysicsBody3D a = sweep.get(i);
            for (int j = i + 1; j < sweep.size; j++) {
                PhysicsBody3D b = sweep.get(j);
                if (b.bounds.min.x > a.bounds.max.x) break;
                if (!a.bounds.intersects(b.bounds)) continue;
                candidatePairs++;
                if (resolveContact(a, b, dt)) contacts++;
            }
        }

        // 5. Sleep bodies that have come to rest.
        for (int i = 0; i < bodies.size; i++) {
            PhysicsBody3D body = bodies.get(i);
            if (body.type != BodyType3D.DYNAMIC || body.sleeping) continue;
            if (body.onGround && body.velocity.lengthSquared() < SLEEP_LINEAR_SQ
                    && body.angularVelocity.lengthSquared() < 0.0025f) {
                body.sleepFrames++;
                if (body.sleepFrames >= SLEEP_FRAMES) {
                    body.sleeping = true;
                    body.velocity.set(0f, 0f, 0f);
                    body.angularVelocity.set(0f, 0f, 0f);
                }
            } else {
                body.sleepFrames = 0;
            }
        }
    }

    private void applyFluidForces(PhysicsBody3D body, float dt) {
        updateBounds(body);
        float bodyVolume = shapeVolume(body);
        for (int f = 0; f < fluids.size; f++) {
            FluidVolume fluid = fluids.get(f);
            if (body.bounds.max.x <= fluid.bounds.min.x || body.bounds.min.x >= fluid.bounds.max.x) continue;
            if (body.bounds.max.z <= fluid.bounds.min.z || body.bounds.min.z >= fluid.bounds.max.z) continue;
            float surface = fluid.surfaceHeight(body.position.x, body.position.z, simulationTime);
            float top = Math.min(body.bounds.max.y, surface);
            float bottom = Math.max(body.bounds.min.y, fluid.bounds.min.y);
            if (top <= bottom) continue;
            float overlapX = Math.min(body.bounds.max.x, fluid.bounds.max.x) - Math.max(body.bounds.min.x, fluid.bounds.min.x);
            float overlapZ = Math.min(body.bounds.max.z, fluid.bounds.max.z) - Math.max(body.bounds.min.z, fluid.bounds.min.z);
            float overlapY = top - bottom;
            if (overlapX <= 0f || overlapZ <= 0f || overlapY <= 0f) continue;
            float submergedFraction = (overlapX * overlapY * overlapZ) / bodyVolume;
            submergedFraction = Math.max(0f, Math.min(1f, submergedFraction));
            float submergedVolume = submergedFraction * bodyVolume;
            // Buoyant acceleration opposes gravity; density is relative to the body's mass.
            float upAcceleration = -gravity.y * fluid.density * (submergedVolume / body.mass) * body.gravityScale;
            body.velocity.y += upAcceleration * dt;
            float drag = Math.max(0f, 1f - fluid.linearDrag * submergedFraction * dt);
            body.velocity.mul(drag);
            body.angularVelocity.mul(drag);
        }
    }

    private static float shapeVolume(PhysicsBody3D body) {
        if (body.shape == Shape3D.SPHERE) return (float) (4.0 / 3.0 * Math.PI) * body.radius * body.radius * body.radius;
        return 8f * body.halfExtents.x * body.halfExtents.y * body.halfExtents.z;
    }

    void updateBounds(PhysicsBody3D body) {
        if (body.shape == Shape3D.SPHERE) {
            float r = body.radius;
            body.bounds.set(body.position.x - r, body.position.y - r, body.position.z - r,
                    body.position.x + r, body.position.y + r, body.position.z + r);
        } else {
            body.bounds.set(body.position.x - body.halfExtents.x, body.position.y - body.halfExtents.y,
                    body.position.z - body.halfExtents.z, body.position.x + body.halfExtents.x,
                    body.position.y + body.halfExtents.y, body.position.z + body.halfExtents.z);
        }
    }

    private boolean resolveContact(PhysicsBody3D a, PhysicsBody3D b, float dt) {
        updateBounds(a);
        updateBounds(b);
        if (!collide(a, b)) return false;
        if (a.sleeping && b.type == BodyType3D.DYNAMIC && !b.sleeping && b.velocity.lengthSquared() > 0.04f) a.wake();
        if (b.sleeping && a.type == BodyType3D.DYNAMIC && !a.sleeping && a.velocity.lengthSquared() > 0.04f) b.wake();
        float invA = a.type == BodyType3D.DYNAMIC && !a.sleeping ? a.inverseMass : 0f;
        float invB = b.type == BodyType3D.DYNAMIC && !b.sleeping ? b.inverseMass : 0f;
        float invSum = invA + invB;
        if (invSum <= 0f) return false;

        // Normal points from A toward B; push A back and B forward along it.
        float correction = Math.max(penetration[0] - 0.003f, 0f) / invSum * 0.8f;
        a.position.addScaled(normal, -correction * invA);
        b.position.addScaled(normal, correction * invB);
        updateBounds(a);
        updateBounds(b);

        relativeVelocity.set(b.velocity.x - a.velocity.x, b.velocity.y - a.velocity.y, b.velocity.z - a.velocity.z);
        float velocityAlongNormal = relativeVelocity.dot(normal);
        if (velocityAlongNormal > 0f) return true;
        float restitution = Math.abs(velocityAlongNormal) < 0.5f ? 0f : Math.min(a.restitution, b.restitution);
        float impulseMagnitude = -(1f + restitution) * velocityAlongNormal / invSum;
        a.velocity.addScaled(normal, -impulseMagnitude * invA);
        b.velocity.addScaled(normal, impulseMagnitude * invB);

        // Coulomb friction along the contact tangent.
        relativeVelocity.set(b.velocity.x - a.velocity.x, b.velocity.y - a.velocity.y, b.velocity.z - a.velocity.z);
        tangent.set(relativeVelocity.x - normal.x * relativeVelocity.dot(normal),
                relativeVelocity.y - normal.y * relativeVelocity.dot(normal),
                relativeVelocity.z - normal.z * relativeVelocity.dot(normal));
        if (tangent.lengthSquared() > 1.0e-8f) {
            tangent.normalize();
            float tangentImpulse = -relativeVelocity.dot(tangent) / invSum;
            float maxFriction = impulseMagnitude * (float) Math.sqrt(a.friction * b.friction);
            tangentImpulse = Math.max(-maxFriction, Math.min(maxFriction, tangentImpulse));
            a.velocity.addScaled(tangent, -tangentImpulse * invA);
            b.velocity.addScaled(tangent, tangentImpulse * invB);
        }
        if (a.type == BodyType3D.DYNAMIC && normal.y < -0.5f) a.onGround = true;
        if (b.type == BodyType3D.DYNAMIC && normal.y > 0.5f) b.onGround = true;
        return true;
    }

    private boolean collide(PhysicsBody3D a, PhysicsBody3D b) {
        if (a.shape == Shape3D.SPHERE && b.shape == Shape3D.SPHERE) return collideSphereSphere(a, b);
        if (a.shape == Shape3D.BOX && b.shape == Shape3D.BOX) return collideBoxBox(a, b);
        if (a.shape == Shape3D.SPHERE) {
            // Helper yields box(B) -> sphere(A); negate to get the A -> B normal.
            if (!collideSphereBox(a, b, tmpDelta, penetration)) return false;
            normal.set(-tmpDelta.x, -tmpDelta.y, -tmpDelta.z);
            return true;
        }
        // Box A vs Sphere B: helper yields box(A) -> sphere(B), which is already the A -> B normal.
        return collideSphereBox(b, a, normal, penetration);
    }

    private boolean collideSphereSphere(PhysicsBody3D a, PhysicsBody3D b) {
        tmpDelta.set(b.position.x - a.position.x, b.position.y - a.position.y, b.position.z - a.position.z);
        float radiusSum = a.radius + b.radius;
        float distanceSq = tmpDelta.lengthSquared();
        if (distanceSq >= radiusSum * radiusSum) return false;
        float distance = (float) Math.sqrt(distanceSq);
        if (distance < 1.0e-6f) {
            normal.set(1f, 0f, 0f);
            penetration[0] = radiusSum;
        } else {
            normal.set(tmpDelta.x / distance, tmpDelta.y / distance, tmpDelta.z / distance);
            penetration[0] = radiusSum - distance;
        }
        return true;
    }

    private boolean collideBoxBox(PhysicsBody3D a, PhysicsBody3D b) {
        AABB ba = a.bounds;
        AABB bb = b.bounds;
        float overlapX = Math.min(ba.max.x, bb.max.x) - Math.max(ba.min.x, bb.min.x);
        if (overlapX <= 0f) return false;
        float overlapY = Math.min(ba.max.y, bb.max.y) - Math.max(ba.min.y, bb.min.y);
        if (overlapY <= 0f) return false;
        float overlapZ = Math.min(ba.max.z, bb.max.z) - Math.max(ba.min.z, bb.min.z);
        if (overlapZ <= 0f) return false;
        if (overlapX <= overlapY && overlapX <= overlapZ) {
            normal.set(b.position.x >= a.position.x ? 1f : -1f, 0f, 0f);
            penetration[0] = overlapX;
        } else if (overlapY <= overlapZ) {
            normal.set(0f, b.position.y >= a.position.y ? 1f : -1f, 0f);
            penetration[0] = overlapY;
        } else {
            normal.set(0f, 0f, b.position.z >= a.position.z ? 1f : -1f);
            penetration[0] = overlapZ;
        }
        return true;
    }

    /**
     * Sphere-vs-AABB narrowphase. Writes a normal pointing from the box toward the sphere into
     * {@code outNormal} and the penetration depth into {@code outPenetration[0]}.
     */
    private static boolean collideSphereBox(PhysicsBody3D sphere, PhysicsBody3D box, Vec3 outNormal, float[] outPenetration) {
        AABB bounds = box.bounds;
        Vec3 center = sphere.position;
        boolean inside = center.x > bounds.min.x && center.x < bounds.max.x
                && center.y > bounds.min.y && center.y < bounds.max.y
                && center.z > bounds.min.z && center.z < bounds.max.z;
        float radius = sphere.radius;
        if (!inside) {
            float cx = Math.max(bounds.min.x, Math.min(bounds.max.x, center.x));
            float cy = Math.max(bounds.min.y, Math.min(bounds.max.y, center.y));
            float cz = Math.max(bounds.min.z, Math.min(bounds.max.z, center.z));
            float dx = center.x - cx;
            float dy = center.y - cy;
            float dz = center.z - cz;
            float distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq >= radius * radius) return false;
            float distance = (float) Math.sqrt(distanceSq);
            if (distance < 1.0e-6f) {
                outNormal.set(0f, 1f, 0f);
            } else {
                outNormal.set(dx / distance, dy / distance, dz / distance);
            }
            outPenetration[0] = radius - distance;
            return true;
        }
        // Center is inside the box: push out through the closest face.
        float toMinX = center.x - bounds.min.x, toMaxX = bounds.max.x - center.x;
        float toMinY = center.y - bounds.min.y, toMaxY = bounds.max.y - center.y;
        float toMinZ = center.z - bounds.min.z, toMaxZ = bounds.max.z - center.z;
        float best = toMinX;
        outNormal.set(-1f, 0f, 0f);
        if (toMaxX < best) { best = toMaxX; outNormal.set(1f, 0f, 0f); }
        if (toMinY < best) { best = toMinY; outNormal.set(0f, -1f, 0f); }
        if (toMaxY < best) { best = toMaxY; outNormal.set(0f, 1f, 0f); }
        if (toMinZ < best) { best = toMinZ; outNormal.set(0f, 0f, -1f); }
        if (toMaxZ < best) { outNormal.set(0f, 0f, 1f); }
        outPenetration[0] = radius + best;
        return true;
    }

    /**
     * Ray query against all rigid bodies. The direction is normalized internally; the nearest hit
     * within {@code maxDistance} is returned.
     */
    public RaycastHit3D raycast(Vec3 origin, Vec3 direction, float maxDistance) {
        if (maxDistance <= 0f) return RaycastHit3D.miss();
        Ray ray = new Ray(origin, direction);
        float nearest = maxDistance;
        PhysicsBody3D hitBody = null;
        float hitX = 0f, hitY = 0f, hitZ = 0f;
        float hitNx = 0f, hitNy = 0f, hitNz = 0f;
        float[] t = new float[1];
        for (int i = 0; i < bodies.size; i++) {
            PhysicsBody3D body = bodies.get(i);
            updateBounds(body);
            if (body.shape == Shape3D.SPHERE) {
                if (!ray.intersectSphere(body.position, body.radius, nearest, t)) continue;
                float hx = origin.x + ray.direction.x * t[0];
                float hy = origin.y + ray.direction.y * t[0];
                float hz = origin.z + ray.direction.z * t[0];
                float nx = (hx - body.position.x) / body.radius;
                float ny = (hy - body.position.y) / body.radius;
                float nz = (hz - body.position.z) / body.radius;
                if (t[0] < nearest) {
                    nearest = t[0];
                    hitBody = body;
                    hitX = hx; hitY = hy; hitZ = hz;
                    hitNx = nx; hitNy = ny; hitNz = nz;
                }
            } else {
                if (!ray.intersectAABB(body.bounds, nearest, t)) continue;
                float hx = origin.x + ray.direction.x * t[0];
                float hy = origin.y + ray.direction.y * t[0];
                float hz = origin.z + ray.direction.z * t[0];
                float dMinX = Math.abs(hx - body.bounds.min.x), dMaxX = Math.abs(hx - body.bounds.max.x);
                float dMinY = Math.abs(hy - body.bounds.min.y), dMaxY = Math.abs(hy - body.bounds.max.y);
                float dMinZ = Math.abs(hz - body.bounds.min.z), dMaxZ = Math.abs(hz - body.bounds.max.z);
                float best = dMinX;
                float nx = -1f, ny = 0f, nz = 0f;
                if (dMaxX < best) { best = dMaxX; nx = 1f; ny = 0f; nz = 0f; }
                if (dMinY < best) { best = dMinY; nx = 0f; ny = -1f; nz = 0f; }
                if (dMaxY < best) { best = dMaxY; nx = 0f; ny = 1f; nz = 0f; }
                if (dMinZ < best) { best = dMinZ; nx = 0f; ny = 0f; nz = -1f; }
                if (dMaxZ < best) { best = dMaxZ; nx = 0f; ny = 0f; nz = 1f; }
                if (t[0] < nearest) {
                    nearest = t[0];
                    hitBody = body;
                    hitX = hx; hitY = hy; hitZ = hz;
                    hitNx = nx; hitNy = ny; hitNz = nz;
                }
            }
        }
        if (hitBody == null) return RaycastHit3D.miss();
        return new RaycastHit3D(true, hitBody, nearest, hitX, hitY, hitZ, hitNx, hitNy, hitNz);
    }
}
