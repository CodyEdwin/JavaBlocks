package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.javablocks.core.math.AABB;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.node.Node;
import com.javablocks.core.render.AdaptiveQualityManager;
import com.javablocks.core.render.Frustum;
import com.javablocks.core.render.HardwareProfile;
import com.javablocks.core.render.Light;
import com.javablocks.core.render.LightingEnvironment;
import com.javablocks.core.render.LodGroup;
import com.javablocks.core.render.LodGroupRegistry;
import com.javablocks.core.render.LodLevel;
import com.javablocks.core.render.MaterialLibrary;
import com.javablocks.core.render.MeshData;
import com.javablocks.core.render.PbrMaterial;
import com.javablocks.core.render.QualitySettings;
import com.javablocks.core.render.QualityTier;
import com.javablocks.core.render.RenderItem;
import com.javablocks.core.render.RenderQueue;
import com.javablocks.core.render.ShaderSourceFactory;
import com.javablocks.core.render.ShadowSettings;
import com.javablocks.core.render.SpriteRenderQueue;

class RenderPipelineTest {

    @BeforeAll
    static void loadLibGdxNatives() {
        com.badlogic.gdx.utils.GdxNativesLoader.load();
    }

    @Test
    void pbrMaterialsValidateAndLibraryFallsBack() {
        PbrMaterial gold = PbrMaterial.gold().validate();
        assertEquals(1f, gold.metallic);
        assertEquals(0.18f, gold.roughness);
        assertEquals(0.16f * 0.25f, gold.dielectricF0(), 1.0e-6f);
        assertThrows(IllegalArgumentException.class, () -> new PbrMaterial("bad").metallic(2f).validate());
        assertThrows(IllegalArgumentException.class, () -> new PbrMaterial("bad").roughness(-1f).validate());
        assertThrows(IllegalArgumentException.class, () -> new PbrMaterial("bad").transmission(1.5f).validate());
        PbrMaterial glass = PbrMaterial.glass().validate();
        assertTrue(glass.isTransparent());
        assertTrue(glass.doubleSided);

        MaterialLibrary library = MaterialLibrary.withDefaults();
        assertTrue(library.size() >= 8);
        assertSame(library.get("gold"), library.find("gold"));
        assertSame(library.fallback(), library.get("missing-material"));
        library.register(new PbrMaterial("custom").baseColor(0.1f, 0.2f, 0.3f));
        assertTrue(library.contains("custom"));
        assertEquals(0.3f, library.get("custom").baseColor.b, 1.0e-6f);
        assertTrue(library.names().contains("custom", false));
        assertThrows(IllegalArgumentException.class, () -> library.register(new PbrMaterial("")));
    }

    @Test
    void lightingEnvironmentPacksLocalLights() {
        LightingEnvironment env = new LightingEnvironment().validate();
        assertNotNull(env.getSun());
        assertEquals(1, env.countLights(Light.Type.DIRECTIONAL));
        Light point = Light.point(2, 3, 4, 12).color(1, 0.5f, 0.2f).intensity(8).validate();
        Light spot = Light.spot(-2, 4, 1, 0, -1, 0).spotCone(15, 30).validate();
        assertEquals(point, env.add(point).lights().get(1));
        env.add(spot);
        assertThrows(IllegalArgumentException.class, () -> env.add(Light.directional(1, 1, 1)));
        assertEquals(1, env.countLights(Light.Type.POINT));
        assertEquals(1, env.countLights(Light.Type.SPOT));
        var packed = new com.badlogic.gdx.utils.Array<Light>();
        assertEquals(1, env.collectLocalLights(1, packed));

        Vec3 near = new Vec3(2, 3, 5);
        Vec3 far = new Vec3(2, 3, 20);
        assertTrue(point.attenuationAt(near) > point.attenuationAt(far));
        assertEquals(0f, point.attenuationAt(far));
        assertEquals(1f, env.getSun().attenuationAt(far));
        assertThrows(IllegalArgumentException.class, () -> Light.spot(0, 0, 0, 0, -1, 0).spotCone(40, 20).validate());
        assertThrows(IllegalArgumentException.class, () -> env.remove(env.getSun()));
    }

