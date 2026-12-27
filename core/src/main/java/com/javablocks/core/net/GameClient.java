package com.javablocks.core.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.javablocks.core.math.Vec3;
import com.javablocks.core.net.Protocol.ChatMessage;
import com.javablocks.core.net.Protocol.Packet;
import com.javablocks.core.net.Protocol.RpcRequest;
import com.javablocks.core.net.Protocol.RpcResponse;
import com.javablocks.core.net.Protocol.Welcome;
import com.javablocks.core.signal.Signal;

/**
 * TCP game client with prediction, reconciliation, delta snapshot application, RPC futures and chat
 * signals. Network I/O runs on a daemon reader thread; public methods are safe from the game thread.
 */
public final class GameClient implements AutoCloseable {
    private final String host;
    private final int port;
    private final String playerName;
    private final Object sendLock = new Object();
    private final AtomicInteger nextRpcCallId = new AtomicInteger(1);
    private final ConcurrentHashMap<Integer, CompletableFuture<String>> pendingRpcs = new ConcurrentHashMap<>();
    private final List<ChatMessage> chatHistory = new CopyOnWriteArrayList<>();
    private final Signal<ChatMessage> chatReceived = new Signal<>();
    private final Signal<Snapshot> snapshotReceived = new Signal<>();

    private volatile boolean running;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private Thread readerThread;
    private ReplicationClient replication;
    private int playerId = -1;
    private String zone;
    private float tickRate;
    private float moveSpeed;
    private volatile Snapshot lastSnapshot;

    public GameClient(String host, int port, String playerName) {
        if (host == null || host.isBlank()) throw new IllegalArgumentException("host required");
        if (port < 1 || port > 65535) throw new IllegalArgumentException("port out of range");
        this.host = host;
        this.port = port;
        this.playerName = playerName == null ? "Player" : playerName;
    }

