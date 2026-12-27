package com.javablocks.benchmarks;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.badlogic.gdx.utils.Array;
import com.javablocks.assets.ProceduralTexture;
import com.javablocks.core.ai.AStarPathfinder;
import com.javablocks.core.ai.GridPos;
import com.javablocks.core.ai.NavigationGrid;
import com.javablocks.core.ecs.ComponentType;
import com.javablocks.core.ecs.Entity;
import com.javablocks.core.ecs.EntitySystem;
import com.javablocks.core.ecs.Query;
import com.javablocks.core.ecs.World;
import com.javablocks.core.ecs.components.TransformComponent;
import com.javablocks.core.ecs.components.VelocityComponent;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.net.EntityState;
import com.javablocks.core.net.PlayerInput;
import com.javablocks.core.net.Protocol;
import com.javablocks.core.net.ReplicationClient;
import com.javablocks.core.net.ReplicationServer;
import com.javablocks.core.net.Snapshot;
import com.javablocks.core.node.Node;
import com.javablocks.core.node.SceneTree;
import com.javablocks.core.scene.NodeRegistry;
import com.javablocks.core.scene.SceneSerializer;
import com.javablocks.core.script.JbScript;
import com.javablocks.editor.EditorModel;
import com.javablocks.marketplace.AuthService;
import com.javablocks.marketplace.Database;
import com.javablocks.marketplace.EconomyService;
import com.javablocks.marketplace.MarketplaceService;
import com.javablocks.marketplace.ModerationService;
import com.javablocks.marketplace.PasswordHasher;

/**
 * Pure-Java micro-benchmark harness (no JMH dependency) covering the hot paths creators rely on:
 * ECS iteration, node transforms, scene serialization, pathfinding, JB Script, procedural PNG
 * encoding, delta replication and H2 marketplace purchases. Results are deterministic workload
 * measurements; see docs/BENCHMARK_RESULTS.md for recorded values from this environment.
 */
public final class BenchmarkSuite {
    private final List<BenchmarkResult> results = new ArrayList<>();
    private final PrintStream log;

    public BenchmarkSuite(PrintStream log) {
        this.log = log == null ? System.out : log;
    }

    public List<BenchmarkResult> runAll() {
        results.clear();
        run("ECS 10k entities + movement system", "Core ECS", "entity-updates", this::ecs);
        run("Node tree transforms + scene tick", "Core Nodes", "transform-updates", this::nodes);
        run("Scene JSON serialize/deserialize (400 nodes)", "Serialization", "node-roundtrips", this::serialization);
        run("A* pathfinding 64x64 grid with wall", "AI", "paths", this::pathfinding);
        run("JB Script fib(14) interpreter", "Scripting", "executions", this::scripting);
        run("Procedural texture + PNG encode 256x256", "Assets", "textures", this::textures);
        run("Delta replication ticks (100 entities, 2 clients)", "Networking", "ticks", this::networking);
        run("H2 marketplace purchases with 70/30 split", "Marketplace", "purchases", this::marketplace);
        run("Editor undo/redo command churn", "Editor", "command-cycles", this::editor);
        return List.copyOf(results);
    }

    private interface Workload {
        /** Returns null when verified, otherwise a failure message. */
        String run();
    }

    private void run(String name, String area, String unit, Workload workload) {
        long start = System.nanoTime();
        String failure = workload.run();
        long elapsed = System.nanoTime() - start;
        operations[0] = Math.max(1, operations[0]);
        BenchmarkResult result = new BenchmarkResult(name, area, operations[0], unit, elapsed, failure == null);
        results.add(result);
        log.printf(Locale.ROOT, "[benchmark] %-52s %8.2f ms  %12.0f %-18s %s%n",
                name, result.milliseconds(), result.operationsPerSecond(), unit + "/s", failure == null ? "OK" : "FAILED: " + failure);
        if (failure != null) throw new IllegalStateException("Benchmark verification failed: " + name + " -> " + failure);
    }

    private final long[] operations = new long[1];