    @Test
    void shadowSplitsPostValidationAndQualityTiers() {
        ShadowSettings shadows = new ShadowSettings();
        float[] splits = new float[4];
        shadows.computeSplits(0.1f, 200f, splits);
        for (int i = 0; i < splits.length; i++) {
            assertTrue(splits[i] > (i == 0 ? 0f : splits[i - 1]));
            assertTrue(splits[i] <= 90.01f);
        }
        assertEquals(90f, splits[3], 0.01f);
        ShadowSettings badResolution = new ShadowSettings();
        badResolution.mapResolution = 1000;
        assertThrows(IllegalArgumentException.class, badResolution::validate);
        ShadowSettings badTaps = new ShadowSettings();
        badTaps.pcfTaps = 5;
        assertThrows(IllegalArgumentException.class, badTaps::validate);

        QualitySettings ultra = QualitySettings.forTier(QualityTier.ULTRA);
        assertTrue(ultra.screenSpaceReflections());
        assertEquals(4096, ultra.shadowMapSize());
        assertTrue(qualityOrder(QualityTier.LOW, QualityTier.MEDIUM));
        assertTrue(qualityOrder(QualityTier.MEDIUM, QualityTier.HIGH));
        assertTrue(qualityOrder(QualityTier.HIGH, QualityTier.ULTRA));
        assertEquals(QualityTier.HIGH, QualityTier.HIGH.lower().higher());

        LightingEnvironment env = new LightingEnvironment();
        QualitySettings.forTier(QualityTier.LOW).applyTo(env);
        assertFalse(env.postProcess.bloom);
        assertFalse(env.postProcess.ssao);
        assertEquals(1, env.shadows.cascades);
        assertFalse(env.shadows.contactShadows);
        QualitySettings.forTier(QualityTier.ULTRA).applyTo(env);
        assertTrue(env.postProcess.bloom);
        assertTrue(env.postProcess.screenSpaceReflections);
        assertEquals(4096, env.shadows.mapResolution);
        assertThrows(IllegalArgumentException.class, () -> {
            env.postProcess.bloomIterations = 99;
            env.validate();
        });
    }

    private static boolean qualityOrder(QualityTier lower, QualityTier higher) {
        return higher.atLeast(lower) && lower.ordinal() < higher.ordinal();
    }

    @Test
    void hardwareRecommendationAndAdaptiveQualityHysteresis() {
        assertEquals(QualityTier.ULTRA, new HardwareProfile("RTX", false, 16, 16384, 12288).recommendTier());
        assertEquals(QualityTier.HIGH, new HardwareProfile("GTX", false, 8, 8192, 4096).recommendTier());
        assertEquals(QualityTier.MEDIUM, new HardwareProfile("laptop", false, 4, 4096, 2048).recommendTier());
        assertEquals(QualityTier.LOW, new HardwareProfile("old", false, 2, 2048, 512).recommendTier());
        assertEquals(QualityTier.LOW, new HardwareProfile("phone", true, 8, 4096, 3072).recommendTier());
        assertEquals(QualityTier.MEDIUM, new HardwareProfile("flagship", true, 8, 4096, 8192).recommendTier());

        AdaptiveQualityManager manager = new AdaptiveQualityManager(QualityTier.HIGH, QualityTier.LOW, QualityTier.ULTRA,
                60.0, 1.25, 0.65, 5, 10, 20);
        for (int i = 0; i < 4; i++) assertFalse(manager.onFrame(25.0));
        assertTrue(manager.onFrame(25.0));
        assertEquals(QualityTier.MEDIUM, manager.currentTier());
        // Immediately after a change, many fast frames still do not upshift until cooldown + fast threshold.
        for (int i = 0; i < 19; i++) {
            assertFalse(manager.onFrame(5.0));
        }
        assertEquals(QualityTier.MEDIUM, manager.currentTier(), "cooldown blocks an early upshift");
        assertTrue(manager.onFrame(5.0));
        assertEquals(QualityTier.HIGH, manager.currentTier());
        manager.setAllowUpshift(false);
        for (int i = 0; i < 30; i++) manager.onFrame(5.0);
        assertEquals(QualityTier.HIGH, manager.currentTier());
        manager.setAllowUpshift(true);
        for (int i = 0; i < 30; i++) manager.onFrame(5.0);
        assertEquals(QualityTier.ULTRA, manager.currentTier());
        for (int i = 0; i < 30; i++) manager.onFrame(40.0);
        assertTrue(manager.currentTier().ordinal() < QualityTier.ULTRA.ordinal());
    }

