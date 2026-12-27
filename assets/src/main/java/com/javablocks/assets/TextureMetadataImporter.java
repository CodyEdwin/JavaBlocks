package com.javablocks.assets;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Extracts dimensions/format metadata from PNG and JPEG headers without decoding pixel data. */
public final class TextureMetadataImporter implements AssetImporter {
    @Override
    public String id() {
        return "javablocks.texture-meta";
    }

    @Override
    public Set<String> extensions() {
        return Set.of("png", "jpg", "jpeg");
    }

    @Override
    public ImportedAsset importAsset(String resourcePath, byte[] bytes) {
        if (bytes == null || bytes.length < 8) throw new AssetImportException("Texture data is empty or truncated");
        Map<String, Object> metadata = new LinkedHashMap<>();
        if (isPng(bytes)) {
            if (bytes.length < 33) throw new AssetImportException("PNG header truncated");
            int width = readInt(bytes, 16);
            int height = readInt(bytes, 20);
            int bitDepth = bytes[24] & 0xff;
            int colorType = bytes[25] & 0xff;
            validateDimensions(width, height);
            metadata.put("format", "png");
            metadata.put("width", width);
            metadata.put("height", height);
            metadata.put("bitDepth", bitDepth);
            metadata.put("colorType", colorType);
        } else if (isJpeg(bytes)) {
            int[] dimensions = jpegDimensions(bytes);
            validateDimensions(dimensions[0], dimensions[1]);
            metadata.put("format", "jpeg");
            metadata.put("width", dimensions[0]);
            metadata.put("height", dimensions[1]);
        } else {
            throw new AssetImportException("Unsupported texture signature for " + resourcePath);
        }
        return new ImportedAsset("texture", id(), metadata, null);
    }

    private static boolean isPng(byte[] bytes) {
        return (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A;
    }

    private static boolean isJpeg(byte[] bytes) {
        return (bytes[0] & 0xff) == 0xFF && (bytes[1] & 0xff) == 0xD8;
    }

    private static int[] jpegDimensions(byte[] bytes) {
        int pos = 2;
        while (pos + 3 < bytes.length) {
            if ((bytes[pos] & 0xff) != 0xFF) {
                pos++;
                continue;
            }
            while (pos < bytes.length && (bytes[pos] & 0xff) == 0xFF) pos++;
            if (pos >= bytes.length) break;
            int marker = bytes[pos++] & 0xff;
            if (marker == 0xD8 || marker == 0xD9 || (marker >= 0xD0 && marker <= 0xD7)) continue;
            if (marker == 0xDA || pos + 1 >= bytes.length) break;
            int segmentLength = ((bytes[pos] & 0xff) << 8) | (bytes[pos + 1] & 0xff);
            if (segmentLength < 2 || pos + segmentLength > bytes.length) throw new AssetImportException("Malformed JPEG segment");
            boolean sof = (marker >= 0xC0 && marker <= 0xC3) || (marker >= 0xC5 && marker <= 0xC7)
                    || (marker >= 0xC9 && marker <= 0xCB) || (marker >= 0xCD && marker <= 0xCF);
            if (sof) {
                if (segmentLength < 7) throw new AssetImportException("Malformed JPEG SOF segment");
                int height = ((bytes[pos + 3] & 0xff) << 8) | (bytes[pos + 4] & 0xff);
                int width = ((bytes[pos + 5] & 0xff) << 8) | (bytes[pos + 6] & 0xff);
                return new int[]{width, height};
            }
            pos += segmentLength;
        }
        throw new AssetImportException("JPEG has no SOF dimension marker");
    }

    private static int readInt(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xff) << 24) | ((bytes[offset + 1] & 0xff) << 16)
                | ((bytes[offset + 2] & 0xff) << 8) | (bytes[offset + 3] & 0xff);
    }

    private static void validateDimensions(int width, int height) {
        if (width <= 0 || height <= 0 || width > 32768 || height > 32768) {
            throw new AssetImportException("Invalid texture dimensions " + width + "x" + height);
        }
    }
}