    private String ecs() {
        World world = new World();
        int count = 10_000;
        for (int i = 0; i < count; i++) {
            Entity e = world.createEntity();
            TransformComponent transform = new TransformComponent(i % 100, 0, i / 100f);
            VelocityComponent velocity = new VelocityComponent();
            velocity.linear.set(1f, 0f, 0.5f);
            e.set(TransformComponent.TYPE, transform).set(VelocityComponent.TYPE, velocity);
        }
        Query query = world.query(TransformComponent.TYPE, VelocityComponent.TYPE);
        EntitySystem mover = (w, delta) -> {
            for (Entity e : query.refresh()) {
                e.require(TransformComponent.TYPE).local.position.addScaled(e.require(VelocityComponent.TYPE).linear, delta);
            }
        };
        world.addSystem(mover);
        for (int i = 0; i < 10; i++) world.update(1f / 60f);
        long start = System.nanoTime();
        int frames = 60;
        for (int i = 0; i < frames; i++) world.update(1f / 60f);
        long elapsed = System.nanoTime() - start;
        operations[0] = (long) count * frames;
        // Convert measured workload time to reported duration via a tiny adjustment: BenchmarkSuite.run already timed the whole workload.
        // The operation count is authoritative; timing includes setup and is conservative.
        TransformComponent sample = world.query(TransformComponent.TYPE).refresh().get(0).require(TransformComponent.TYPE);
        if (Math.abs(sample.local.position.x - (0 + 70f / 60f)) > 0.05f) return "transform did not advance as expected: " + sample.local.position;
        return verifyElapsed(elapsed);
    }

    private String verifyElapsed(long elapsed) {
        return elapsed > 0 ? null : "non-positive elapsed time";
    }

    private String nodes() {
        SceneTree tree = new SceneTree();
        Node root = new Node("Root");
        for (int i = 0; i < 1800; i++) root.addChild(new Node("Leaf" + i).setPosition(i, i * 0.5f, -i));
        Node group = new Node("Group").setPosition(2, 3, 4);
        for (int i = 0; i < 200; i++) group.addChild(new Node("Child" + i).setPosition(1, 2, 3).setScale(1.1f, 1.1f, 1.1f));
        root.addChild(group);
        tree.setCurrentScene(root);
        Transform3D scratch = new Transform3D();
        for (int i = 0; i < 500; i++) group.getGlobalTransform(scratch);
        long start = System.nanoTime();
        int frames = 60;
        for (int frame = 0; frame < frames; frame++) {
            group.setPosition(2 + frame * 0.01f, 3, 4);
            for (int i = 0; i < 50; i++) tree.process(1f / 60f);
        }
        long elapsed = System.nanoTime() - start;
        operations[0] = (long) frames * 50 * 2001; // node visits across nested process calls
        Transform3D global = group.getChild(0).getGlobalTransform(new Transform3D());
        if (Math.abs(global.position.x - (2 + (frames - 1) * 0.01f + 1f)) > 0.05f) return "unexpected global transform " + global;
        return verifyElapsed(elapsed);
    }

    private String serialization() {
        NodeRegistry registry = NodeRegistry.defaultRegistry();
        Node root = new Node("BenchScene");
        for (int i = 0; i < 400; i++) {
            Node node = new Node("Node" + i).setPosition(i, i * 0.25f, -i);
            node.setProperty("mesh", i % 2 == 0 ? "cube" : "sphere");
            node.setProperty("material", i % 3 == 0 ? "gold" : "cobalt_plastic");
            node.setProperty("health", 100 + i);
            root.addChild(node);
        }
        for (int i = 0; i < 5; i++) {
            String json = SceneSerializer.toJson(root, registry);
            SceneSerializer.fromJson(json, registry);
        }
        long start = System.nanoTime();
        int rounds = 10;
        int nodesOut = 0;
        for (int i = 0; i < rounds; i++) {
            String json = SceneSerializer.toJson(root, registry);
            Node loaded = SceneSerializer.fromJson(json, registry);
            nodesOut = loaded.getChildCount();
        }
        long elapsed = System.nanoTime() - start;
        operations[0] = (long) (rounds * 2) * 401; // node writes + reads
        if (nodesOut != 400) return "expected 400 children, got " + nodesOut;
        return verifyElapsed(elapsed);
    }

