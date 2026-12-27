package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.javablocks.core.ai.AStarPathfinder;
import com.javablocks.core.ai.BehaviorTree;
import com.javablocks.core.ai.BehaviorTree.Blackboard;
import com.javablocks.core.ai.BehaviorTree.Status;
import com.javablocks.core.ai.GridPos;
import com.javablocks.core.ai.NavigationGrid;
import com.javablocks.core.ai.StateMachine;
import com.javablocks.core.procgen.HydraulicErosion;
import com.javablocks.core.procgen.PerlinNoise;
import com.javablocks.core.procgen.PropScatter;
import com.javablocks.core.procgen.TerrainData;
import com.javablocks.core.procgen.TerrainGenerator;
import com.javablocks.core.procgen.ThermalErosion;

class AiAndProcGenTest {

    @Test
    void aStarRoutesAroundWallsAndHandlesUnreachableTargets() {
        NavigationGrid grid = new NavigationGrid(10, 10);
        for (int y = 0; y < 10; y++) grid.setBlocked(4, y, true);
        grid.setBlocked(4, 7, false);
        AStarPathfinder finder = new AStarPathfinder();
        List<GridPos> path = finder.findPath(grid, new GridPos(1, 1), new GridPos(8, 1));
        assertFalse(path.isEmpty());
        assertEquals(new GridPos(1, 1), path.get(0));
        assertEquals(new GridPos(8, 1), path.get(path.size() - 1));
        assertTrue(path.contains(new GridPos(4, 7)), "path must pass through the only gap");
        assertTrue(path.size() > 14, "detour around the wall should be longer than the Manhattan distance");
        for (int i = 0; i < path.size(); i++) {
            GridPos cell = path.get(i);
            assertFalse(grid.isBlocked(cell.x(), cell.y()));
            if (i > 0) {
                GridPos prev = path.get(i - 1);
                int dx = Math.abs(cell.x() - prev.x());
                int dy = Math.abs(cell.y() - prev.y());
                assertTrue(dx <= 1 && dy <= 1 && dx + dy > 0, "consecutive cells must be 8-neighbors");
                if (dx == 1 && dy == 1) {
                    assertFalse(grid.isBlocked(cell.x(), prev.y()), "diagonal cannot cut a blocked corner");
                    assertFalse(grid.isBlocked(prev.x(), cell.y()), "diagonal cannot cut a blocked corner");
                }
            }
        }

        grid.setBlocked(4, 7, true);
        assertTrue(finder.findPath(grid, new GridPos(1, 1), new GridPos(8, 1)).isEmpty());
        assertEquals(List.of(new GridPos(1, 1)), finder.findPath(grid, new GridPos(1, 1), new GridPos(1, 1)));
        assertTrue(finder.findPath(grid, new GridPos(4, 4), new GridPos(1, 1)).isEmpty(), "blocked start");
        assertTrue(finder.findPath(grid, new GridPos(0, 0), new GridPos(99, 0)).isEmpty(), "out of bounds goal");

        NavigationGrid tiny = new NavigationGrid(3, 3);
        tiny.setBlocked(1, 0, true);
        tiny.setBlocked(0, 1, true);
        List<GridPos> detour = finder.findPath(tiny, new GridPos(0, 0), new GridPos(1, 1));
        assertTrue(detour.isEmpty(), "both orthogonal exits are blocked, so corner-cutting diagonal is forbidden");
        tiny.setBlocked(0, 1, false);
        detour = finder.findPath(tiny, new GridPos(0, 0), new GridPos(1, 1));
        assertFalse(detour.isEmpty());
        for (int i = 1; i < detour.size(); i++) {
            GridPos a = detour.get(i - 1);
            GridPos b = detour.get(i);
            if (a.x() != b.x() && a.y() != b.y()) {
                assertFalse(tiny.isBlocked(a.x(), b.y()) && tiny.isBlocked(b.x(), a.y()));
            }
        }
        assertEquals(3, tiny.width());
        assertThrows(IllegalArgumentException.class, () -> tiny.setBlocked(-1, 0, true));
    }

