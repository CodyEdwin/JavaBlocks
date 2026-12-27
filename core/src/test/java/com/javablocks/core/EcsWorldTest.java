package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.javablocks.core.ecs.Component;
import com.javablocks.core.ecs.ComponentType;
import com.javablocks.core.ecs.Entity;
import com.javablocks.core.ecs.EntitySystem;
import com.javablocks.core.ecs.Query;
import com.javablocks.core.ecs.World;
import com.javablocks.core.ecs.components.TransformComponent;
import com.javablocks.core.ecs.components.VelocityComponent;

class EcsWorldTest {
    static final class Health implements Component {
        static final ComponentType<Health> TYPE = ComponentType.of(Health.class);
        int value;

        Health(int value) {
            this.value = value;
        }
    }

    static final class Enemy implements Component {
        static final ComponentType<Enemy> TYPE = ComponentType.of(Enemy.class);
    }

    @Test
    void componentTypesAreInternedAndStoresAreDense() {
        assertSame(ComponentType.of(Health.class), ComponentType.of(Health.class));
        World world = new World();
        Entity e = world.createEntity();
        assertNull(e.get(Health.TYPE));
        e.set(Health.TYPE, new Health(10));
        assertEquals(10, e.require(Health.TYPE).value);
        assertEquals(10, world.get(e, Health.TYPE).value);
        assertTrue(e.has(Health.TYPE));
        assertThrows(IllegalStateException.class, () -> e.require(ComponentType.of(Enemy.class)));
        e.set(Health.TYPE, null);
        assertFalse(e.has(Health.TYPE));
        e.set(Enemy.TYPE, new Enemy());
        assertNotNull(e.remove(Enemy.TYPE));
        assertNull(e.get(Enemy.TYPE));
        Entity dead = world.createEntity();
        dead.destroy();
        assertThrows(IllegalStateException.class, () -> dead.set(Enemy.TYPE, new Enemy()));
        assertThrows(IllegalStateException.class, () -> world.get(dead, Enemy.TYPE));
    }

    @Test
    void queryRefreshesAndSystemsRunInPriorityOrder() {
        World world = new World();
        List<String> order = new ArrayList<>();
        world.addSystem(new EntitySystem() {
            @Override
            public void update(World w, float delta) {
                order.add("late");
            }

            @Override
            public int priority() {
                return 10;
            }
        });
        world.addSystem(new EntitySystem() {
            @Override
            public void update(World w, float delta) {
                order.add("early");
            }

            @Override
            public int priority() {
                return -5;
            }
        });

        Entity a = world.createEntity().set(TransformComponent.TYPE, new TransformComponent(0, 0, 0))
                .set(VelocityComponent.TYPE, new VelocityComponent());
        Entity b = world.createEntity().set(TransformComponent.TYPE, new TransformComponent(1, 0, 0))
                .set(VelocityComponent.TYPE, new VelocityComponent());
        world.createEntity().set(TransformComponent.TYPE, new TransformComponent(2, 0, 0));

        EntitySystem mover = new EntitySystem() {
            private final Query query = world.query(TransformComponent.TYPE, VelocityComponent.TYPE);

            @Override
            public void update(World w, float delta) {
                for (Entity e : query.refresh()) {
                    TransformComponent t = e.require(TransformComponent.TYPE);
                    t.local.position.addScaled(e.require(VelocityComponent.TYPE).linear, delta);
                }
            }
        };
        world.addSystem(mover);
        a.require(VelocityComponent.TYPE).linear.set(2, 0, 0);
        b.require(VelocityComponent.TYPE).linear.set(0, 3, 0);
        world.update(0.5f);

        assertEquals(List.of("early", "late"), order);
        assertEquals(1f, a.require(TransformComponent.TYPE).local.position.x, 1.0e-5f);
        assertEquals(1.5f, b.require(TransformComponent.TYPE).local.position.y, 1.0e-5f);
        Query moving = world.query(TransformComponent.TYPE, VelocityComponent.TYPE).refresh();
        assertEquals(2, moving.size());
        assertTrue(moving.iterator().hasNext());
        b.destroy();
        assertEquals(1, moving.refresh().size());
    }

    @Test
    void destroyedIdsAreRecycledWithNewGenerations() {
        World world = new World();
        Entity first = world.createEntity();
        int id = first.id();
        int generation = first.generation();
        first.set(Health.TYPE, new Health(50));
        first.destroy();
        first.destroy();
        assertFalse(first.isAlive());
        assertEquals(1, world.freeIdCount());
        assertEquals(0, world.entityCount());

        Entity reused = world.createEntity();
        assertEquals(id, reused.id());
        assertNotEquals(generation, reused.generation());
        assertFalse(first.isAlive());
        assertTrue(reused.isAlive());
        assertNull(reused.get(Health.TYPE), "components of recycled id must be cleared");

        // Churn must not grow entity storage beyond the peak live count.
        World churn = new World();
        for (int i = 0; i < 100; i++) {
            Entity e = churn.createEntity();
            e.set(Health.TYPE, new Health(i));
            e.destroy();
        }
        Entity recycled = churn.createEntity();
        assertEquals(0, recycled.id(), "id slot 0 was recycled");
        assertEquals(101, recycled.generation(), "generation increased across every recycle");
        assertEquals(1, churn.createEntity().id(), "fresh id slot follows recycled slot");
        churn.destroyEntity(recycled);
        Entity recycledAgain = churn.createEntity();
        assertEquals(0, recycledAgain.id());
        assertEquals(102, recycledAgain.generation());
        assertEquals(2, churn.entityCount());
        assertEquals(0, churn.freeIdCount());
    }

    @Test
    void clearRemovesEntitiesButKeepsSystems() {
        World world = new World();
        AtomicInteger calls = new AtomicInteger();
        world.addSystem((w, delta) -> calls.incrementAndGet());
        world.createEntity().set(Health.TYPE, new Health(1));
        world.update(1f);
        world.clear();
        world.update(1f);
        assertEquals(0, world.entityCount());
        assertEquals(2, calls.get());
        assertNotNull(world.createEntity());
    }
}