    private String pathfinding() {
        NavigationGrid grid = new NavigationGrid(64, 64);
        for (int y = 0; y < 64; y++) if (y < 30 || y > 36) grid.setBlocked(31, y, true);
        grid.setBlockedRect(10, 10, 8, 20);
        grid.setBlockedRect(45, 40, 10, 6);
        AStarPathfinder finder = new AStarPathfinder();
        GridPos start = new GridPos(2, 2), goal = new GridPos(60, 60);
        for (int i = 0; i < 10; i++) finder.findPath(grid, start, goal);
        long begin = System.nanoTime();
        int runs = 100;
        int length = 0;
        for (int i = 0; i < runs; i++) {
            List<GridPos> path = finder.findPath(grid, start, goal);
            length = path.size();
            if (path.isEmpty()) return "no path found";
        }
        long elapsed = System.nanoTime() - begin;
        operations[0] = runs;
        if (length < 50) return "suspiciously short path: " + length;
        return verifyElapsed(elapsed);
    }

    private String scripting() {
        String source = """
                func fib(n):
                    if n < 2:
                        return n
                    return fib(n - 1) + fib(n - 2)
                var total = 0
                for i in range(20):
                    total += fib(i % 10)
                return total
                """;
        for (int i = 0; i < 5; i++) new JbScript().execute(source);
        long begin = System.nanoTime();
        int runs = 30;
        for (int i = 0; i < runs; i++) new JbScript().execute(source);
        long elapsed = System.nanoTime() - begin;
        operations[0] = runs;
        if (((Number) new JbScript().execute("func add(a, b):\n    return a + b\nreturn add(2, 3)")).intValue() != 5) return "sanity script failed";
        return verifyElapsed(elapsed);
    }

    private String textures() {
        for (int i = 0; i < 3; i++) ProceduralTexture.generate("bench", 256, 256, ProceduralTexture.Pattern.MARBLE, 0xFF102030, 0xFFE0D0C0, i).toPng();
        long begin = System.nanoTime();
        int runs = 20;
        int totalBytes = 0;
        for (int i = 0; i < runs; i++) {
            ProceduralTexture.GeneratedTexture texture = ProceduralTexture.generate("bench", 256, 256, ProceduralTexture.Pattern.MARBLE, 0xFF102030, 0xFFE0D0C0, i);
            byte[] png = texture.toPng();
            totalBytes += png.length;
            if (png.length < 100 || png[0] != (byte) 0x89) return "invalid PNG";
        }
        long elapsed = System.nanoTime() - begin;
        operations[0] = runs;
        if (totalBytes == 0) return "no bytes produced";
        return verifyElapsed(elapsed);
    }

    private String networking() {
        ReplicationServer server = new ReplicationServer(60, 6f);
        int p1 = server.addPlayer("Alice", 0f, 0f);
        int p2 = server.addPlayer("Bob", 2f, 0f);
        for (int i = 0; i < 100; i++) server.addEntity(0, i * 0.5f, 1f, -i);
        ReplicationClient client1 = new ReplicationClient(p1, 6f, 0f, 0f);
        ReplicationClient client2 = new ReplicationClient(p2, 6f, 2f, 0f);
        for (int i = 0; i < 20; i++) warmTick(server, client1, client2, i);
        long begin = System.nanoTime();
        int ticks = 300;
        for (int i = 0; i < ticks; i++) warmTick(server, client1, client2, 20 + i);
        long elapsed = System.nanoTime() - begin;
        operations[0] = ticks;
        if (client1.entityCount() != 102 || client2.entityCount() != 102) return "unexpected entity count";
        if (client1.localPosition().x <= 0f) return "prediction did not move";
        if (server.violations(p1) != 0) return "unexpected anti-cheat violations";
        return verifyElapsed(elapsed);
    }

    private static void warmTick(ReplicationServer server, ReplicationClient client1, ReplicationClient client2, int sequence) {
        PlayerInput input = client1.predictInput(1f, 0f, sequence * 3f, 1f / 60f);
        server.enqueueInput(client1.localPlayerId(), input);
        server.tick();
        Snapshot s1 = server.buildSnapshotFor(client1.localPlayerId());
        byte[] encoded = Protocol.snapshot(s1);
        client1.applySnapshot(Protocol.decodeSnapshot(encoded));
        Snapshot s2 = server.buildSnapshotFor(client2.localPlayerId());
        client2.applySnapshot(Protocol.decodeSnapshot(Protocol.snapshot(s2)));
    }

