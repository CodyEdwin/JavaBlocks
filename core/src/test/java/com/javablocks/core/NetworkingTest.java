package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.net.GameClient;
import com.javablocks.core.net.GameServer;
import com.javablocks.core.net.MatchmakingQueue;
import com.javablocks.core.net.NetworkEntity;
import com.javablocks.core.net.PlayerInput;
import com.javablocks.core.net.Protocol;
import com.javablocks.core.net.ReplicationClient;
import com.javablocks.core.net.ReplicationServer;
import com.javablocks.core.net.Snapshot;
import com.javablocks.core.net.ZoneStreamService;

class NetworkingTest {

    @Test
    void protocolFramesAndPayloadRoundTrips() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Protocol.writePacket(bytes, Protocol.C2S_HELLO, Protocol.hello("Explorer_1"));
        Protocol.writePacket(bytes, Protocol.C2S_PING, Protocol.ping(123456789L));
        ByteArrayInputStream input = new ByteArrayInputStream(bytes.toByteArray());
        Protocol.Packet hello = Protocol.readPacket(input);
        assertEquals(Protocol.C2S_HELLO, hello.type());
        assertEquals("Explorer_1", Protocol.decodeHello(hello.payload()).name());
        Protocol.Packet ping = Protocol.readPacket(input);
        assertEquals(Protocol.C2S_PING, ping.type());
        assertEquals(123456789L, Protocol.decodePing(ping.payload()));
        assertEquals(null, Protocol.readPacket(input));

        PlayerInput playerInput = new PlayerInput(7, 0.5f, -0.5f, 45f, 0.016f, 1f, 0f, 2f);
        assertEquals(playerInput, Protocol.decodeInput(Protocol.input(playerInput)));
        Protocol.Welcome welcome = new Protocol.Welcome(3, "lobby", 60f, 6f, 1f, 2f);
        assertEquals(welcome, Protocol.decodeWelcome(Protocol.welcome(welcome)));
        Protocol.RpcRequest rpc = new Protocol.RpcRequest(9, "echo", "a,b");
        assertEquals(rpc, Protocol.decodeRpcRequest(Protocol.rpcRequest(rpc)));
        Protocol.RpcResponse response = new Protocol.RpcResponse(9, true, "ok");
        assertEquals(response, Protocol.decodeRpcResponse(Protocol.rpcResponse(response)));
        Protocol.ChatMessage chat = new Protocol.ChatMessage("A", "hi");
        assertEquals(chat, Protocol.decodeChatMessage(Protocol.chatMessage(chat)));
        assertEquals("hi", Protocol.decodeChatText(Protocol.chat("hi")));

        Array<com.javablocks.core.net.EntityState> changed = new Array<>();
        changed.add(new com.javablocks.core.net.EntityState(1, 2, 3f, 4f, 5f, 6f, 7f, 8f, 9f));
        IntArray removed = new IntArray(new int[]{4, 5});
        Snapshot snapshot = new Snapshot(11, 2, changed, removed);
        Snapshot decoded = Protocol.decodeSnapshot(Protocol.snapshot(snapshot));
        assertEquals(11, decoded.tick);
        assertEquals(2, decoded.ackedInputSeq);
        assertEquals(changed.get(0), decoded.changed.get(0));
        assertEquals(4, decoded.removed.get(0));
        assertEquals(5, decoded.removed.get(1));

