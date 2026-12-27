package com.javablocks.assets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.core.resource.ResourcePath;

class AssetsTest {

    @Test
    void objImporterParsesTrianglesQuadsNegativeIndicesAndErrors() {
        ObjImporter importer = new ObjImporter();
        String triangle = """
                # simple triangle
                o Marker
                mtllib marker.mtl
                v 0 0 0
                v 1 0 0
                v 0 1 0
                vt 0 0
                vt 1 0
                vt 0 1
                vn 0 0 1
                usemtl matA
                f 1/1/1 2/2/1 3/3/1
                """;
        ImportedAsset asset = importer.importAsset("res://models/tri.obj", triangle.getBytes(StandardCharsets.UTF_8));
        assertEquals("mesh", asset.type());
        assertEquals("javablocks.obj", asset.importerId());
        assertEquals("Marker", asset.metadata().get("sourceObject"));
        ImportedMesh mesh = (ImportedMesh) asset.payload();
        assertEquals(3, mesh.vertexCount());
        assertEquals(1, mesh.triangleCount());
        assertArrayEquals(new String[]{"matA"}, mesh.materialNames());
        assertEquals(24, mesh.vertices().length);
        assertArrayEquals(new float[]{0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f}, java.util.Arrays.copyOfRange(mesh.vertices(), 0, 8));
        assertArrayEquals(new float[]{1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f}, java.util.Arrays.copyOfRange(mesh.vertices(), 8, 16));
        assertArrayEquals(new float[]{0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f}, java.util.Arrays.copyOfRange(mesh.vertices(), 16, 24));
        assertArrayEquals(new float[]{0f, 0f, 0f}, mesh.boundsMin());
        assertArrayEquals(new float[]{1f, 1f, 0f}, mesh.boundsMax());

        String quad = """
                v -1 0 -1
                v 1 0 -1
                v 1 0 1
                v -1 0 1
                vt 0 0
                vt 1 0
                vt 1 1
                vt 0 1
                vn 0 1 0
                f 1/1/1 2/2/1 3/3/1 4/4/1
                """;
        ImportedMesh quadMesh = (ImportedMesh) importer.importAsset("res://quad.obj", quad.getBytes(StandardCharsets.UTF_8)).payload();
        assertEquals(6, quadMesh.vertexCount(), "quad fan-triangulates into 2 triangles = 6 vertices");
        assertEquals(2, quadMesh.triangleCount());
        assertArrayEquals(new String[]{"default"}, quadMesh.materialNames());
        assertArrayEquals(new float[]{-1f, 0f, -1f}, quadMesh.boundsMin());
        assertArrayEquals(new float[]{1f, 0f, 1f}, quadMesh.boundsMax());

        String negative = """
                v 0 0 0
                v 2 0 0
                v 0 2 0
                f -3 -2 -1
                """;
        ImportedMesh negativeMesh = (ImportedMesh) importer.importAsset("res://neg.obj", negative.getBytes(StandardCharsets.UTF_8)).payload();
        assertEquals(1, negativeMesh.triangleCount());
        assertArrayEquals(new float[]{2f, 0f, 0f}, java.util.Arrays.copyOfRange(negativeMesh.vertices(), 8, 11));
        assertArrayEquals(new float[]{0f, 1f, 0f}, java.util.Arrays.copyOfRange(negativeMesh.vertices(), 3, 6), 1.0e-5f);

        assertThrows(AssetImportException.class, () -> importer.importAsset("res://bad.obj", "v 0 0 0\n".getBytes(StandardCharsets.UTF_8)));
        assertThrows(AssetImportException.class, () -> importer.importAsset("res://bad.obj", "f 1 2 3\n".getBytes(StandardCharsets.UTF_8)));
        assertThrows(AssetImportException.class, () -> importer.importAsset("res://bad.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 9\n".getBytes(StandardCharsets.UTF_8)));
        AssetImportException zeroIndex = assertThrows(AssetImportException.class, () -> importer.importAsset("res://bad.obj",
                "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 0 1 2\n".getBytes(StandardCharsets.UTF_8)));
        assertTrue(zeroIndex.getMessage().contains("line 4"));
        assertEquals(Set.of("obj"), importer.extensions());
    }