    @Test
    void frustumCullsAgainstPerspectiveCamera() {
        PerspectiveCamera camera = new PerspectiveCamera(60f, 16f, 9f);
        camera.near = 0.1f;
        camera.far = 100f;
        camera.position.set(0, 0, 5);
        camera.lookAt(0, 0, 0);
        camera.update();
        Frustum frustum = new Frustum().set(camera.combined);
        AABB originBox = new AABB(-1, -1, -1, 1, 1, 1);
        AABB behind = new AABB(-1, -1, 20, 1, 1, 22);
        AABB farAway = new AABB(-1, -1, -300, 1, 1, -298);
        AABB offSide = new AABB(500, -1, -1, 502, 1, 1);
        assertTrue(frustum.intersects(originBox));
        assertFalse(frustum.intersects(behind));
        assertFalse(frustum.intersects(farAway));
        assertFalse(frustum.intersects(offSide));
        assertTrue(frustum.intersectsSphere(new Vec3(0, 0, 0), 0.5f));
        assertFalse(frustum.intersectsSphere(new Vec3(0, 0, 40), 0.5f));
        assertTrue(frustum.containsPoint(0, 0, 0));
        assertFalse(frustum.containsPoint(0, 0, 6));
    }

    @Test
    void renderQueueCullsSelectsLodAndSorts() {
        PerspectiveCamera camera = new PerspectiveCamera(70f, 16f, 9f);
        camera.near = 0.1f;
        camera.far = 400f;
        camera.position.set(0, 0, 0);
        camera.lookAt(0, 0, -1);
        camera.update();

        MaterialLibrary materials = MaterialLibrary.withDefaults();
        materials.register(new PbrMaterial("aaa_opaque").baseColor(0.2f, 0.6f, 0.9f));
        materials.register(new PbrMaterial("zzz_glass").baseColor(0.8f, 0.9f, 1f).alpha(0.3f)
                .alphaMode(PbrMaterial.AlphaMode.BLEND));

        LodGroupRegistry lods = new LodGroupRegistry();
        lods.register(new LodGroup("tree",
                new LodLevel("tree_lod0", 10f), new LodLevel("tree_lod1", 30f), new LodLevel("tree_lod2", 80f)));

        Node root = new Node("Scene");
        Node nearTree = meshNode("NearTree", "tree", "zebra", 0, 0, -5);
        Node midTree = meshNode("MidTree", "tree", "aaa_opaque", 4, 0, -20);
        Node farTree = meshNode("FarTree", "tree", "zebra", -4, 0, -60);
        Node glassNear = meshNode("GlassNear", "cube", "zzz_glass", 1, 0, -4);
        Node glassFar = meshNode("GlassFar", "cube", "zzz_glass", 2, 0, -12);
        Node offscreen = meshNode("Offscreen", "cube", "aaa_opaque", 500, 0, -5);
        Node invisibleParent = new Node("Hidden").setVisible(false);
        invisibleParent.addChild(meshNode("HiddenChild", "cube", "default", 0, 0, -3));
        root.addChild(nearTree);
        root.addChild(midTree);
        root.addChild(farTree);
        root.addChild(glassNear);
        root.addChild(glassFar);
        root.addChild(offscreen);
        root.addChild(invisibleParent);

        RenderQueue queue = new RenderQueue().lodBias(1f);
        queue.collect(camera, root, materials, lods, null, true);
        assertEquals(6, queue.renderableCount());
        assertEquals(5, queue.submittedCount());
        assertEquals(1, queue.culledCount());
        assertEquals(3, queue.opaqueCount());
        assertEquals(2, queue.transparentCount());
        assertEquals(7, queue.traversedNodes() - 1, "invisible parent is visited but its child subtree is not");
        // LOD counts: 1 near (<=10), 1 mid (<=30), 1 far (<=80)
        assertEquals(1, queue.lodSelections(0));
        assertEquals(1, queue.lodSelections(1));
        assertEquals(1, queue.lodSelections(2));
        int nearIndex = indexOf(queue, "NearTree");
        assertEquals("tree_lod0", queue.get(nearIndex).meshId());
        assertEquals("tree_lod1", queue.get(indexOf(queue, "MidTree")).meshId());
        assertEquals("tree_lod2", queue.get(indexOf(queue, "FarTree")).meshId());

        // Opaque sorted by material (aaa_opaque before zebra), transparent sorted far-to-near last.
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < queue.size(); i++) ids.add(queue.get(i).node().getName());
        int firstTransparent = ids.indexOf("GlassFar");
        assertTrue(firstTransparent >= queue.opaqueCount());
        assertEquals("GlassFar", ids.get(queue.opaqueCount()));
        assertEquals("GlassNear", ids.get(queue.opaqueCount() + 1));
        assertTrue(ids.indexOf("MidTree") < ids.indexOf("NearTree"));
        assertTrue(ids.indexOf("NearTree") < ids.indexOf("FarTree"));

