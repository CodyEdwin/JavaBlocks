package com.javablocks.core.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;

/**
 * Pure-Java binary wire protocol for JavaBlocks multiplayer. Frames are length-prefixed and carry a
 * one-byte packet type. No external serialization runtime is required.
 */
public final class Protocol {
    public static final int MAX_PACKET_BYTES = 1_048_576;

    public static final int C2S_HELLO = 1;
    public static final int S2C_WELCOME = 2;
    public static final int C2S_INPUT = 3;
    public static final int S2C_SNAPSHOT = 4;
    public static final int C2S_RPC = 5;
    public static final int S2C_RPC = 6;
    public static final int C2S_CHAT = 7;
    public static final int S2C_CHAT = 8;
    public static final int S2C_ERROR = 9;
    public static final int C2S_PING = 10;
    public static final int S2C_PONG = 11;

    public record Packet(int type, byte[] payload) {
    }

    public record Hello(String name) {
    }

    public record Welcome(int playerId, String zone, float tickRate, float moveSpeed, float spawnX, float spawnZ) {
    }

    public record RpcRequest(int callId, String method, String args) {
    }

    public record RpcResponse(int callId, boolean success, String result) {
    }

    public record ChatMessage(String sender, String text) {
    }

    private Protocol() {
    }

    public static void writePacket(OutputStream out, int type, byte[] payload) throws IOException {
        if (payload.length > MAX_PACKET_BYTES) throw new IOException("packet too large: " + payload.length);
        DataOutputStream data = new DataOutputStream(out);
        data.writeInt(payload.length);
        data.writeByte(type);
        data.write(payload);
        data.flush();
    }

    /** Reads one framed packet, or returns null on a clean end-of-stream. */
    public static Packet readPacket(InputStream in) throws IOException {
        DataInputStream data = new DataInputStream(in);
        int length;
        try {
            length = data.readInt();
        } catch (EOFException eof) {
            return null;
        }
        if (length < 0 || length > MAX_PACKET_BYTES) throw new IOException("invalid packet length: " + length);
        int type = data.readUnsignedByte();
        byte[] payload = new byte[length];
        data.readFully(payload);
        return new Packet(type, payload);
    }

    public static byte[] hello(String name) {
        return withData(out -> out.writeUTF(name));
    }

    public static Hello decodeHello(byte[] payload) {
        return readData(payload, in -> new Hello(in.readUTF()));
    }

    public static byte[] welcome(Welcome welcome) {
        return withData(out -> {
            out.writeInt(welcome.playerId());
            out.writeUTF(welcome.zone());
            out.writeFloat(welcome.tickRate());
            out.writeFloat(welcome.moveSpeed());
            out.writeFloat(welcome.spawnX());
            out.writeFloat(welcome.spawnZ());
        });
    }

    public static Welcome decodeWelcome(byte[] payload) {
        return readData(payload, in -> new Welcome(in.readInt(), in.readUTF(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat()));
    }

    public static byte[] input(PlayerInput input) {
        return withData(out -> {
            out.writeInt(input.sequence());
            out.writeFloat(input.moveX());
            out.writeFloat(input.moveZ());
            out.writeFloat(input.yaw());
            out.writeFloat(input.dt());
            out.writeFloat(input.claimedX());
            out.writeFloat(input.claimedY());
            out.writeFloat(input.claimedZ());
        });
    }

    public static PlayerInput decodeInput(byte[] payload) {
        return readData(payload, in -> new PlayerInput(in.readInt(), in.readFloat(), in.readFloat(), in.readFloat(),
                in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat()));
    }

    public static byte[] snapshot(Snapshot snapshot) {
        return withData(out -> {
            out.writeInt(snapshot.tick);
            out.writeInt(snapshot.ackedInputSeq);
            out.writeInt(snapshot.changed.size);
            for (int i = 0; i < snapshot.changed.size; i++) {
                EntityState state = snapshot.changed.get(i);
                out.writeInt(state.id());
                out.writeInt(state.ownerId());
                out.writeFloat(state.x());
                out.writeFloat(state.y());
                out.writeFloat(state.z());
                out.writeFloat(state.yaw());
                out.writeFloat(state.vx());
                out.writeFloat(state.vy());
                out.writeFloat(state.vz());
            }
            out.writeInt(snapshot.removed.size);
            for (int i = 0; i < snapshot.removed.size; i++) out.writeInt(snapshot.removed.get(i));
        });
    }

    public static Snapshot decodeSnapshot(byte[] payload) {
        return readData(payload, in -> {
            int tick = in.readInt();
            int ack = in.readInt();
            int changedCount = in.readInt();
            if (changedCount < 0 || changedCount > 100_000) throw new IOException("invalid entity count");
            Array<EntityState> changed = new Array<>(false, changedCount);
            for (int i = 0; i < changedCount; i++) {
                changed.add(new EntityState(in.readInt(), in.readInt(), in.readFloat(), in.readFloat(), in.readFloat(),
                        in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat()));
            }
            int removedCount = in.readInt();
            if (removedCount < 0 || removedCount > 100_000) throw new IOException("invalid removed count");
            IntArray removed = new IntArray(removedCount);
            for (int i = 0; i < removedCount; i++) removed.add(in.readInt());
            return new Snapshot(tick, ack, changed, removed);
        });
    }

    public static byte[] rpcRequest(RpcRequest request) {
        return withData(out -> {
            out.writeInt(request.callId());
            out.writeUTF(request.method());
            out.writeUTF(request.args());
        });
    }

    public static RpcRequest decodeRpcRequest(byte[] payload) {
        return readData(payload, in -> new RpcRequest(in.readInt(), in.readUTF(), in.readUTF()));
    }

    public static byte[] rpcResponse(RpcResponse response) {
        return withData(out -> {
            out.writeInt(response.callId());
            out.writeBoolean(response.success());
            out.writeUTF(response.result());
        });
    }

    public static RpcResponse decodeRpcResponse(byte[] payload) {
        return readData(payload, in -> new RpcResponse(in.readInt(), in.readBoolean(), in.readUTF()));
    }

    public static byte[] chat(String text) {
        return withData(out -> out.writeUTF(text));
    }

    public static String decodeChatText(byte[] payload) {
        return readData(payload, in -> in.readUTF());
    }

    public static byte[] chatMessage(ChatMessage message) {
        return withData(out -> {
            out.writeUTF(message.sender());
            out.writeUTF(message.text());
        });
    }

    public static ChatMessage decodeChatMessage(byte[] payload) {
        return readData(payload, in -> new ChatMessage(in.readUTF(), in.readUTF()));
    }

    public static byte[] ping(long timestampNanos) {
        return withData(out -> out.writeLong(timestampNanos));
    }

    public static long decodePing(byte[] payload) {
        return readData(payload, in -> in.readLong());
    }

    @FunctionalInterface
    private interface IoWriter {
        void write(DataOutputStream out) throws IOException;
    }

    @FunctionalInterface
    private interface IoReader<T> {
        T read(DataInputStream in) throws IOException;
    }

    private static byte[] withData(IoWriter writer) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
            DataOutputStream out = new DataOutputStream(bytes);
            writer.write(out);
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static <T> T readData(byte[] payload, IoReader<T> reader) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            return reader.read(in);
        } catch (IOException e) {
            throw new IllegalArgumentException("Malformed packet payload", e);
        }
    }
}
