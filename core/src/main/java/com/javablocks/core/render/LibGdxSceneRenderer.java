package com.javablocks.core.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.GLFrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix3;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.node.Node;

/**
 * Hardware-accelerated forward+ PBR scene renderer built on LibGDX GL20/GL30.
 *
 * <p>Pipeline per frame: shadow depth pass -> HDR scene pass (sky, opaque, transparent PBR with
 * directional + local lights, IBL approximation, PBR shadows) -> bright-pass + separable bloom ->
 * ACES tone-mapped composite with edge-directed FXAA and vignette -> batched 2D overlay.</p>
 *
 * <p>All GL objects are recreated lazily when quality settings change. The class must be constructed
 * and rendered on the GL thread.</p>
 */
public final class LibGdxSceneRenderer implements SceneRenderer {
    private static final int MAX_SHADER_LIGHTS = 8;

    private final LightingEnvironment environment;
    private final MaterialLibrary materials;
    private final LodGroupRegistry lodGroups;
    private final RenderQueue queue = new RenderQueue();
    private final Frustum frustum = new Frustum();
    private final Array<Light> localLights = new Array<>(false, MAX_SHADER_LIGHTS);
    private final Vec3 shadowFocus = new Vec3(0f, 1f, 0f);
    private final float[] pointPositions = new float[MAX_SHADER_LIGHTS * 3];
    private final float[] pointColors = new float[MAX_SHADER_LIGHTS * 3];
    private final float[] pointRanges = new float[MAX_SHADER_LIGHTS];

    private final Matrix4 worldMatrix = new Matrix4();
    private final Matrix4 shadowMatrix = new Matrix4();
    private final Matrix4 inverseCombined = new Matrix4();
    private final Matrix3 normalMatrix = new Matrix3();
    private final Quaternion scratchQuaternion = new Quaternion();
    private final OrthographicCamera shadowCamera = new OrthographicCamera();
    private final Vector3 tmpVector = new Vector3();

    private final ProceduralMeshLibrary meshLibrary = new ProceduralMeshLibrary();
    private Mesh fullscreenQuad;
    private ShaderProgram pbrShader;
    private ShaderProgram shadowShader;
    private ShaderProgram skyShader;
    private ShaderProgram brightShader;
    private ShaderProgram blurShader;
    private ShaderProgram compositeShader;
    private SpriteBatch spriteBatch;
    private Texture whitePixel;

    private FrameBuffer sceneFbo;
    private FrameBuffer shadowFbo;
    private FrameBuffer bloomA;
    private FrameBuffer bloomB;
    private boolean hdrFramebuffer;
    private int sceneWidth;
    private int sceneHeight;
    private int shadowSize;
    private int outputWidth;
    private int outputHeight;
    private boolean shadowPassActive;
    private boolean bloomPassActive;
    private QualitySettings quality;
    private RenderStats stats = new RenderStats(0, 0, 0, 0, 0, 0, 0, false, false, false, QualityTier.HIGH);
    private boolean disposed;

    public LibGdxSceneRenderer(LightingEnvironment environment, MaterialLibrary materials, QualitySettings quality) {
        if (environment == null) throw new IllegalArgumentException("environment required");
        if (materials == null) throw new IllegalArgumentException("materials required");
        if (quality == null) throw new IllegalArgumentException("quality required");
        this.environment = environment;
        this.materials = materials;
        this.lodGroups = new LodGroupRegistry();
        this.quality = quality;
        this.shadowSize = Math.max(128, quality.shadowMapSize());
        quality.applyTo(environment);
        environment.validate();
        initializeGl();
    }