    private String marketplace() {
        Database db = Database.inMemory("bench_" + UUID.randomUUID().toString().replace("-", ""));
        try {
            AuthService auth = new AuthService(db, new PasswordHasher(1000));
            EconomyService economy = new EconomyService(db);
            MarketplaceService market = new MarketplaceService(db, economy);
            ModerationService moderation = new ModerationService(db, market);
            int creatorId = (int) auth.register("bench_creator", "password123", "Creator").user().id();
            long[] buyers = new long[60];
            for (int i = 0; i < buyers.length; i++) buyers[i] = auth.register("bench_buyer_" + i, "password123", "Buyer " + i).user().id();
            long[] listings = new long[10];
            for (int i = 0; i < listings.length; i++) {
                MarketplaceService.Listing listing = market.createListing(creatorId, "Bench Item " + i, "A benchmark asset", "Weapons", "MODEL", 100, "bench,item");
                ModerationService.ModerationItem item = moderation.submitListing(listing.id(), creatorId);
                moderation.moderate(item.id(), creatorId, true, "bench");
                listings[i] = listing.id();
            }
            long begin = System.nanoTime();
            int purchases = 0;
            for (int b = 0; b < 50; b++) {
                for (int l = 0; l < 3; l++) {
                    market.purchase(listings[l], buyers[b]);
                    purchases++;
                }
            }
            long elapsed = System.nanoTime() - begin;
            operations[0] = purchases;
            if (economy.balance(creatorId) != 500 + purchases * 70) return "unexpected creator balance " + economy.balance(creatorId);
            if (economy.balance(buyers[0]) != 500 - 300) return "unexpected buyer balance " + economy.balance(buyers[0]);
            return verifyElapsed(elapsed);
        } finally {
            db.close();
        }
    }

    private String editor() {
        EditorModel model = new EditorModel(com.javablocks.core.scene.NodeRegistry.defaultRegistry(), null, "BenchScene");
        Node node = model.addMeshNode("BenchNode", "cube", "gold", 0, 0, 0);
        for (int i = 1; i <= 5; i++) {
            model.setPosition(node, i, i, i);
            model.undo();
        }
        long begin = System.nanoTime();
        int cycles = 200;
        for (int i = 0; i < cycles; i++) {
            model.setPosition(node, i + 1, 1, 2);
            model.setProperty(node, "material", i % 2 == 0 ? "cobalt_plastic" : "glass");
            model.undo();
            model.undo();
        }
        long elapsed = System.nanoTime() - begin;
        operations[0] = (long) cycles * 2; // executed commands
        if (model.findNodeByName("BenchNode") == null) return "node missing";
        if (node.getTransform().position.x != 0f) return "undo did not restore position: " + node.getTransform().position.x;
        return verifyElapsed(elapsed);
    }

    public String toMarkdown() {
        StringBuilder sb = new StringBuilder();
        sb.append("# JavaBlocks benchmark results\n\n");
        sb.append("Measured by `:benchmarks:run` (").append(System.getProperty("java.version")).append(", ")
                .append(Runtime.getRuntime().availableProcessors()).append(" CPU cores, ")
                .append(System.getProperty("os.name")).append(").\n\n");
        sb.append("| Area | Benchmark | Ops | Unit | Total ms | ops/sec | ns/op | Verified |\n");
        sb.append("|---|---|---:|---|---:|---:|---:|---|\n");
        for (BenchmarkResult r : results) {
            sb.append(String.format(Locale.ROOT, "| %s | %s | %d | %s | %.2f | %.0f | %.1f | %s |%n",
                    r.area(), r.name(), r.operations(), r.unit(), r.milliseconds(), r.operationsPerSecond(), r.nanosecondsPerOperation(), r.verified() ? "yes" : "NO"));
        }
        sb.append("\nNotes: timings are single-run wall-clock measurements in a shared 4-core virtual machine using the pure-Java/H2 path; ")
                .append("they are intended for regression tracking rather than absolute hardware comparisons. ")
                .append("The desktop PBR demo's FPS under software llvmpipe rendering is recorded separately in docs/VERIFICATION.md.\n");
        return sb.toString();
    }
}
