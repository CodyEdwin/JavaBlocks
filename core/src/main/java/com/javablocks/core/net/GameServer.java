package com.javablocks.core.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import com.javablocks.core.net.Protocol.ChatMessage;
import com.javablocks.core.net.Protocol.Packet;
import com.javablocks.core.net.Protocol.RpcRequest;
import com.javablocks.core.net.Protocol.RpcResponse;

/**
 * Runnable pure-Java dedicated game server. Accepts TCP clients, performs a hello/welcome handshake,
 * queues inputs for the authoritative tick loop, broadcasts per-client delta snapshots, relays
 * sanitized chat and dispatches RPC packets. Loopback-friendly with ephemeral port support for tests.
 */
public final class GameServer implements AutoCloseable {
    private static final class ClientConnection {
        final Socket socket;
        final DataInputStream in;
        final DataOutputStream out;
        final int playerId;
        final String name;
        final Object sendLock = new Object();
        final AtomicBoolean closed = new AtomicBoolean();

        ClientConnection(Socket socket, DataInputStream in, DataOutputStream out, int playerId, String name) {
            this.socket = socket;
            this.in = in;
            this.out = out;
            this.playerId = playerId;
            this.name = name;
        }

        void send(int type, byte[] payload) throws IOException {
            synchronized (sendLock) {
                Protocol.writePacket(out, type, payload);
            }
        }

        void closeQuietly() {
            if (closed.compareAndSet(false, true)) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private final int tickRate;
    private final float moveSpeed;
    private final String defaultZone;
    private final ReplicationServer replication;
    private final CopyOnWriteArrayList<ClientConnection> connections = new CopyOnWriteArrayList<>();
    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private Thread tickThread;
    private int boundPort = -1;

    public GameServer(int tickRate, float moveSpeed, String defaultZone) {
        this.tickRate = tickRate;
        this.moveSpeed = moveSpeed;
        this.defaultZone = defaultZone == null || defaultZone.isBlank() ? "lobby" : defaultZone;
        this.replication = new ReplicationServer(tickRate, moveSpeed);
    }

    public GameServer() {
        this(30, 6f, "lobby");
    }

    public synchronized void start(int port) throws IOException {
        if (running) throw new IllegalStateException("server already running");
        ServerSocket socket = new ServerSocket();
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress(port));
        this.serverSocket = socket;
        this.boundPort = socket.getLocalPort();
        this.running = true;
        acceptThread = Thread.ofPlatform().daemon(true).name("javablocks-accept").start(this::acceptLoop);
        tickThread = Thread.ofPlatform().daemon(true).name("javablocks-tick").start(this::tickLoop);
    }

    public int port() {
        return boundPort;
    }

    public int tickRate() {
        return tickRate;
    }

    public float moveSpeed() {
        return moveSpeed;
    }

    public ReplicationServer replication() {
        return replication;
    }

    public int clientCount() {
        return connections.size();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                Thread.ofPlatform().daemon(true).name("javablocks-client").start(() -> handleSocket(socket));
            } catch (IOException e) {
                if (running) {
                    // Accept failures on a live server are usually transient (fd exhaustion); keep serving.
                }
            }
        }
    }

    private void handleSocket(Socket socket) {
        ClientConnection connection = null;
        try {
            socket.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            Packet helloPacket = Protocol.readPacket(in);
            if (helloPacket == null || helloPacket.type() != Protocol.C2S_HELLO) {
                socket.close();
                return;
            }
            String name = ChatSanitizer.sanitizeName(Protocol.decodeHello(helloPacket.payload()).name());
            int playerId = replication.addPlayer(name, 0f, 0f);
            connection = new ClientConnection(socket, in, out, playerId, name);
            connection.send(Protocol.S2C_WELCOME, Protocol.welcome(new Protocol.Welcome(playerId, defaultZone,
                    tickRate, moveSpeed, 0f, 0f)));
            connections.add(connection);
            while (running) {
                Packet packet = Protocol.readPacket(in);
                if (packet == null) break;
                switch (packet.type()) {
                    case Protocol.C2S_INPUT -> replication.enqueueInput(connection.playerId, Protocol.decodeInput(packet.payload()));
                    case Protocol.C2S_RPC -> {
                        RpcRequest request = Protocol.decodeRpcRequest(packet.payload());
                        String result = replication.invokeRpc(connection.playerId, request.method(), request.args());
                        boolean success = !result.startsWith("error:");
                        connection.send(Protocol.S2C_RPC, Protocol.rpcResponse(new RpcResponse(request.callId(), success, result)));
                    }
                    case Protocol.C2S_CHAT -> {
                        String text = ChatSanitizer.sanitizeMessage(Protocol.decodeChatText(packet.payload()));
                        if (!text.isEmpty()) broadcastChat(connection.name, text);
                    }
                    case Protocol.C2S_PING -> connection.send(Protocol.S2C_PONG, packet.payload());
                    default -> {
                        // Forward-compatible: unknown packet types are ignored.
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Malformed frames, disconnects and shutdown all converge on connection cleanup below.
        } finally {
            if (connection != null) {
                connections.remove(connection);
                replication.removeClient(connection.playerId);
                connection.closeQuietly();
            } else {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void tickLoop() {
        long period = 1_000_000_000L / tickRate;
        long next = System.nanoTime();
        while (running) {
            try {
                replication.tick();
                for (ClientConnection connection : connections) {
                    try {
                        Snapshot snapshot = replication.buildSnapshotFor(connection.playerId);
                        connection.send(Protocol.S2C_SNAPSHOT, Protocol.snapshot(snapshot));
                    } catch (IOException e) {
                        connection.closeQuietly();
                    } catch (IllegalArgumentException ignored) {
                        // Client disconnected between iteration and snapshot build.
                    }
                }
            } catch (RuntimeException ignored) {
                // A tick must never kill the dedicated server loop.
            }
            next += period;
            long waitNanos = next - System.nanoTime();
            if (waitNanos > 0L) {
                LockSupport.parkNanos(waitNanos);
            } else {
                next = System.nanoTime();
            }
        }
    }

    private void broadcastChat(String sender, String text) {
        byte[] payload = Protocol.chatMessage(new ChatMessage(sender, text));
        for (ClientConnection connection : connections) {
            try {
                connection.send(Protocol.S2C_CHAT, payload);
            } catch (IOException e) {
                connection.closeQuietly();
            }
        }
    }

    public synchronized void stop() {
        if (!running && serverSocket == null) return;
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        for (ClientConnection connection : connections) {
            connection.closeQuietly();
            replication.removeClient(connection.playerId);
        }
        connections.clear();
        if (tickThread != null) tickThread.interrupt();
        if (acceptThread != null) acceptThread.interrupt();
        joinQuietly(tickThread);
        joinQuietly(acceptThread);
        tickThread = null;
        acceptThread = null;
    }

    private static void joinQuietly(Thread thread) {
        if (thread == null || thread == Thread.currentThread()) return;
        try {
            thread.join(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        stop();
    }
}