    static final class EnemyState implements StateMachine.State {
        final String name;
        final AtomicInteger entered = new AtomicInteger();
        final AtomicInteger exited = new AtomicInteger();
        final AtomicInteger updates = new AtomicInteger();

        EnemyState(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public void enter(StateMachine machine) {
            entered.incrementAndGet();
        }

        @Override
        public void exit(StateMachine machine) {
            exited.incrementAndGet();
        }

        @Override
        public void update(StateMachine machine, float delta) {
            updates.incrementAndGet();
        }
    }

    @Test
    void stateMachineTransitionsPatrolAlertAttack() {
        StateMachine fsm = new StateMachine();
        EnemyState patrol = new EnemyState("patrol");
        EnemyState alert = new EnemyState("alert");
        EnemyState attack = new EnemyState("attack");
        fsm.addState(patrol).addState(alert).addState(attack);
        final boolean[] flags = new boolean[3]; // 0 see player, 1 in range, 2 lost
        fsm.addTransition("patrol", "alert", 0, () -> flags[0]);
        fsm.addTransition("alert", "attack", 0, () -> flags[1]);
        fsm.addTransition("alert", "patrol", 1, () -> flags[2]);
        fsm.addTransition("attack", "patrol", 0, () -> flags[2]);
        List<String> changes = new ArrayList<>();
        fsm.addListener(changes::add);
        fsm.setInitialState("patrol");
        assertEquals("patrol", fsm.currentState());

        fsm.update(0.5f);
        fsm.update(0.5f);
        assertEquals("patrol", fsm.currentState());
        assertEquals(1f, fsm.timeInState(), 1.0e-5f);
        assertEquals(2, patrol.updates.get());

        flags[0] = true;
        fsm.update(0.1f);
        assertEquals("alert", fsm.currentState());
        assertEquals("patrol", fsm.previousState());
        assertEquals(1, patrol.exited.get());
        assertEquals(1, alert.entered.get());
        assertEquals(0f, fsm.timeInState());

        flags[0] = false;
        flags[1] = true;
        flags[2] = true;
        fsm.update(0.1f);
        assertEquals("attack", fsm.currentState(), "higher-priority alert->attack wins over alert->patrol");
        assertEquals("alert", fsm.previousState());
        fsm.update(0.2f);
        assertEquals("patrol", fsm.currentState());
        assertEquals(1, attack.entered.get());
        assertEquals(2, patrol.entered.get());
        assertEquals(List.of("patrol", "alert", "attack", "patrol"), changes);
        assertEquals(3, fsm.changeCount());
        assertEquals(3, fsm.stateCount());
        fsm.changeState("patrol");
        assertEquals(4, fsm.changeCount());
        assertThrows(IllegalArgumentException.class, () -> fsm.addState(new EnemyState("patrol")));
        assertThrows(IllegalArgumentException.class, () -> fsm.addTransition("patrol", "missing", 0, () -> true));
        assertThrows(IllegalArgumentException.class, () -> fsm.changeState("nope"));
        StateMachine empty = new StateMachine();
        assertThrows(IllegalStateException.class, () -> empty.update(0.1f));
    }