        // LOD bias switches sooner; disabling culling keeps the offscreen object.
        queue.lodBias(8f).collect(camera, root, materials, lods, null, true);
        assertEquals("tree_lod2", queue.get(indexOf(queue, "NearTree")).meshId());
        queue.lodBias(1f).collect(camera, root, materials, lods, null, false);
        assertEquals(6, queue.submittedCount());
        assertEquals(0, queue.culledCount());
        assertNotNull(queue.get(0).worldTransform());
    }

    private static Node meshNode(String name, String mesh, String material, float x, float y, float z) {
        return new Node(name).setPosition(x, y, z).setProperty("mesh", mesh).setProperty("material", material);
    }

    private static int indexOf(RenderQueue queue, String nodeName) {
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).node().getName().equals(nodeName)) return i;
        }
        return -1;
    }

    @Test
    void spriteQueueBatchesCullsAndHonorsLayers() {
        SpriteRenderQueue queue = new SpriteRenderQueue();
        Color white = Color.WHITE;
        queue.add(2, 0, -50, -50, 10, 10, 0, 0, white);  // culled
        queue.add(1, 0, 0, 0, 20, 20, 0, 0.5f, white);
        queue.add(1, 0, 30, 0, 20, 20, 0, 0.5f, white);
        queue.add(2, 1, 10, 10, 10, 10, 0, 0.2f, white);
        queue.add(1, 0, 5, 5, 10, 10, 5, 0f, new Color(1, 0, 0, 1)); // top layer, drawn last
        SpriteRenderQueue built = queue.build(0, 0, 100, 100, true);
        assertEquals(5, built.queuedCount());
        assertEquals(4, built.size());
        assertEquals(1, built.culledCount());
        // layer 0 order: [tex2, tex1, tex1] -> 2 runs; layer 5 still tex1 -> no additional state change.
        assertEquals(0.2f, built.get(0).z());
        assertEquals(1, built.get(1).textureId());
        assertEquals(1, built.get(2).textureId());
        assertEquals(5, built.get(3).layer());
        assertEquals(2, built.drawCalls());

        built.build(0, 0, 100, 100, false);
        assertEquals(5, built.size());
        assertEquals(0, built.culledCount());
    }

    @Test
    void proceduralMeshDataIsWellFormed() {
        MeshData cube = MeshData.cube();
        assertEquals(36, cube.vertexCount);
        assertTrue(allFinite(cube.vertices));
        assertEquals(8, cube.vertices.length / cube.vertexCount);
        for (int i = 0; i < cube.vertices.length; i += 8) {
            float nx = cube.vertices[i + 3], ny = cube.vertices[i + 4], nz = cube.vertices[i + 5];
            assertEquals(1f, nx * nx + ny * ny + nz * nz, 1.0e-4f);
            assertTrue(Math.abs(cube.vertices[i]) <= 0.5f);
        }
        MeshData plane = MeshData.plane();
        assertEquals(6, plane.vertexCount);
        for (int i = 0; i < plane.vertices.length; i += 8) assertEquals(1f, plane.vertices[i + 4], 1.0e-6f);

        MeshData sphere = MeshData.sphere(8, 12, 0.5f);
        assertEquals(8 * 12 * 6, sphere.vertexCount);
        for (int i = 0; i < sphere.vertices.length; i += 8) {
            float x = sphere.vertices[i], y = sphere.vertices[i + 1], z = sphere.vertices[i + 2];
            assertEquals(0.5f, (float) Math.sqrt(x * x + y * y + z * z), 1.0e-4f);
        }
        MeshData cylinder = MeshData.cylinder(12, 0.5f, 2f);
        assertEquals(12 * 12, cylinder.vertexCount);
        MeshData cone = MeshData.cone(10, 0.5f, 2f);
        assertEquals(60, cone.vertexCount);
        assertThrows(IllegalArgumentException.class, () -> MeshData.sphere(1, 3, 1));
    }

    private static boolean allFinite(float[] values) {
        for (float value : values) if (!Float.isFinite(value)) return false;
        return true;
    }

    @Test
    void shaderPermutationsContainExpectedPbrFeatures() {
        var forward = ShaderSourceFactory.ShaderFeatures.forwardDefault();
        String vertex = ShaderSourceFactory.pbrVertex(forward);
        String fragment = ShaderSourceFactory.pbrFragment(forward);
        assertTrue(vertex.contains("u_shadowMatrix"));
        assertTrue(vertex.contains("v_shadowCoord"));
        assertTrue(vertex.contains("u_normalMatrix"));
        assertTrue(fragment.contains("distributionGGX"));
        assertTrue(fragment.contains("geometrySmith"));
        assertTrue(fragment.contains("fresnelSchlick"));
        assertTrue(fragment.contains("sampleShadow"));
        assertTrue(fragment.contains("u_pointPositions[8]"));
        assertTrue(fragment.contains("u_fogDensity"));
        assertTrue(fragment.contains("u_transmission"));
        assertTrue(fragment.contains("u_clearcoat"));

        var minimal = new ShaderSourceFactory.ShaderFeatures(false, false, false, false);
        String minimalVertex = ShaderSourceFactory.pbrVertex(minimal);
        String minimalFragment = ShaderSourceFactory.pbrFragment(minimal);
        assertFalse(minimalVertex.contains("v_shadowCoord"));
        assertFalse(minimalFragment.contains("sampleShadow"));
        assertFalse(minimalFragment.contains("u_fogDensity"));
        assertFalse(minimalFragment.contains("diffuseEnv"));

        var normal = new ShaderSourceFactory.ShaderFeatures(true, true, true, true);
        assertTrue(ShaderSourceFactory.pbrVertex(normal).contains("a_tangent"));
        assertTrue(ShaderSourceFactory.pbrFragment(normal).contains("u_normalTexture"));

        String composite = ShaderSourceFactory.compositeFragment();
        assertTrue(composite.contains("acesToneMap"));
        assertTrue(composite.contains("fxaa"));
        assertTrue(composite.contains("u_vignette"));
        assertTrue(ShaderSourceFactory.blurFragment().contains("0.227027"));
        assertTrue(ShaderSourceFactory.brightPassFragment().contains("u_threshold"));
        assertTrue(ShaderSourceFactory.shadowFragment().contains("packDepth"));
        assertTrue(ShaderSourceFactory.skyFragment().contains("u_invViewProj"));
    }
}