    @Test
    void pngAndJpegMetadataAndPngEncoding() throws Exception {
        ProceduralTexture.GeneratedTexture texture = ProceduralTexture.generate("checker", 32, 16,
                ProceduralTexture.Pattern.CHECKER, 0xFF102030, 0xFFE0D0C0, 1L);
        byte[] png = texture.toPng();
        assertEquals((byte) 0x89, png[0]);
        assertEquals('P', png[1]);
        assertPngChunksAndCrc(png);
        assertArrayEquals(new int[]{32, 16}, pngDimensions(png));

        TextureMetadataImporter importer = new TextureMetadataImporter();
        ImportedAsset pngAsset = importer.importAsset("res://textures/checker.png", png);
        assertEquals("texture", pngAsset.type());
        assertEquals("png", pngAsset.metadata().get("format"));
        assertEquals(32, pngAsset.metadata().get("width"));
        assertEquals(16, pngAsset.metadata().get("height"));
        assertEquals(8, pngAsset.metadata().get("bitDepth"));
        assertEquals(6, pngAsset.metadata().get("colorType"));
        assertEquals(Set.of("png", "jpg", "jpeg"), importer.extensions());

        byte[] jpeg = fakeJpeg(128, 64);
        ImportedAsset jpgAsset = importer.importAsset("res://textures/hero.jpg", jpeg);
        assertEquals("jpeg", jpgAsset.metadata().get("format"));
        assertEquals(128, jpgAsset.metadata().get("width"));
        assertEquals(64, jpgAsset.metadata().get("height"));

        assertThrows(AssetImportException.class, () -> importer.importAsset("res://x.png", "not an image".getBytes(StandardCharsets.UTF_8)));
        assertThrows(AssetImportException.class, () -> importer.importAsset("res://x.jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, 0x00}));
        assertThrows(IllegalArgumentException.class, () -> PngEncoder.encode(0, 5, new int[0]));
        assertThrows(IllegalArgumentException.class, () -> PngEncoder.encode(2, 2, new int[3]));
    }

    private static byte[] fakeJpeg(int width, int height) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(0xFF);
        out.writeByte(0xD8);
        out.writeByte(0xFF);
        out.writeByte(0xE0);
        out.writeShort(16);
        for (int i = 0; i < 14; i++) out.writeByte(i);
        out.writeByte(0xFF);
        out.writeByte(0xC0);
        out.writeShort(17);
        out.writeByte(8);
        out.writeShort(height);
        out.writeShort(width);
        out.writeByte(3);
        for (int i = 0; i < 9; i++) out.writeByte(0);
        out.writeByte(0xFF);
        out.writeByte(0xD9);
        out.flush();
        return bytes.toByteArray();
    }

    private static int[] pngDimensions(byte[] png) {
        int w = ((png[16] & 0xff) << 24) | ((png[17] & 0xff) << 16) | ((png[18] & 0xff) << 8) | (png[19] & 0xff);
        int h = ((png[20] & 0xff) << 24) | ((png[21] & 0xff) << 16) | ((png[22] & 0xff) << 8) | (png[23] & 0xff);
        return new int[]{w, h};
    }

    private static void assertPngChunksAndCrc(byte[] png) {
        int pos = 8;
        List<String> types = new ArrayList<>();
        while (pos < png.length) {
            int length = ((png[pos] & 0xff) << 24) | ((png[pos + 1] & 0xff) << 16) | ((png[pos + 2] & 0xff) << 8) | (png[pos + 3] & 0xff);
            String type = new String(png, pos + 4, 4, StandardCharsets.US_ASCII);
            types.add(type);
            CRC32 crc = new CRC32();
            crc.update(png, pos + 4, 4 + length);
            int expected = (int) crc.getValue();
            int actual = ((png[pos + 8 + length] & 0xff) << 24) | ((png[pos + 9 + length] & 0xff) << 16)
                    | ((png[pos + 10 + length] & 0xff) << 8) | (png[pos + 11 + length] & 0xff);
            assertEquals(expected, actual, "CRC for " + type);
            pos += 12 + length;
        }
        assertEquals(List.of("IHDR", "IDAT", "IEND"), types);
        assertEquals(png.length, pos);
    }

    @Test
    void proceduralTexturePatternsAreSeededAndConvertibleToPng() {
        for (ProceduralTexture.Pattern pattern : ProceduralTexture.Pattern.values()) {
            ProceduralTexture.GeneratedTexture a = ProceduralTexture.generate("p", 24, 16, pattern, 0xFF223344, 0xFFEEDDCC, 9L);
            ProceduralTexture.GeneratedTexture b = ProceduralTexture.generate("p", 24, 16, pattern, 0xFF223344, 0xFFEEDDCC, 9L);
            assertEquals(24, a.width());
            assertEquals(16, a.height());
            assertEquals(24 * 16, a.argb().length);
            assertArrayEquals(a.argb(), b.argb(), "pattern " + pattern + " must be deterministic");
            int distinct = 0;
            Set<Integer> colors = new HashSet<>();
            for (int pixel : a.argb()) {
                assertEquals(0xFF, (pixel >>> 24) & 0xff);
                colors.add(pixel);
            }
            distinct = colors.size();
            assertTrue(distinct >= 2, "pattern " + pattern + " should vary across pixels");
            ImportedAsset imported = new TextureMetadataImporter().importAsset("res://p.png", a.toPng());
            assertEquals(24, imported.metadata().get("width"));
            assertEquals(16, imported.metadata().get("height"));
        }
        ProceduralTexture.GeneratedTexture n1 = ProceduralTexture.generate("n", 32, 32, ProceduralTexture.Pattern.NOISE, 0xFF000000, 0xFFFFFFFF, 1L);
        ProceduralTexture.GeneratedTexture n2 = ProceduralTexture.generate("n", 32, 32, ProceduralTexture.Pattern.NOISE, 0xFF000000, 0xFFFFFFFF, 2L);
        assertFalse(java.util.Arrays.equals(n1.argb(), n2.argb()), "noise seed changes texture");
        assertArrayEquals(n1.argb(), ProceduralTexture.generate("n", 32, 32, ProceduralTexture.Pattern.NOISE, 0xFF000000, 0xFFFFFFFF, 1L).argb());
        assertThrows(IllegalArgumentException.class, () -> ProceduralTexture.generate("x", 0, 4, ProceduralTexture.Pattern.CHECKER, 0, 0, 1));
    }

    @Test
    void atlasPackerRespectsPaddingBoundsAndDeterminism() {
        List<AtlasPacker.RegionRequest> regions = List.of(
                new AtlasPacker.RegionRequest("hero_idle", 64, 64),
                new AtlasPacker.RegionRequest("hero_run_0", 64, 64),
                new AtlasPacker.RegionRequest("hero_run_1", 64, 64),
                new AtlasPacker.RegionRequest("coin", 16, 16),
                new AtlasPacker.RegionRequest("button", 96, 32),
                new AtlasPacker.RegionRequest("icon", 32, 32),
                new AtlasPacker.RegionRequest("logo", 128, 48));
        AtlasPacker.AtlasLayout layout = AtlasPacker.pack(regions, 256, 2);
        assertEquals(256, layout.width());
        assertEquals(Integer.bitCount(layout.height()), 1, "atlas height must be a power of two");
        assertEquals(2, layout.padding());
        assertEquals(regions.size(), layout.regions().size());
        for (AtlasPacker.PackedRegion region : layout.regions()) {
            assertNotNull(layout.region(region.name()));
            assertTrue(region.x() >= 2 && region.y() >= 2);
            assertTrue(region.x() + region.width() + 2 <= layout.width(), region + " exceeds width");
            assertTrue(region.y() + region.height() + 2 <= layout.height(), region + " exceeds height");
        }
        for (int i = 0; i < layout.regions().size(); i++) {
            AtlasPacker.PackedRegion a = layout.regions().get(i);
            for (int j = i + 1; j < layout.regions().size(); j++) {
                AtlasPacker.PackedRegion b = layout.regions().get(j);
                boolean separated = a.x() + a.width() + 2 <= b.x() || b.x() + b.width() + 2 <= a.x()
                        || a.y() + a.height() + 2 <= b.y() || b.y() + b.height() + 2 <= a.y();
                assertTrue(separated, "regions overlap or violate padding: " + a + " vs " + b);
            }
        }
        List<AtlasPacker.RegionRequest> shuffled = new ArrayList<>(regions);
        java.util.Collections.reverse(shuffled);
        AtlasPacker.AtlasLayout again = AtlasPacker.pack(shuffled, 256, 2);
        assertEquals(layout, again, "layout must not depend on input order");

        assertEquals(1, AtlasPacker.pack(List.of(), 256, 2).width());
        assertTrue(AtlasPacker.pack(List.of(), 256, 2).regions().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> AtlasPacker.pack(List.of(new AtlasPacker.RegionRequest("huge", 300, 10)), 256, 2));
        assertThrows(IllegalArgumentException.class, () -> AtlasPacker.pack(List.of(
                new AtlasPacker.RegionRequest("same", 10, 10), new AtlasPacker.RegionRequest("same", 8, 8)), 64, 1));
        assertThrows(IllegalArgumentException.class, () -> new AtlasPacker.RegionRequest("bad", 0, 5));
        assertNull(layout.region("missing"));
    }

    @Test
    void registryVersionsDependenciesRollbackAndHotReload(@TempDir Path tempDir) throws Exception {
        Path textures = Files.createDirectories(tempDir.resolve("textures"));
        Path models = Files.createDirectories(tempDir.resolve("models"));
        byte[] pngV1 = ProceduralTexture.generate("hero", 16, 16, ProceduralTexture.Pattern.CHECKER, 0xFF000000, 0xFFFFFFFF, 1).toPng();
        byte[] pngV2 = ProceduralTexture.generate("hero", 16, 16, ProceduralTexture.Pattern.RADIAL, 0xFF102030, 0xFFA0B0C0, 2).toPng();
        Files.write(textures.resolve("hero.png"), pngV1);
        String obj = "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n";
        Path objFile = models.resolve("tri.obj");
        Files.writeString(objFile, obj);

        AssetRegistry registry = new AssetRegistry();
        AssetPipeline pipeline = new AssetPipeline(registry);
        AssetRecord texture = pipeline.importFile(tempDir, textures.resolve("hero.png"));
        assertEquals("res://textures/hero.png", texture.path().toString());
        assertEquals("texture", texture.type());
        assertEquals(1, texture.version());
        assertEquals(64, texture.checksum().length());
        assertEquals(16, texture.metadata().get("width"));
        assertEquals(pngV1.length, texture.metadata().get("bytes"));
        assertArrayEquals(pngV1, texture.data());

        AssetRecord mesh = pipeline.importFile(tempDir, objFile);
        assertEquals("res://models/tri.obj", mesh.path().toString());
        assertEquals("mesh", mesh.type());
        assertEquals(1, mesh.version());
        AssetRecord textureV2 = pipeline.importFile(tempDir, textures.resolve("hero.png"));
        assertEquals(2, textureV2.version(), "re-import bumps the version");
        assertEquals(texture.checksum(), textureV2.checksum());
        assertArrayEquals(pngV1, textureV2.data());

        ResourcePath texturePath = texture.path();
        ResourcePath meshPath = mesh.path();
        ResourcePath scenePath = ResourcePath.of("res://scenes/arena.jbs");
        ResourcePath prefabPath = ResourcePath.of("res://prefabs/level.jbp");
        registry.put(scenePath, "scene", Map.of("title", "Arena"), "scene".getBytes(StandardCharsets.UTF_8), List.of(texturePath, meshPath));
        registry.put(prefabPath, "prefab", Map.of(), "prefab".getBytes(StandardCharsets.UTF_8), List.of(scenePath));
        assertEquals(4, registry.size());
        assertEquals(List.of(scenePath), registry.dependentsOf(texturePath));
        assertEquals(List.of(scenePath, prefabPath), registry.allDependentsOf(texturePath));
        assertEquals(List.of(texturePath, meshPath, scenePath, prefabPath), registry.resolutionOrder(prefabPath));
        assertEquals(2, registry.history(texturePath).size());
        assertNotNull(registry.version(texturePath, 1));
        assertNull(registry.version(texturePath, 99));
        assertThrows(IllegalArgumentException.class, () -> registry.require("res://missing.png"));
        assertThrows(IllegalStateException.class, () -> registry.remove(texturePath));

        // Rollback restores old bytes under a new version number.
        AssetRecord rolledBack = registry.rollback(texturePath, 1);
        assertEquals(3, rolledBack.version());
        assertArrayEquals(pngV1, rolledBack.data());
        assertEquals(texture.checksum(), rolledBack.checksum());
        assertEquals(3, registry.history(texturePath).size());
        assertEquals(rolledBack, registry.find(texturePath));

        HotReloadService hotReload = new HotReloadService(pipeline);
        List<HotReloadService.ReloadEvent> events = new ArrayList<>();
        hotReload.events().connect(events::add);
        HotReloadService.ReloadEvent reloaded = hotReload.notifyChanged("res://textures/hero.png", pngV2);
        assertTrue(reloaded.success());
        assertTrue(reloaded.changed());
        assertEquals(3, reloaded.previousVersion());
        assertEquals(4, reloaded.newVersion());
        assertEquals(pngV2.length, registry.find(texturePath).sizeBytes());
        assertFalse(registry.find(texturePath).checksum().equals(texture.checksum()));
        assertEquals(List.of(scenePath, prefabPath), reloaded.dependents());
        assertEquals(1, events.size());
        assertEquals(1, hotReload.appliedCount());

        HotReloadService.ReloadEvent failed = hotReload.notifyChanged("res://textures/hero.png", "corrupt".getBytes(StandardCharsets.UTF_8));
        assertFalse(failed.success());
        assertFalse(failed.changed());
        assertEquals(4, failed.newVersion());
        assertEquals(4, registry.find(texturePath).version(), "failed reload keeps previous asset");
        assertEquals(pngV2.length, registry.find(texturePath).sizeBytes());
        assertEquals(1, hotReload.failedCount());
        assertEquals(2, events.size());

        // New asset notification creates v1 with no dependents.
        HotReloadService.ReloadEvent created = hotReload.notifyChanged("res://textures/new.png", pngV1);
        assertTrue(created.changed());
        assertEquals(0, created.previousVersion());
        assertEquals(1, created.newVersion());
        assertEquals(List.of(), created.dependents());

        // Dependency cycles and missing dependencies are rejected by resolution.
        ResourcePath a = ResourcePath.of("res://cycle/a.jbs");
        ResourcePath b = ResourcePath.of("res://cycle/b.jbs");
        registry.put(a, "scene", Map.of(), new byte[0], List.of(b));
        registry.put(b, "scene", Map.of(), new byte[0], List.of(a));
        IllegalStateException cycle = assertThrows(IllegalStateException.class, () -> registry.resolutionOrder(a));
        assertTrue(cycle.getMessage().contains("cycle"));
        ResourcePath orphan = ResourcePath.of("res://orphan.jbs");
        registry.put(orphan, "scene", Map.of(), new byte[0], List.of(ResourcePath.of("res://missing.jbs")));
        assertThrows(IllegalStateException.class, () -> registry.resolutionOrder(orphan));

        assertThrows(AssetImportException.class, () -> pipeline.importBytes("res://unknown.xyz", new byte[]{1, 2, 3}));
        assertThrows(java.io.IOException.class, () -> pipeline.importFile(tempDir, Path.of("/etc/hosts")));
        assertTrue(registry.remove(prefabPath));
        assertFalse(registry.remove(prefabPath));
    }
}