    private void initializeGl() {
        ShaderSourceFactory.ShaderFeatures features = ShaderSourceFactory.ShaderFeatures.forwardDefault();
        pbrShader = compile("pbr", ShaderSourceFactory.pbrVertex(features), ShaderSourceFactory.pbrFragment(features));
        shadowShader = compile("shadow", ShaderSourceFactory.shadowVertex(), ShaderSourceFactory.shadowFragment());
        skyShader = compile("sky", ShaderSourceFactory.fullscreenVertex(), ShaderSourceFactory.skyFragment());
        brightShader = compile("bright", ShaderSourceFactory.fullscreenVertex(), ShaderSourceFactory.brightPassFragment());
        blurShader = compile("blur", ShaderSourceFactory.fullscreenVertex(), ShaderSourceFactory.blurFragment());
        compositeShader = compile("composite", ShaderSourceFactory.fullscreenVertex(), ShaderSourceFactory.compositeFragment());

        fullscreenQuad = new Mesh(true, 4, 6, VertexAttribute.Position(), VertexAttribute.TexCoords(0));
        fullscreenQuad.setVertices(new float[]{
                -1f, -1f, 0f, 0f, 0f,
                1f, -1f, 0f, 1f, 0f,
                1f, 1f, 0f, 1f, 1f,
                -1f, 1f, 0f, 0f, 1f
        });
        fullscreenQuad.setIndices(new short[]{0, 1, 2, 0, 2, 3});

        spriteBatch = new SpriteBatch();
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        whitePixel = new Texture(pixmap);
        pixmap.dispose();
        recreateShadowBuffer();
    }

    private static ShaderProgram compile(String name, String vertex, String fragment) {
        ShaderProgram program = new ShaderProgram(vertex, fragment);
        if (!program.isCompiled()) {
            String log = program.getLog();
            program.dispose();
            throw new IllegalStateException("Failed to compile " + name + " shader:\n" + log);
        }
        return program;
    }

    public MaterialLibrary materials() {
        return materials;
    }

    public LightingEnvironment environment() {
        return environment;
    }

    public LodGroupRegistry lodGroups() {
        return lodGroups;
    }

    public ProceduralMeshLibrary meshes() {
        return meshLibrary;
    }

    public RenderQueue queue() {
        return queue;
    }

    public Vec3 shadowFocus() {
        return shadowFocus;
    }

    public void setShadowFocus(float x, float y, float z) {
        shadowFocus.set(x, y, z);
    }

    @Override
    public void resize(int width, int height) {
        this.outputWidth = Math.max(1, width);
        this.outputHeight = Math.max(1, height);
        ensureSceneBuffers();
    }

    @Override
    public void applyQuality(QualitySettings settings) {
        if (settings == null) throw new IllegalArgumentException("settings required");
        this.quality = settings;
        settings.applyTo(environment);
        int newShadowSize = Math.max(128, settings.shadowMapSize());
        if (newShadowSize != shadowSize) {
            shadowSize = newShadowSize;
            if (shadowFbo != null) {
                shadowFbo.dispose();
                shadowFbo = null;
            }
            recreateShadowBuffer();
        }
    }

    public QualitySettings quality() {
        return quality;
    }

    @Override
    public RenderStats stats() {
        return stats;
    }