        assertThrows(IOException.class, () -> Protocol.readPacket(new ByteArrayInputStream(new byte[]{-1, -1, -1, -1, 1})));
    }

    @Test
    void deltaSnapshotsAntiCheatAndRemoval() {
        ReplicationServer server = new ReplicationServer(30, 6f);
        int alice = server.addPlayer("Alice", 0f, 0f);
        int aliceEntity = server.playerEntityId(alice);
        int crate = server.addEntity(0, 10f, 1f, 10f);
        assertEquals(2, server.entityCount());

        Snapshot first = server.buildSnapshotFor(alice);
        assertEquals(2, first.changed.size, "first snapshot must contain full baseline");
        assertEquals(0, first.tick);
        server.tick();
        Snapshot quiet = server.buildSnapshotFor(alice);
        assertEquals(0, quiet.changed.size, "unchanged world produces an empty delta");
        assertEquals(0, quiet.removed.size);
        assertFalse(quiet.containsEntity(crate));

        float dt = 1f / 30f;
        float step = 6f * dt;
        server.enqueueInput(alice, new PlayerInput(1, 1f, 0f, 15f, dt, step, 0f, 0f));
        server.tick();
        Snapshot moved = server.buildSnapshotFor(alice);
        assertEquals(1, moved.changed.size, "only the moved player entity is sent");
        assertTrue(moved.containsEntity(aliceEntity));
        assertEquals(1, moved.ackedInputSeq);
        assertEquals(step, server.entity(aliceEntity).position().x, 1.0e-5f);
        assertEquals(step / dt, server.entity(aliceEntity).velocity().x, 1.0e-4f);
        assertEquals(15f, server.entity(aliceEntity).yaw(), 1.0e-5f);
        assertEquals(0, server.violations(alice));
        assertFalse(server.isFlagged(alice));

        // Acked snapshot built again with no changes stays empty.
        Snapshot repeat = server.buildSnapshotFor(alice);
        assertEquals(0, repeat.changed.size);
        assertEquals(0, repeat.removed.size);

        // Removing an entity is replicated as a removal id.
        assertTrue(server.removeEntity(crate));
        Snapshot removed = server.buildSnapshotFor(alice);
        assertEquals(0, removed.changed.size);
        assertEquals(1, removed.removed.size);
        assertEquals(crate, removed.removed.get(0));

        // Speed hack: claiming a far position with normal input is flagged by the authority.
        float currentX = server.entity(aliceEntity).position().x;
        server.enqueueInput(alice, new PlayerInput(2, 1f, 0f, 0f, dt, currentX + 40f, 0f, 0f));
        server.tick();
        assertEquals(1, server.violations(alice));
        assertEquals(currentX + step, server.entity(aliceEntity).position().x, 1.0e-5f, "server ignores the forged claim");
        // Oversized movement and delta-time are clamped and counted.
        float nowX = server.entity(aliceEntity).position().x;
        server.enqueueInput(alice, new PlayerInput(3, 50f, 0f, 0f, 5f, nowX + step, 0f, 0f));
        server.enqueueInput(alice, new PlayerInput(4, 1f, 0f, 0f, dt, 10000f, 0f, 0f));
        server.enqueueInput(alice, new PlayerInput(5, 1f, 0f, 0f, dt, 10000f, 0f, 0f));
        server.tick();
        assertTrue(server.violations(alice) >= 4);
        assertTrue(server.isFlagged(alice));
        assertEquals(nowX + step + 6f * 0.1f + step, server.entity(aliceEntity).position().x, 1.0e-3f);

        assertEquals(1, server.playerCount());
        server.removeClient(alice);
        assertEquals(0, server.entityCount());
        assertThrows(IllegalArgumentException.class, () -> server.buildSnapshotFor(alice));
    }

    @Test
    void clientPredictionReconcilesAndReplaysPendingInputs() {
        ReplicationServer server = new ReplicationServer(30, 6f);
        int playerId = server.addPlayer("Runner", 0f, 0f);
        int entityId = server.playerEntityId(playerId);
        ReplicationClient client = new ReplicationClient(playerId, 6f, 0f, 0f);
        float dt = 1f / 30f;
        float step = 6f * dt;

        PlayerInput first = client.predictInput(1f, 0f, 0f, dt);
        PlayerInput second = client.predictInput(0f, 1f, 0f, dt);
        assertEquals(1, first.sequence());
        assertEquals(2, second.sequence());
        assertEquals(2, client.pendingInputCount());
        assertEquals(step, client.localPosition().x, 1.0e-5f);
        assertEquals(step, client.localPosition().z, 1.0e-5f);

        // Server has only received the first input: ack=1, second input is replayed locally.
        server.enqueueInput(playerId, first);
        server.tick();
        Snapshot snap1 = server.buildSnapshotFor(playerId);
        assertEquals(1, snap1.ackedInputSeq);
        client.applySnapshot(snap1);
        assertEquals(1, client.lastAckedSequence());
        assertEquals(1, client.pendingInputCount());
        assertEquals(step, client.authoritativePosition().x, 1.0e-5f);
        assertEquals(0f, client.authoritativePosition().z, 1.0e-5f);
        assertEquals(step, client.localPosition().x, 1.0e-5f);
        assertEquals(step, client.localPosition().z, 1.0e-5f);
        assertEquals(0f, client.lastPredictionError(), 1.0e-5f);
        assertEquals(1, client.entityCount(), "only the local player entity exists in the world so far");

        // Second input processed: everything acknowledged, zero pending and no correction.
        server.enqueueInput(playerId, second);
        server.tick();
        Snapshot snap2 = server.buildSnapshotFor(playerId);
        client.applySnapshot(snap2);
        assertEquals(2, client.lastAckedSequence());
        assertEquals(0, client.pendingInputCount());
        assertEquals(step, client.authoritativePosition().x, 1.0e-5f);
        assertEquals(step, client.authoritativePosition().z, 1.0e-5f);
        assertEquals(0f, client.lastPredictionError(), 1.0e-5f);
        assertTrue(client.hasAuthoritativeState());

        // Simulate server disagreement (rubber-band): authoritative position jumps, pending unacked input replays from it.
        PlayerInput third = client.predictInput(1f, 0f, 0f, dt);
        assertEquals(3, third.sequence());
        Array<com.javablocks.core.net.EntityState> changed = new Array<>();
        changed.add(new com.javablocks.core.net.EntityState(entityId, playerId, 5f, 0f, 0f, 0f, 0f, 0f, 0f));
        Snapshot correction = new Snapshot(99, 2, changed, new IntArray());
        client.applySnapshot(correction);
        assertEquals(5f + step, client.localPosition().x, 1.0e-5f, "unacked input replays on top of authoritative state");
        assertEquals(1, client.pendingInputCount());
        assertEquals(1, client.hardCorrections());
        assertTrue(client.lastPredictionError() > 3f);
        assertEquals(3, client.snapshotsApplied());
        assertTrue(client.maxPredictionError() >= client.lastPredictionError());

        // New entity replication via snapshot, and removal.
        Array<com.javablocks.core.net.EntityState> extra = new Array<>();
        extra.add(new com.javablocks.core.net.EntityState(entityId, playerId, 5f + step, 0f, 0f, 0f, 0f, 0f, 0f));
        extra.add(new com.javablocks.core.net.EntityState(55, 0, 9f, 0f, 9f, 0f, 0f, 0f, 0f));
        client.applySnapshot(new Snapshot(100, 3, extra, new IntArray()));
        assertEquals(0, client.pendingInputCount(), "third input was acknowledged by ack=3");
        assertEquals(2, client.entityCount());
        assertNotNull(client.entity(55));
        assertEquals(9f, client.entity(55).position().x, 1.0e-5f);

        Array<com.javablocks.core.net.EntityState> empty = new Array<>();
        client.applySnapshot(new Snapshot(101, 3, empty, new IntArray(new int[]{55})));
        assertEquals(1, client.entityCount());
        assertEquals(null, client.entity(55));
    }

    @Test
    void tcpLoopbackSessionReplicationRpcChatAndMovement() throws Exception {
        GameServer server = new GameServer(60, 6f, "lobby");
        server.replication().registerRpc("echo", (playerId, args) -> "echo:" + args + ":" + server.replication().playerName(playerId));
        server.start(0);
        int port = server.port();
        assertTrue(port > 0);
        try (GameClient alice = new GameClient("127.0.0.1", port, "Alice");
             GameClient bob = new GameClient("127.0.0.1", port, "B*o*b!")) {
            alice.connect();
            bob.connect();
            assertTrue(alice.playerId() > 0);
            assertTrue(bob.playerId() > alice.playerId());
            assertEquals("lobby", alice.zone());
            assertEquals(60f, alice.tickRate(), 1.0e-5f);
            assertEquals(6f, alice.moveSpeed(), 1.0e-5f);

            waitUntil(() -> alice.entityCount() >= 2 && bob.entityCount() >= 2, 4000, "both clients receive both players");
            assertEquals("Bob", server.replication().playerName(bob.playerId()), "names are sanitized on the server");
            assertEquals("pong", alice.callRpcBlocking("ping", "", 2000));
            assertEquals("echo:hello:Alice", alice.callRpcBlocking("echo", "hello", 2000));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> bob.callRpcBlocking("nope", "", 2000));

            alice.sendChat("hello damn world\nsecond line");
            waitUntil(() -> bob.chatHistory().stream().anyMatch(m -> m.sender().equals("Alice")
                    && m.text().equals("hello d*** world second line")), 3000, "sanitized chat relayed to peers");
            assertTrue(alice.chatHistory().stream().anyMatch(m -> m.text().contains("d***")));

            float dt = 1f / 60f;
            Vec3 predictedStart = alice.localPosition();
            PlayerInput input = alice.sendInput(1f, 0f, 90f, dt);
            assertEquals(1, input.sequence());
            float expectedStep = 6f * dt;
            assertEquals(predictedStart.x + expectedStep, alice.localPosition().x, 1.0e-4f, "prediction applies immediately");
            waitUntil(() -> alice.replication().lastAckedSequence() >= 1
                    && alice.authoritativePosition().x > 0.05f
                    && findEntityByOwner(bob, alice.playerId()) != null
                    && findEntityByOwner(bob, alice.playerId()).position().x > 0.05f,
                    4000, "input acked and replicated to the other client");
            assertEquals(expectedStep, alice.authoritativePosition().x, 1.0e-3f);
            assertEquals(expectedStep, alice.localPosition().x, 1.0e-3f);
            assertTrue(alice.replication().lastPredictionError() < 0.05f);
            NetworkEntity onBob = findEntityByOwner(bob, alice.playerId());
            assertNotNull(onBob);
            assertEquals(90f, onBob.yaw(), 1.0e-3f);
            assertTrue(Math.abs(onBob.position().x - expectedStep) < 0.05f);
            assertEquals(0, server.replication().violations(alice.playerId()));

            // Chat signal fires on the receiving client.
            List<String> received = new java.util.concurrent.CopyOnWriteArrayList<>();
            bob.chatReceived().connect(m -> received.add(m.sender() + ":" + m.text()));
            bob.sendChat("GG WP");
            waitUntil(() -> !received.isEmpty(), 3000, "chat signal delivered");
            assertEquals("Bob:GG WP", received.get(0));
        } finally {
            server.stop();
        }
        assertFalse(server.replication().playerCount() > 0, "clients are removed on disconnect");
        assertThrows(IOException.class, () -> {
            try (GameClient late = new GameClient("127.0.0.1", port, "Late")) {
                late.connect();
            }
        });
    }

    private static NetworkEntity findEntityByOwner(GameClient client, int ownerId) {
        for (NetworkEntity entity : client.replication().entities()) {
            if (entity.ownerId() == ownerId) return entity;
        }
        return null;
    }

    private static void waitUntil(BooleanSupplier condition, long timeoutMs, String message) throws InterruptedException {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(10);
        }
        if (!condition.getAsBoolean()) fail("Timed out waiting for: " + message);
    }

    @Test
    void matchmakingBalancesTeamsAndExpandsSkillOverTime() {
        MatchmakingQueue queue = new MatchmakingQueue(2, 30f, 20f, 250f);
        queue.enqueue(1, "A", 1000f, "eu", 100);
        queue.enqueue(2, "B", 1010f, "eu", 100);
        queue.enqueue(3, "C", 1020f, "eu", 100);
        queue.enqueue(4, "D", 1030f, "eu", 100);
        queue.enqueue(5, "E", 1050f, "na", 100);
        assertEquals(5, queue.size());
        assertThrows(IllegalArgumentException.class, () -> queue.enqueue(1, "A", 1000f, "eu", 100));
        List<MatchmakingQueue.Match> matches = queue.findMatches(100);
        assertEquals(1, matches.size());
        MatchmakingQueue.Match match = matches.get(0);
        assertEquals("eu", match.region());
        assertEquals(List.of(1, 3), match.teamA());
        assertEquals(List.of(2, 4), match.teamB());
        assertEquals(1015f, match.averageSkill(), 1.0e-4f);
        assertEquals(1, match.id());
        assertEquals(1, queue.size());
        assertTrue(queue.contains(5));
        assertTrue(queue.cancel(5));
        assertFalse(queue.cancel(5));
        assertTrue(queue.findMatches(200).isEmpty());

        MatchmakingQueue patient = new MatchmakingQueue(2, 30f, 20f, 250f);
        patient.enqueue(10, "A", 1000f, "eu", 0);
        patient.enqueue(11, "B", 1050f, "eu", 0);
        patient.enqueue(12, "C", 1120f, "eu", 0);
        patient.enqueue(13, "D", 1200f, "eu", 0);
        assertTrue(patient.findMatches(0).isEmpty());
        assertTrue(patient.findMatches(4).isEmpty(), "allowed gap at 4s is 110, spread is 200");
        List<MatchmakingQueue.Match> delayed = patient.findMatches(10);
        assertEquals(1, delayed.size());
        assertEquals(0, patient.size());
        assertEquals(4, delayed.get(0).teamA().size() + delayed.get(0).teamB().size());
        assertTrue(delayed.get(0).averageSkill() > 1090f);

        assertThrows(IllegalArgumentException.class, () -> new MatchmakingQueue(0, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> patient.enqueue(20, "X", Float.NaN, "eu", 0));
        assertThrows(IllegalArgumentException.class, () -> patient.enqueue(20, "X", 1000f, " ", 0));
    }

    @Test
    void zoneStreamingLoadsAndUnloadsDiffsWithHysteresis() {
        ZoneStreamService stream = new ZoneStreamService();
        stream.register(new ZoneStreamService.Zone("harbor", 0f, 0f, 10f, List.of("harbor.glb", "shared.sky")));
        stream.register(new ZoneStreamService.Zone("market", 16f, 0f, 10f, List.of("market.glb", "shared.sky", "stalls.glb")));
        assertEquals(2, stream.zoneCount());
        assertNotNull(stream.zone("harbor"));

        ZoneStreamService.Transition enter = stream.update(1, 0f, 0f);
        assertTrue(enter.changed());
        assertEquals(null, enter.fromZoneId());
        assertEquals("harbor", enter.toZoneId());
        assertEquals(List.of("harbor.glb", "shared.sky"), enter.assetsToLoad());
        assertEquals(List.of(), enter.assetsToUnload());
        assertEquals("harbor", stream.currentZone(1));
        assertEquals(List.of("harbor.glb", "shared.sky"), stream.loadedAssets(1));

        ZoneStreamService.Transition stay = stream.update(1, 6f, 0f);
        assertFalse(stay.changed());
        assertEquals("harbor", stay.toZoneId());
        assertEquals(List.of(), stay.assetsToLoad());

        // At x=12 both circles overlap, but hysteresis keeps us in harbor until x>11.5.
        ZoneStreamService.Transition boundary = stream.update(1, 11.6f, 0f);
        assertTrue(boundary.changed());
        assertEquals("harbor", boundary.fromZoneId());
        assertEquals("market", boundary.toZoneId());
        assertEquals(List.of("market.glb", "stalls.glb"), boundary.assetsToLoad());
        assertEquals(List.of("harbor.glb"), boundary.assetsToUnload(), "shared sky asset stays loaded");
        assertEquals(List.of("market.glb", "shared.sky", "stalls.glb"), stream.loadedAssets(1));

        ZoneStreamService.Transition outside = stream.update(1, 100f, 100f);
        assertTrue(outside.changed());
        assertEquals(null, outside.toZoneId());
        assertEquals(List.of(), outside.assetsToLoad());
        assertEquals(List.of("market.glb", "shared.sky", "stalls.glb"), outside.assetsToUnload());
        assertEquals(List.of(), stream.loadedAssets(1));
        assertEquals(null, stream.currentZone(1));

        ZoneStreamService.Transition reenter = stream.update(1, 6f, 0f);
        assertEquals("harbor", reenter.toZoneId());
        assertEquals(List.of("harbor.glb", "shared.sky"), reenter.assetsToLoad());

        ZoneStreamService.Transition secondPlayer = stream.update(2, 16f, 0f);
        assertEquals("market", secondPlayer.toZoneId());
        stream.removePlayer(2);
        assertEquals(null, stream.currentZone(2));
        assertEquals(List.of(), stream.loadedAssets(99));
        assertThrows(IllegalArgumentException.class, () -> stream.setHysteresis(0.5f));
        assertThrows(IllegalArgumentException.class, () -> stream.update(1, Float.NaN, 0f));
        assertThrows(IllegalArgumentException.class, () -> new ZoneStreamService.Zone("", 0, 0, 1, List.of()));
    }
}