    /** Connects, performs the blocking hello/welcome handshake and starts the reader thread. */
    public void connect() throws IOException {
        if (running) throw new IllegalStateException("already connected");
        Socket newSocket = new Socket();
        try {
            newSocket.connect(new InetSocketAddress(host, port), 5000);
            newSocket.setTcpNoDelay(true);
            newSocket.setSoTimeout(5000);
            DataInputStream newIn = new DataInputStream(new BufferedInputStream(newSocket.getInputStream()));
            DataOutputStream newOut = new DataOutputStream(new BufferedOutputStream(newSocket.getOutputStream()));
            Protocol.writePacket(newOut, Protocol.C2S_HELLO, Protocol.hello(playerName));
            Packet welcomePacket = Protocol.readPacket(newIn);
            if (welcomePacket == null || welcomePacket.type() != Protocol.S2C_WELCOME) {
                throw new IOException("Server did not send a welcome packet");
            }
            Welcome welcome = Protocol.decodeWelcome(welcomePacket.payload());
            this.playerId = welcome.playerId();
            this.zone = welcome.zone();
            this.tickRate = welcome.tickRate();
            this.moveSpeed = welcome.moveSpeed();
            this.replication = new ReplicationClient(playerId, moveSpeed, welcome.spawnX(), welcome.spawnZ());
            this.socket = newSocket;
            this.in = newIn;
            this.out = newOut;
            newSocket.setSoTimeout(0);
            running = true;
            readerThread = Thread.ofPlatform().daemon(true).name("javablocks-client-reader").start(this::readLoop);
        } catch (IOException | RuntimeException e) {
            try {
                newSocket.close();
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    private void readLoop() {
        try {
            while (running) {
                Packet packet = Protocol.readPacket(in);
                if (packet == null) break;
                switch (packet.type()) {
                    case Protocol.S2C_SNAPSHOT -> {
                        Snapshot snapshot = Protocol.decodeSnapshot(packet.payload());
                        synchronized (replication) {
                            replication.applySnapshot(snapshot);
                        }
                        lastSnapshot = snapshot;
                        snapshotReceived.emit(snapshot);
                    }
                    case Protocol.S2C_RPC -> {
                        RpcResponse response = Protocol.decodeRpcResponse(packet.payload());
                        CompletableFuture<String> future = pendingRpcs.remove(response.callId());
                        if (future != null) {
                            if (response.success()) future.complete(response.result());
                            else future.completeExceptionally(new IOException(response.result()));
                        }
                    }
                    case Protocol.S2C_CHAT -> {
                        ChatMessage message = Protocol.decodeChatMessage(packet.payload());
                        chatHistory.add(message);
                        chatReceived.emit(message);
                    }
                    case Protocol.S2C_ERROR -> {
                        // Server-side error notifications are informational; connection close follows if fatal.
                    }
                    default -> {
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Connection closed or protocol error: cleanup below.
        } finally {
            closeInternal();
        }
    }

    private void writePacket(int type, byte[] payload) throws IOException {
        synchronized (sendLock) {
            if (!running || out == null) throw new IOException("client is not connected");
            Protocol.writePacket(out, type, payload);
        }
    }

    /** Predicts movement locally, sends the input packet and returns the sequenced input. */
    public PlayerInput sendInput(float moveX, float moveZ, float yaw, float dt) throws IOException {
        PlayerInput input = replication.predictInput(moveX, moveZ, yaw, dt);
        writePacket(Protocol.C2S_INPUT, Protocol.input(input));
        return input;
    }

    public CompletableFuture<String> callRpc(String method, String args) {
        int callId = nextRpcCallId.getAndIncrement();
        CompletableFuture<String> future = new CompletableFuture<>();
        pendingRpcs.put(callId, future);
        try {
            writePacket(Protocol.C2S_RPC, Protocol.rpcRequest(new RpcRequest(callId, method, args == null ? "" : args)));
        } catch (IOException e) {
            pendingRpcs.remove(callId);
            future.completeExceptionally(e);
        }
        return future;
    }

    public String callRpcBlocking(String method, String args, long timeoutMs) throws Exception {
        return callRpc(method, args).get(timeoutMs, TimeUnit.MILLISECONDS);
    }

    public void sendChat(String text) throws IOException {
        writePacket(Protocol.C2S_CHAT, Protocol.chat(text == null ? "" : text));
    }

    public int playerId() {
        return playerId;
    }

    public String zone() {
        return zone;
    }

    public float tickRate() {
        return tickRate;
    }

    public float moveSpeed() {
        return moveSpeed;
    }

    public boolean isConnected() {
        return running && socket != null && socket.isConnected() && !socket.isClosed();
    }

    public ReplicationClient replication() {
        return replication;
    }

    public Vec3 localPosition() {
        return replication.localPosition();
    }

    public Vec3 authoritativePosition() {
        return replication.authoritativePosition();
    }

    public NetworkEntity entity(int id) {
        return replication.entity(id);
    }

    public int entityCount() {
        return replication.entityCount();
    }

    public Snapshot lastSnapshot() {
        return lastSnapshot;
    }

    public List<ChatMessage> chatHistory() {
        return List.copyOf(chatHistory);
    }

    public Signal<ChatMessage> chatReceived() {
        return chatReceived;
    }

    public Signal<Snapshot> snapshotReceived() {
        return snapshotReceived;
    }

    private void closeInternal() {
        if (!running && out == null) {
            failPendingRpcs(new IOException("connection closed"));
            return;
        }
        running = false;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
        failPendingRpcs(new IOException("connection closed"));
    }

    private void failPendingRpcs(IOException error) {
        for (Integer id : pendingRpcs.keySet()) {
            CompletableFuture<String> future = pendingRpcs.remove(id);
            if (future != null) future.completeExceptionally(error);
        }
    }

    @Override
    public void close() {
        closeInternal();
        Thread reader = readerThread;
        if (reader != null && reader != Thread.currentThread()) {
            try {
                reader.join(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        readerThread = null;
    }
}