    @Override
    public void render(Node sceneRoot, Camera camera, int viewportWidth, int viewportHeight, SpriteRenderQueue overlay) {
        if (disposed) throw new IllegalStateException("Renderer is disposed");
        if (sceneRoot == null || camera == null) throw new IllegalArgumentException("sceneRoot and camera required");
        if (viewportWidth <= 0 || viewportHeight <= 0) return;
        outputWidth = viewportWidth;
        outputHeight = viewportHeight;
        ensureSceneBuffers();
        GL20 gl = Gdx.gl;

        camera.update();
        queue.lodBias(quality.lodBias()).collect(camera, sceneRoot, materials, lodGroups,
                frustum.set(camera.combined), true);

        shadowPassActive = environment.shadows.enabled && environment.getSun().enabled
                && environment.getSun().castShadows && queue.size() > 0 && shadowFbo != null;
        if (shadowPassActive) renderShadowPass();

        renderScenePass(camera);

        bloomPassActive = environment.postProcess.enabled && environment.postProcess.bloom
                && quality.bloom() && quality.bloomIterations() > 0 && bloomA != null;
        if (bloomPassActive) renderBloomPass();

        renderCompositePass();

        int overlayCalls = 0;
        if (overlay != null && overlay.size() > 0) overlayCalls = renderOverlay(overlay);

        int postCalls = 1 + (shadowPassActive ? 1 : 0) + (bloomPassActive ? 2 + 2 * effectiveBloomPasses() : 0);
        int drawCalls = queue.opaqueCount() + queue.transparentCount() + overlayCalls + postCalls;
        int triangles = 0;
        for (int i = 0; i < queue.size(); i++) {
            String meshId = queue.get(i).meshId();
            if (meshLibrary.has(meshId)) triangles += meshLibrary.triangleCount(meshId);
        }
        for (int i = 0; i < queue.size(); i++) {
            RenderItem item = queue.get(i);
            if (item.castShadows() && !item.transparent()) triangles += meshLibrary.has(item.meshId()) ? meshLibrary.triangleCount(item.meshId()) : 0;
        }
        int shadowCasters = 0;
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).castShadows() && !queue.get(i).transparent() && meshLibrary.has(queue.get(i).meshId())) shadowCasters++;
        }
        stats = new RenderStats(queue.submittedCount(), queue.renderableCount(), queue.culledCount(), shadowCasters,
                drawCalls, triangles, queue.transparentCount(), hdrFramebuffer, shadowPassActive, bloomPassActive,
                quality.tier());
        // Leave 2D-friendly state for HUD/SpriteBatch/Scene2D callers drawing over the rendered frame.
        gl.glDisable(GL20.GL_DEPTH_TEST);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDepthMask(true);
        gl.glActiveTexture(GL20.GL_TEXTURE0);
        gl.glEnable(GL20.GL_BLEND);
        gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    private void ensureSceneBuffers() {
        int targetW = Math.max(1, Math.round(outputWidth * quality.renderScale()));
        int targetH = Math.max(1, Math.round(outputHeight * quality.renderScale()));
        if (sceneFbo != null && targetW == sceneWidth && targetH == sceneHeight) return;
        disposeSceneBuffers();
        sceneWidth = targetW;
        sceneHeight = targetH;
        sceneFbo = createSceneFrameBuffer(targetW, targetH);
        int bloomW = Math.max(1, targetW / 2);
        int bloomH = Math.max(1, targetH / 2);
        bloomA = new FrameBuffer(Pixmap.Format.RGBA8888, bloomW, bloomH, false);
        bloomB = new FrameBuffer(Pixmap.Format.RGBA8888, bloomW, bloomH, false);
        configureTexture(bloomA.getColorBufferTexture(), Texture.TextureFilter.Linear);
        configureTexture(bloomB.getColorBufferTexture(), Texture.TextureFilter.Linear);
        configureTexture(sceneFbo.getColorBufferTexture(), Texture.TextureFilter.Linear);
    }

    private FrameBuffer createSceneFrameBuffer(int width, int height) {
        if (Gdx.gl30 != null) {
            try {
                GLFrameBuffer.FrameBufferBuilder builder = new GLFrameBuffer.FrameBufferBuilder(width, height);
                builder.addFloatAttachment(GL30.GL_RGBA16F, GL30.GL_RGBA, GL30.GL_HALF_FLOAT, false);
                builder.addBasicDepthRenderBuffer();
                FrameBuffer buffer = builder.build();
                hdrFramebuffer = true;
                return buffer;
            } catch (Throwable ignored) {
                hdrFramebuffer = false;
            }
        }
        hdrFramebuffer = false;
        return new FrameBuffer(Pixmap.Format.RGBA8888, width, height, true);
    }

    private static void configureTexture(Texture texture, Texture.TextureFilter filter) {
        texture.setFilter(filter, filter);
        texture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
    }

    private void recreateShadowBuffer() {
        if (shadowSize <= 0) return;
        if (shadowFbo != null) {
            shadowFbo.dispose();
            shadowFbo = null;
        }
        shadowFbo = new FrameBuffer(Pixmap.Format.RGBA8888, shadowSize, shadowSize, true);
        configureTexture(shadowFbo.getColorBufferTexture(), Texture.TextureFilter.Nearest);
    }

    private void renderShadowPass() {
        GL20 gl = Gdx.gl;
        Light sun = environment.getSun();
        Vec3 dir = sun.direction;
        float extent = Math.max(8f, Math.min(environment.shadows.maxDistance * 0.5f, 48f));
        float distance = Math.max(60f, environment.shadows.maxDistance);
        shadowCamera.viewportWidth = extent * 2f;
        shadowCamera.viewportHeight = extent * 2f;
        shadowCamera.near = 0.5f;
        shadowCamera.far = distance * 2.5f + 80f;
        shadowCamera.position.set(shadowFocus.x - dir.x * distance, shadowFocus.y - dir.y * distance,
                shadowFocus.z - dir.z * distance);
        shadowCamera.direction.set(dir.x, dir.y, dir.z).nor();
        if (Math.abs(dir.y) > 0.95f) shadowCamera.up.set(0f, 0f, 1f);
        else shadowCamera.up.set(0f, 1f, 0f);
        shadowCamera.update();
        // bias * projection * view: scale clip space by 0.5 and translate by 0.5 before applying the light camera.
        shadowMatrix.idt().scl(0.5f, 0.5f, 0.5f).trn(0.5f, 0.5f, 0.5f).mul(shadowCamera.combined);

        shadowFbo.begin();
        gl.glViewport(0, 0, shadowSize, shadowSize);
        gl.glDisable(GL20.GL_BLEND);
        gl.glEnable(GL20.GL_DEPTH_TEST);
        gl.glDepthMask(true);
        gl.glEnable(GL20.GL_CULL_FACE);
        gl.glCullFace(GL20.GL_BACK);
        gl.glClearColor(1f, 1f, 1f, 1f);
        gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        shadowShader.bind();
        shadowShader.setUniformMatrix("u_lightProjView", shadowCamera.combined);
        for (int i = 0; i < queue.size(); i++) {
            RenderItem item = queue.get(i);
            if (!item.castShadows() || item.transparent() || !meshLibrary.has(item.meshId())) continue;
            updateWorldMatrices(item.worldTransform());
            shadowShader.setUniformMatrix("u_world", worldMatrix);
            meshLibrary.get(item.meshId()).render(shadowShader, GL20.GL_TRIANGLES);
        }
        shadowFbo.end();
    }

    private void renderScenePass(Camera camera) {
        GL20 gl = Gdx.gl;
        sceneFbo.begin();
        gl.glViewport(0, 0, sceneWidth, sceneHeight);
        gl.glDepthMask(true);
        gl.glColorMask(true, true, true, true);
        gl.glClearColor(0f, 0f, 0f, 1f);
        gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDisable(GL20.GL_BLEND);

        // Sky gradient/sun disc (depth write disabled so geometry always draws over it).
        gl.glDisable(GL20.GL_DEPTH_TEST);
        gl.glDepthMask(false);
        inverseCombined.set(camera.combined).inv();
        skyShader.bind();
        skyShader.setUniformMatrix("u_invViewProj", inverseCombined);
        skyShader.setUniformf("u_cameraPos", camera.position.x, camera.position.y, camera.position.z);
        skyShader.setUniformf("u_skyColor", environment.skyColor.r, environment.skyColor.g, environment.skyColor.b);
        skyShader.setUniformf("u_horizonColor", environment.horizonColor.r, environment.horizonColor.g, environment.horizonColor.b);
        skyShader.setUniformf("u_groundColor", environment.groundColor.r, environment.groundColor.g, environment.groundColor.b);
        Light sun = environment.getSun();
        skyShader.setUniformf("u_sunDirection", sun.direction.x, sun.direction.y, sun.direction.z);
        skyShader.setUniformf("u_sunColor", sun.color.r * sun.intensity, sun.color.g * sun.intensity, sun.color.b * sun.intensity);
        fullscreenQuad.render(skyShader, GL20.GL_TRIANGLES);

        gl.glEnable(GL20.GL_DEPTH_TEST);
        gl.glDepthFunc(GL20.GL_LEQUAL);
        gl.glDepthMask(true);
        gl.glEnable(GL20.GL_CULL_FACE);
        gl.glCullFace(GL20.GL_BACK);

        pbrShader.bind();
        applyFrameUniforms(camera);

        // Opaque queue: depth write on, sorted by material/mesh.
        for (int i = 0; i < queue.size(); i++) {
            RenderItem item = queue.get(i);
            if (item.transparent()) continue;
            drawItem(item);
        }

        // Transparent queue: back-to-front, blending enabled and depth writes disabled.
        gl.glEnable(GL20.GL_BLEND);
        gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        gl.glDepthMask(false);
        for (int i = 0; i < queue.size(); i++) {
            RenderItem item = queue.get(i);
            if (!item.transparent()) continue;
            drawItem(item);
        }
        gl.glDepthMask(true);
        gl.glDisable(GL20.GL_BLEND);
        sceneFbo.end();
    }

    private void applyFrameUniforms(Camera camera) {
        GL20 gl = Gdx.gl;
        pbrShader.setUniformMatrix("u_projView", camera.combined);
        pbrShader.setUniformf("u_cameraPos", camera.position.x, camera.position.y, camera.position.z);
        pbrShader.setUniformf("u_skyColor", environment.skyColor.r, environment.skyColor.g, environment.skyColor.b);
        pbrShader.setUniformf("u_horizonColor", environment.horizonColor.r, environment.horizonColor.g, environment.horizonColor.b);
        pbrShader.setUniformf("u_groundColor", environment.groundColor.r, environment.groundColor.g, environment.groundColor.b);
        pbrShader.setUniformf("u_ambientColor", environment.ambientColor.r, environment.ambientColor.g, environment.ambientColor.b);
        pbrShader.setUniformf("u_ambientIntensity", environment.ambientIntensity);
        pbrShader.setUniformf("u_iblIntensity", environment.iblIntensity);

        Light sun = environment.getSun();
        pbrShader.setUniformf("u_sunDirection", sun.direction.x, sun.direction.y, sun.direction.z);
        pbrShader.setUniformf("u_sunColor", sun.color.r * sun.intensity, sun.color.g * sun.intensity, sun.color.b * sun.intensity);

        environment.collectLocalLights(Math.min(MAX_SHADER_LIGHTS, quality.maxDynamicLights()), localLights);
        for (int i = 0; i < localLights.size; i++) {
            Light light = localLights.get(i);
            pointPositions[i * 3] = light.position.x;
            pointPositions[i * 3 + 1] = light.position.y;
            pointPositions[i * 3 + 2] = light.position.z;
            pointColors[i * 3] = light.color.r * light.intensity;
            pointColors[i * 3 + 1] = light.color.g * light.intensity;
            pointColors[i * 3 + 2] = light.color.b * light.intensity;
            pointRanges[i] = light.range;
        }
        pbrShader.setUniformi("u_numPointLights", localLights.size);
        if (localLights.size > 0) {
            pbrShader.setUniform3fv("u_pointPositions", pointPositions, 0, localLights.size * 3);
            pbrShader.setUniform3fv("u_pointColors", pointColors, 0, localLights.size * 3);
            pbrShader.setUniform1fv("u_pointRanges", pointRanges, 0, localLights.size);
        }

        pbrShader.setUniformi("u_shadowEnabled", shadowPassActive ? 1 : 0);
        pbrShader.setUniformi("u_shadowMap", 1);
        if (shadowPassActive) {
            pbrShader.setUniformMatrix("u_shadowMatrix", shadowMatrix);
            pbrShader.setUniformf("u_shadowTexel", 1f / shadowSize);
            pbrShader.setUniformf("u_shadowBias", environment.shadows.bias);
            gl.glActiveTexture(GL20.GL_TEXTURE1);
            shadowFbo.getColorBufferTexture().bind(1);
            gl.glActiveTexture(GL20.GL_TEXTURE0);
        }

        pbrShader.setUniformi("u_fogEnabled", environment.fogEnabled ? 1 : 0);
        pbrShader.setUniformf("u_fogColor", environment.fogColor.r, environment.fogColor.g, environment.fogColor.b);
        pbrShader.setUniformf("u_fogDensity", environment.fogDensity);
    }

    private void drawItem(RenderItem item) {
        GL20 gl = Gdx.gl;
        PbrMaterial material = item.material();
        if (!meshLibrary.has(item.meshId())) return;
        if (material.doubleSided) gl.glDisable(GL20.GL_CULL_FACE);
        else gl.glEnable(GL20.GL_CULL_FACE);
        updateWorldMatrices(item.worldTransform());
        pbrShader.setUniformMatrix("u_world", worldMatrix);
        pbrShader.setUniformMatrix("u_normalMatrix", normalMatrix);
        pbrShader.setUniformf("u_baseColor", material.baseColor.r, material.baseColor.g, material.baseColor.b);
        pbrShader.setUniformf("u_alpha", material.baseColor.a);
        pbrShader.setUniformf("u_metallic", material.metallic);
        pbrShader.setUniformf("u_roughness", material.roughness);
        pbrShader.setUniformf("u_emissive", material.emissive.r, material.emissive.g, material.emissive.b);
        pbrShader.setUniformf("u_emissiveIntensity", material.emissiveIntensity);
        pbrShader.setUniformf("u_clearcoat", material.clearcoat);
        pbrShader.setUniformf("u_clearcoatRoughness", material.clearcoatRoughness);
        pbrShader.setUniformf("u_transmission", material.transmission);
        pbrShader.setUniformf("u_sheen", material.sheen);
        meshLibrary.get(item.meshId()).render(pbrShader, GL20.GL_TRIANGLES);
    }

    private void updateWorldMatrices(Transform3D transform) {
        scratchQuaternion.set(transform.rotation.x, transform.rotation.y, transform.rotation.z, transform.rotation.w);
        worldMatrix.idt()
                .translate(transform.position.x, transform.position.y, transform.position.z)
                .rotate(scratchQuaternion)
                .scale(transform.scale.x, transform.scale.y, transform.scale.z);
        normalMatrix.set(worldMatrix);
        normalMatrix.inv();
        normalMatrix.transpose();
    }

    private int effectiveBloomPasses() {
        int passes = Math.max(1, Math.min(quality.bloomIterations(), environment.postProcess.bloomIterations));
        return (passes & 1) == 1 ? passes + 1 : passes;
    }

    private void renderBloomPass() {
        GL20 gl = Gdx.gl;
        int bloomW = bloomA.getWidth();
        int bloomH = bloomA.getHeight();
        gl.glDisable(GL20.GL_DEPTH_TEST);
        gl.glDisable(GL20.GL_BLEND);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDepthMask(false);

        bloomA.begin();
        gl.glViewport(0, 0, bloomW, bloomH);
        gl.glClearColor(0f, 0f, 0f, 1f);
        gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        sceneFbo.getColorBufferTexture().bind(0);
        brightShader.bind();
        brightShader.setUniformi("u_scene", 0);
        brightShader.setUniformf("u_threshold", environment.postProcess.bloomThreshold);
        brightShader.setUniformf("u_knee", environment.postProcess.bloomKnee);
        fullscreenQuad.render(brightShader, GL20.GL_TRIANGLES);
        bloomA.end();

        int passes = effectiveBloomPasses();
        for (int pass = 0; pass < passes; pass++) {
            boolean horizontal = (pass & 1) == 0;
            FrameBuffer source = horizontal ? bloomA : bloomB;
            FrameBuffer target = horizontal ? bloomB : bloomA;
            target.begin();
            gl.glViewport(0, 0, bloomW, bloomH);
            gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            source.getColorBufferTexture().bind(0);
            blurShader.bind();
            blurShader.setUniformi("u_texture", 0);
            blurShader.setUniformf("u_direction", horizontal ? 1f / bloomW : 0f, horizontal ? 0f : 1f / bloomH);
            fullscreenQuad.render(blurShader, GL20.GL_TRIANGLES);
            target.end();
        }
    }

    private void renderCompositePass() {
        GL20 gl = Gdx.gl;
        FrameBuffer.unbind();
        gl.glViewport(0, 0, outputWidth, outputHeight);
        gl.glDisable(GL20.GL_DEPTH_TEST);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDisable(GL20.GL_BLEND);
        gl.glDepthMask(false);
        gl.glClearColor(0f, 0f, 0f, 1f);
        gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        sceneFbo.getColorBufferTexture().bind(0);
        if (bloomPassActive) bloomA.getColorBufferTexture().bind(1);
        else sceneFbo.getColorBufferTexture().bind(1);
        compositeShader.bind();
        compositeShader.setUniformi("u_scene", 0);
        compositeShader.setUniformi("u_bloom", 1);
        compositeShader.setUniformi("u_bloomEnabled", bloomPassActive ? 1 : 0);
        boolean fxaa = environment.postProcess.enabled && environment.postProcess.fxaa && quality.fxaa();
        compositeShader.setUniformi("u_fxaaEnabled", fxaa ? 1 : 0);
        compositeShader.setUniformf("u_bloomIntensity", environment.postProcess.bloomIntensity);
        compositeShader.setUniformf("u_exposure", environment.exposure);
        compositeShader.setUniformf("u_vignette", environment.postProcess.enabled ? environment.postProcess.vignette : 0f);
        compositeShader.setUniformf("u_texel", 1f / sceneWidth, 1f / sceneHeight);
        fullscreenQuad.render(compositeShader, GL20.GL_TRIANGLES);

        gl.glEnable(GL20.GL_DEPTH_TEST);
        gl.glDepthMask(true);
    }

    private int renderOverlay(SpriteRenderQueue overlay) {
        GL20 gl = Gdx.gl;
        gl.glViewport(0, 0, outputWidth, outputHeight);
        gl.glDisable(GL20.GL_DEPTH_TEST);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDepthMask(false);
        gl.glEnable(GL20.GL_BLEND);
        gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        spriteBatch.getProjectionMatrix().setToOrtho2D(0f, 0f, outputWidth, outputHeight);
        spriteBatch.setColor(Color.WHITE);
        spriteBatch.begin();
        for (int i = 0; i < overlay.size(); i++) {
            SpriteItem item = overlay.get(i);
            Color tint = item.tint();
            spriteBatch.setColor(tint.r, tint.g, tint.b, tint.a);
            spriteBatch.draw(whitePixel, item.x(), item.y(), item.width(), item.height());
        }
        spriteBatch.end();
        gl.glDepthMask(true);
        return overlay.drawCalls();
    }

    private void disposeSceneBuffers() {
        if (sceneFbo != null) {
            sceneFbo.dispose();
            sceneFbo = null;
        }
        if (bloomA != null) {
            bloomA.dispose();
            bloomA = null;
        }
        if (bloomB != null) {
            bloomB.dispose();
            bloomB = null;
        }
    }

    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        disposeSceneBuffers();
        if (shadowFbo != null) shadowFbo.dispose();
        meshLibrary.dispose();
        if (fullscreenQuad != null) fullscreenQuad.dispose();
        if (whitePixel != null) whitePixel.dispose();
        if (spriteBatch != null) spriteBatch.dispose();
        if (pbrShader != null) pbrShader.dispose();
        if (shadowShader != null) shadowShader.dispose();
        if (skyShader != null) skyShader.dispose();
        if (brightShader != null) brightShader.dispose();
        if (blurShader != null) blurShader.dispose();
        if (compositeShader != null) compositeShader.dispose();
    }
}