    @Test
    void behaviorTreeSelectsAttackOrPatrolAndHandlesRunning() {
        AtomicInteger patrolTicks = new AtomicInteger();
        AtomicInteger attackTicks = new AtomicInteger();
        BehaviorTree tree = new BehaviorTree(BehaviorTree.selector(
                BehaviorTree.sequence(
                        BehaviorTree.condition(bb -> bb.getBool("enemyNear", false)),
                        BehaviorTree.action(bb -> {
                            attackTicks.incrementAndGet();
                            bb.put("lastAction", "attack");
                            return Status.SUCCESS;
                        })),
                BehaviorTree.action(bb -> {
                    patrolTicks.incrementAndGet();
                    bb.put("lastAction", "patrol");
                    return Status.SUCCESS;
                })));
        tree.blackboard().put("enemyNear", false);
        assertEquals(Status.SUCCESS, tree.tick(0.1f));
        assertEquals("patrol", tree.blackboard().get("lastAction"));
        assertEquals(1, patrolTicks.get());
        assertEquals(0, attackTicks.get());

        tree.blackboard().put("enemyNear", true);
        assertEquals(Status.SUCCESS, tree.tick(0.1f));
        assertEquals("attack", tree.blackboard().get("lastAction"));
        assertEquals(1, attackTicks.get());
        assertEquals(1, patrolTicks.get());

        int[] attempts = {0};
        BehaviorTree.Behavior flaky = new BehaviorTree.Behavior() {
            @Override
            public Status tick(Blackboard bb) {
                attempts[0]++;
                return attempts[0] < 3 ? Status.RUNNING : Status.SUCCESS;
            }

            @Override
            public void reset() {
                attempts[0] = 0;
            }
        };
        BehaviorTree runner = new BehaviorTree(BehaviorTree.sequence(BehaviorTree.action(bb -> Status.SUCCESS), flaky));
        assertEquals(Status.RUNNING, runner.tick(0.1f));
        assertEquals(Status.RUNNING, runner.tick(0.1f));
        assertEquals(Status.SUCCESS, runner.tick(0.1f));
        assertEquals(3, attempts[0]);
        runner.reset();
        assertEquals(Status.RUNNING, runner.tick(0.1f), "reset propagates to stateful leaves");
        assertEquals(1, attempts[0]);

        Blackboard bb = new Blackboard();
        bb.put("hp", 42).put("name", "bot");
        assertEquals(42, bb.getInt("hp", 0));
        assertEquals(0.5f, bb.getFloat("missing", 0.5f), 1.0e-6f);
        assertEquals(Status.FAILURE, BehaviorTree.inverter(BehaviorTree.success()).tick(bb));
        assertEquals(Status.SUCCESS, BehaviorTree.inverter(BehaviorTree.failure()).tick(bb));
        assertEquals(Status.RUNNING, BehaviorTree.inverter(bb2 -> Status.RUNNING).tick(bb));
        assertThrows(IllegalArgumentException.class, () -> BehaviorTree.sequence());
        assertThrows(IllegalArgumentException.class, () -> tree.tick(-1f));
    }

    @Test
    void perlinNoiseIsDeterministicBoundedAndSeedSensitive() {
        PerlinNoise a = new PerlinNoise(42);
        PerlinNoise b = new PerlinNoise(42);
        PerlinNoise c = new PerlinNoise(43);
        boolean differs = false;
        for (int i = 0; i < 100; i++) {
            float x = i * 0.137f;
            float y = i * -0.073f;
            float va = a.noise2D(x, y);
            float vb = b.noise2D(x, y);
            assertEquals(va, vb, 0f);
            assertTrue(va >= -1f && va <= 1f);
            float fbm = a.fbm2D(x, y, 5, 2f, 0.5f);
            assertTrue(fbm >= -1f && fbm <= 1f);
            assertTrue(Float.isFinite(fbm));
            if (va != c.noise2D(x, y)) differs = true;
        }
        assertTrue(differs, "different seeds must change the noise field");
        assertTrue(Math.abs(a.noise2D(1.0f, 1.0f) - a.noise2D(1.01f, 1.0f)) < 0.2f, "noise should be smooth");
        assertThrows(IllegalArgumentException.class, () -> a.fbm2D(0, 0, 0, 2f, 0.5f));
    }

