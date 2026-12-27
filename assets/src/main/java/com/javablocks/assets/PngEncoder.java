package com.javablocks.assets;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/** Minimal pure-Java RGBA8 PNG encoder (signature, IHDR, zlib IDAT, IEND) with correct CRCs. */
public final class PngEncoder {
    private PngEncoder() {
    }

    /** Encodes ARGB pixels (alpha in bits 24..31, red 16..23, green 8..15, blue 0..7) as PNG bytes. */
    public static byte[] encode(int width, int height, int[] argb) {
        if (width <= 0 || height <= 0 || width > 16384 || height > 16384) {
            throw new IllegalArgumentException("invalid PNG dimensions: " + width + "x" + height);
        }
        if (argb == null || argb.length < width * height) throw new IllegalArgumentException("pixel buffer too small");
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(width * height + 128);
            out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            ByteArrayOutputStream ihdr = new ByteArrayOutputStream(13);
            DataOutputStream ihdrData = new DataOutputStream(ihdr);
            ihdrData.writeInt(width);
            ihdrData.writeInt(height);
            ihdrData.writeByte(8);  // bit depth
            ihdrData.writeByte(6);  // color type RGBA
            ihdrData.writeByte(0);  // compression
            ihdrData.writeByte(0);  // filter
            ihdrData.writeByte(0);  // no interlace
            writeChunk(out, "IHDR", ihdr.toByteArray());

            byte[] raw = new byte[height * (1 + width * 4)];
            int p = 0;
            for (int y = 0; y < height; y++) {
                raw[p++] = 0; // filter type None
                for (int x = 0; x < width; x++) {
                    int color = argb[y * width + x];
                    raw[p++] = (byte) (color >> 16);
                    raw[p++] = (byte) (color >> 8);
                    raw[p++] = (byte) color;
                    raw[p++] = (byte) (color >>> 24);
                }
            }
            Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
            deflater.setInput(raw);
            deflater.finish();
            ByteArrayOutputStream compressed = new ByteArrayOutputStream(raw.length / 2 + 64);
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) {
                int count = deflater.deflate(buffer);
                compressed.write(buffer, 0, count);
            }
            deflater.end();
            writeChunk(out, "IDAT", compressed.toByteArray());
            writeChunk(out, "IEND", new byte[0]);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("PNG encoding failed", e);
        }
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        DataOutputStream dataOut = new DataOutputStream(out);
        dataOut.writeInt(data.length);
        byte[] typeBytes = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        dataOut.write(typeBytes);
        dataOut.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        dataOut.writeInt((int) crc.getValue());
        dataOut.flush();
    }
}