    @Test
    void terrainGenerationBiomesMeshAndErosion() {
        TerrainGenerator generator = new TerrainGenerator();
        TerrainGenerator.Params params = new TerrainGenerator.Params(65, 65, 2025L);
        TerrainData terrain = generator.generate(params);
        TerrainData again = generator.generate(params);
        assertEquals(65, terrain.width());
        assertEquals(65, terrain.height());
        assertEquals(22f, terrain.heightScale(), 1.0e-5f);
        assertEquals(100f, terrain.worldSize(), 1.0e-5f);
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        Set<TerrainData.Biome> biomes = new HashSet<>();
        for (int z = 0; z < terrain.height(); z++) {
            for (int x = 0; x < terrain.width(); x++) {
                float h = terrain.normalizedHeight(x, z);
                assertEquals(h, again.normalizedHeight(x, z), 0f, "generation must be deterministic");
                assertTrue(h >= 0f && h <= 1f);
                min = Math.min(min, h);
                max = Math.max(max, h);
                biomes.add(terrain.biomeAt(x, z));
                if (h < terrain.waterLevel()) assertEquals(TerrainData.Biome.WATER, terrain.biomeAt(x, z));
            }
        }
        assertTrue(max - min > 0.25f, "terrain should have meaningful relief, range=" + (max - min));
        assertTrue(biomes.size() >= 3, "expected multiple biomes, got " + biomes);
        assertEquals(terrain.normalizedHeight(10, 20), terrain.sampleNormalized(10f / 64f, 20f / 64f), 1.0e-5f);
        assertEquals(terrain.normalizedHeight(10, 20) * 22f, terrain.sampleHeightMeters(10f / 64f, 20f / 64f), 1.0e-4f);
        assertEquals(TerrainData.Biome.WATER, TerrainData.classify(0.1f, 0.5f, 0.3f));
        assertEquals(TerrainData.Biome.BEACH, TerrainData.classify(0.33f, 0.5f, 0.3f));
        assertEquals(TerrainData.Biome.DESERT, TerrainData.classify(0.5f, 0.1f, 0.3f));
        assertEquals(TerrainData.Biome.GRASSLAND, TerrainData.classify(0.5f, 0.4f, 0.3f));
        assertEquals(TerrainData.Biome.FOREST, TerrainData.classify(0.5f, 0.7f, 0.3f));
        assertEquals(TerrainData.Biome.ROCK, TerrainData.classify(0.7f, 0.5f, 0.3f));
        assertEquals(TerrainData.Biome.SNOW, TerrainData.classify(0.9f, 0.5f, 0.3f));
        assertThrows(IllegalArgumentException.class, () -> new TerrainGenerator.Params(1, 2, 1).validate());
        TerrainGenerator.Params badParams = new TerrainGenerator.Params(4, 4, 1);
        badParams.octaves = 0;
        assertThrows(IllegalArgumentException.class, badParams::validate);

        var mesh = terrain.toMeshData();
        assertEquals(64 * 64 * 6, mesh.vertexCount);
        assertEquals(mesh.vertexCount * 8, mesh.vertices.length);
        for (int i = 0; i < mesh.vertices.length; i += 8) {
            float nx = mesh.vertices[i + 3], ny = mesh.vertices[i + 4], nz = mesh.vertices[i + 5];
            assertTrue(Float.isFinite(mesh.vertices[i]) && Float.isFinite(mesh.vertices[i + 1]));
            assertEquals(1f, nx * nx + ny * ny + nz * nz, 1.0e-3f);
            assertTrue(ny > 0f);
        }

        // Thermal erosion must move material and reduce elevation variance.
        TerrainData thermal = generator.generate(params);
        float[] beforeHeights = thermal.copyHeights();
        double varianceBefore = variance(beforeHeights);
        ThermalErosion.erode(thermal, 80, 0.008f, 0.5f);
        float[] afterThermalHeights = thermal.copyHeights();
        assertTrue(variance(afterThermalHeights) < varianceBefore, "thermal erosion should smooth sharp peaks");
        boolean changed = false;
        for (int i = 0; i < beforeHeights.length; i++) {
            assertTrue(afterThermalHeights[i] >= 0f && afterThermalHeights[i] <= 1.2f);
            if (Math.abs(beforeHeights[i] - afterThermalHeights[i]) > 1.0e-5f) changed = true;
        }
        assertTrue(changed);
        assertThrows(IllegalArgumentException.class, () -> ThermalErosion.erode(thermal, 1, 0.01f, 2f));

        // Hydraulic erosion is deterministic for a seed and visibly changes the heightfield.
        TerrainData hydraulicA = generator.generate(params);
        TerrainData hydraulicB = generator.generate(params);
        float[] rawBefore = hydraulicA.copyHeights();
        HydraulicErosion.erode(hydraulicA, 600, 30, 99L, 0.3f, 0.3f, 0.05f, 4f);
        HydraulicErosion.erode(hydraulicB, 600, 30, 99L, 0.3f, 0.3f, 0.05f, 4f);
        float[] afterA = hydraulicA.copyHeights();
        float[] afterB = hydraulicB.copyHeights();
        double hydraulicDelta = 0.0;
        for (int i = 0; i < rawBefore.length; i++) {
            assertEquals(afterA[i], afterB[i], 0f);
            hydraulicDelta += Math.abs(rawBefore[i] - afterA[i]);
            assertTrue(Float.isFinite(afterA[i]));
            assertTrue(afterA[i] > -0.01f && afterA[i] < 1.3f);
        }
        assertTrue(hydraulicDelta > 0.01);
        assertThrows(IllegalArgumentException.class, () -> HydraulicErosion.erode(hydraulicA, 1, 5, 1L, 0.2f, 2f, 0.1f, 1f));
    }

    private static double variance(float[] heights) {
        double sum = 0.0;
        for (float h : heights) sum += h;
        double mean = sum / heights.length;
        double var = 0.0;
        for (float h : heights) var += (h - mean) * (h - mean);
        return var / heights.length;
    }

    @Test
    void propScatteringRespectsTerrainRulesSpacingAndDeterminism() {
        TerrainGenerator generator = new TerrainGenerator();
        TerrainGenerator.Params params = new TerrainGenerator.Params(65, 65, 2025L);
        TerrainData terrain = generator.generate(params);
        PropScatter scatter = new PropScatter();
        PropScatter.ScatterConfig config = new PropScatter.ScatterConfig();
        config.seed = 77L;
        config.targetCount = 180;
        config.minHeight = terrain.waterLevel() + 0.06f;
        config.maxHeight = 0.72f;
        config.maxSlope = 2.2f;
        config.minSpacing = 3.0f;
        config.prefabIds = new String[]{"oak", "pine", "rock"};
        List<PropScatter.ScatteredProp> props = scatter.scatter(terrain, config);
        List<PropScatter.ScatteredProp> again = scatter.scatter(terrain, config);
        assertEquals(props, again, "scatter must be deterministic");
        assertFalse(props.isEmpty(), "expected some props to pass filters");
        assertTrue(props.size() <= config.targetCount);
        for (int i = 0; i < props.size(); i++) {
            PropScatter.ScatteredProp prop = props.get(i);
            assertTrue(List.of(config.prefabIds).contains(prop.prefabId()));
            assertTrue(prop.scale() >= config.minScale && prop.scale() <= config.maxScale);
            assertTrue(prop.rotationYDegrees() >= 0f && prop.rotationYDegrees() < 360f);
            float u = prop.x() / terrain.worldSize() + 0.5f;
            float v = prop.z() / terrain.worldSize() + 0.5f;
            float height = terrain.sampleNormalized(u, v);
            assertTrue(height >= config.minHeight - 1.0e-4f && height <= config.maxHeight + 1.0e-4f);
            assertNotEquals(TerrainData.Biome.WATER, terrain.biomeAtWorld(prop.x(), prop.z()));
            assertEquals(height * terrain.heightScale(), prop.y(), 1.0e-3f);
            assertTrue(terrain.sampleSlope(u, v) <= config.maxSlope + 1.0e-4f);
            for (int j = 0; j < i; j++) {
                PropScatter.ScatteredProp other = props.get(j);
                float dx = prop.x() - other.x();
                float dz = prop.z() - other.z();
                assertTrue(dx * dx + dz * dz >= config.minSpacing * config.minSpacing - 1.0e-4f, "props must respect spacing");
            }
        }
        config.prefabIds = new String[0];
        assertThrows(IllegalArgumentException.class, config::validate);
        config.targetCount = 0;
        config.prefabIds = new String[]{"oak"};
        assertTrue(scatter.scatter(terrain, config).isEmpty());
    }
}
