package com.javablocks.desktop;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.javablocks.core.input.ControllerManager;
import com.javablocks.core.input.InputManager;
import com.javablocks.core.input.InputMap;
import com.javablocks.core.node.Node;
import com.javablocks.core.node.SceneTree;
import com.javablocks.core.render.LibGdxSceneRenderer;
import com.javablocks.core.render.Light;
import com.javablocks.core.render.LightingEnvironment;
import com.javablocks.core.render.MaterialLibrary;
import com.javablocks.core.render.PbrMaterial;
import com.javablocks.core.render.QualitySettings;
import com.javablocks.core.render.QualityTier;
import com.javablocks.editor.input.Lwjgl3GamepadBackend;

/**
 * Runnable JavaBlocks showcase: a live forward+ PBR scene with HDR/bloom/ACES, PCF shadows, local
 * colored lights, glass/emissive/metallic materials and animated orbiters. Keyboard: arrows orbit,
 * +/- zoom, Space auto-orbit, Esc exit. Xbox One controller: right stick orbit, LT/RT zoom,
 * A auto-orbit toggle, X reset camera, Menu/Start exit. Supports automated smoke runs through
 * {@code --frames N --screenshot path}.
 */
public final class JavaBlocksDemo extends ApplicationAdapter {
    private final int maxFrames;
    private final String screenshotPath;

    private SceneTree tree;
    private Node sceneRoot;
    private Node goldOrb;
    private Node orbiters;
    private LightingEnvironment environment;
    private MaterialLibrary materials;
    private LibGdxSceneRenderer renderer;
    private PerspectiveCamera camera;
    private SpriteBatch hudBatch;
    private BitmapFont hudFont;
    private ControllerManager controllers;
    private InputManager gamepadInput;
    private String controllerStatus = "none - plug in an Xbox One controller (USB or Bluetooth)";

    private float elapsed;
    private float yaw = 32f;
    private float elevation = 23f;
    private float distance = 14f;
    private boolean autoOrbit = true;
    private boolean screenshotSaved;
    private int frameCount;

    public JavaBlocksDemo(int maxFrames, String screenshotPath) {
        this.maxFrames = maxFrames;
        this.screenshotPath = screenshotPath;
    }

    @Override
    public void create() {
        buildMaterials();
        buildEnvironment();
        buildScene();

        camera = new PerspectiveCamera(50f, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        camera.near = 0.1f;
        camera.far = 320f;

        renderer = new LibGdxSceneRenderer(environment, materials, QualitySettings.forTier(QualityTier.HIGH));
        renderer.setShadowFocus(0f, 0.8f, 0f);
        environment.postProcess.bloomIntensity = 0.95f;
        environment.postProcess.bloomThreshold = 0.88f;
        environment.postProcess.bloomIterations = 4;
        environment.postProcess.vignette = 0.30f;

        hudBatch = new SpriteBatch();
        hudFont = new BitmapFont();
        hudFont.getData().setScale(1.05f);

        gamepadInput = new InputManager(InputMap.defaultMap());
        controllers = new ControllerManager(new Lwjgl3GamepadBackend());
        controllers.controllerConnected.connect(device -> {
            controllerStatus = "connected - " + device.displayName();
            System.out.println("JavaBlocks demo controller connected: " + device.displayName() + " (slot " + device.slot()
                    + (device.guid().isBlank() ? "" : ", guid " + device.guid()) + ")");
        });
        controllers.controllerDisconnected.connect(device -> {
            controllerStatus = "none - " + device.displayName() + " disconnected";
            System.out.println("JavaBlocks demo controller disconnected: " + device.displayName());
        });
        updateCamera();
    }

    private void resetCamera() {
        yaw = 32f;
        elevation = 23f;
        distance = 14f;
        autoOrbit = true;
    }

    private void buildMaterials() {
        materials = MaterialLibrary.withDefaults();
        materials.register(new PbrMaterial("plaza")
                .baseColor(0.085f, 0.10f, 0.15f).metallic(0.25f).roughness(0.34f).reflectance(0.65f).clearcoat(0.4f, 0.12f));
        materials.register(new PbrMaterial("patina").baseColor(0.20f, 0.42f, 0.46f).metallic(0.85f).roughness(0.42f));
        materials.register(new PbrMaterial("ruby").baseColor(0.9f, 0.08f, 0.12f).metallic(0.0f).roughness(0.12f)
                .clearcoat(1f, 0.04f).reflectance(0.9f));
        materials.register(PbrMaterial.neon("neon_gold", 1.0f, 0.72f, 0.22f));
    }

    private void buildEnvironment() {
        environment = new LightingEnvironment();
        environment.getSun().direction.set(-0.48f, -0.80f, -0.36f).normalize();
        environment.getSun().intensity(3.5f).color(1.0f, 0.91f, 0.80f);
        environment.sunlightIntensity = 3.5f;
        environment.ambientIntensity = 0.20f;
        environment.iblIntensity = 1.10f;
        environment.exposure = 1.12f;
        environment.skyColor.set(0.018f, 0.032f, 0.105f, 1f);
        environment.horizonColor.set(0.37f, 0.29f, 0.55f, 1f);
        environment.groundColor.set(0.025f, 0.028f, 0.045f, 1f);
        environment.fogEnabled = true;
        environment.fogColor.set(0.24f, 0.22f, 0.40f, 1f);
        environment.fogDensity = 0.0075f;
        environment.postProcess.bloom = false;
        environment.postProcess.fxaa = false;
        environment.shadows.enabled = false;
        environment.postProcess.bloomThreshold = 0.88f;
        environment.postProcess.bloomIntensity = 0.95f;
        environment.postProcess.bloomIterations = 4;
        environment.postProcess.vignette = 0.30f;

        environment.add(Light.point(3.6f, 2.2f, -1.8f, 13f).color(0.08f, 0.82f, 1.0f).intensity(28f).castShadows(false));
        environment.add(Light.point(-3.4f, 1.9f, 2.6f, 12f).color(1.0f, 0.12f, 0.62f).intensity(26f).castShadows(false));
        environment.add(Light.point(0f, 3.4f, 4.8f, 10f).color(1.0f, 0.68f, 0.30f).intensity(14f).castShadows(false));
    }

    private void buildScene() {
        tree = new SceneTree();
        sceneRoot = new Node("Neon Plaza");
        tree.setCurrentScene(sceneRoot);

        addMesh("PlazaFloor", "plane", "plaza", 0f, 0f, 0f, 22f, 1f, 22f, false);
        addMesh("Pedestal", "cylinder", "brushed_steel", 0f, 0.32f, 0f, 3.4f, 0.64f, 3.4f, true);
        addMesh("InlayRingBase", "cylinder", "cobalt_plastic", 0f, 0.67f, 0f, 2.2f, 0.08f, 2.2f, false);
        goldOrb = addMesh("KineticGold", "sphere", "gold", 0f, 2.25f, 0f, 2.35f, 2.35f, 2.35f, true);

        addMesh("TowerWest", "cylinder", "cobalt_plastic", -7.0f, 2.6f, -5.8f, 2.4f, 5.2f, 2.4f, true);
        addMesh("TowerEast", "cube", "concrete", 7.0f, 1.8f, -5.8f, 3.6f, 3.6f, 3.6f, true);
        addMesh("NeonMarquee", "cube", "neon_magenta", 0f, 3.9f, -8.2f, 9.5f, 0.42f, 0.9f, false);
        addMesh("CyanBeacon", "cylinder", "neon_cyan", 7.0f, 4.4f, -5.8f, 0.7f, 2.4f, 0.7f, false);
        addMesh("PatinaCone", "cone", "patina", 4.2f, 1.2f, 5.2f, 2.0f, 2.4f, 2.0f, true);
        addMesh("RubyCone", "cone", "ruby", -4.4f, 1.1f, 4.8f, 1.8f, 2.2f, 1.8f, true);
        addMesh("GlassMonument", "sphere", "glass", -4.6f, 1.5f, -1.4f, 2.6f, 2.6f, 2.6f, false);
        addMesh("SteelMarker", "cylinder", "brushed_steel", 4.8f, 1.7f, 1.6f, 0.9f, 3.4f, 0.9f, true);

        orbiters = new Node("Orbiters").setPosition(0f, 2.7f, 0f);
        String[] orbitMaterials = {"cobalt_plastic", "neon_cyan", "glass", "brushed_steel", "neon_magenta", "neon_gold"};
        String[] orbitMeshes = {"cube", "sphere", "cube", "sphere", "cube", "sphere"};
        for (int i = 0; i < 6; i++) {
            float angle = i * MathUtils.PI2 / 6f;
            float radius = 4.6f;
            float scale = i % 2 == 0 ? 0.85f : 0.62f;
            Node orbiter = new Node("Orbiter" + i)
                    .setPosition(MathUtils.cos(angle) * radius, MathUtils.sin(angle * 2f) * 0.35f, MathUtils.sin(angle) * radius)
                    .setScale(scale, scale, scale);
            orbiter.setProperty("mesh", orbitMeshes[i]);
            orbiter.setProperty("material", orbitMaterials[i]);
            orbiters.addChild(orbiter);
        }
        sceneRoot.addChild(orbiters);
    }

    private Node addMesh(String name, String mesh, String material, float x, float y, float z,
                         float sx, float sy, float sz, boolean castShadows) {
        Node node = new Node(name).setPosition(x, y, z).setScale(sx, sy, sz);
        node.setProperty("mesh", mesh);
        node.setProperty("material", material);
        node.setProperty("castShadows", castShadows);
        sceneRoot.addChild(node);
        return node;
    }

    private void updateCamera() {
        float yawRad = yaw * MathUtils.degreesToRadians;
        float elevRad = elevation * MathUtils.degreesToRadians;
        camera.position.set(
                MathUtils.cos(elevRad) * MathUtils.sin(yawRad) * distance,
                1.9f + MathUtils.sin(elevRad) * distance,
                MathUtils.cos(elevRad) * MathUtils.cos(yawRad) * distance);
        camera.lookAt(0f, 1.9f, 0f);
        camera.up.set(0f, 1f, 0f);
        camera.update();
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        elapsed += delta;
        frameCount++;

        if (Gdx.input.isKeyPressed(Input.Keys.LEFT)) { yaw -= delta * 70f; autoOrbit = false; }
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT)) { yaw += delta * 70f; autoOrbit = false; }
        if (Gdx.input.isKeyPressed(Input.Keys.UP)) elevation = MathUtils.clamp(elevation + delta * 40f, 6f, 75f);
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) elevation = MathUtils.clamp(elevation - delta * 40f, 6f, 75f);
        if (Gdx.input.isKeyPressed(Input.Keys.EQUALS) || Gdx.input.isKeyPressed(Input.Keys.PLUS)) distance = MathUtils.clamp(distance - delta * 8f, 6f, 32f);
        if (Gdx.input.isKeyPressed(Input.Keys.MINUS)) distance = MathUtils.clamp(distance + delta * 8f, 6f, 32f);
        if (Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) autoOrbit = !autoOrbit;
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) Gdx.app.exit();

        // Xbox One controller through the shared InputManager action layer.
        controllers.poll(gamepadInput);
        gamepadInput.update();
        float padYaw = gamepadInput.getActionStrength("LookRight") - gamepadInput.getActionStrength("LookLeft");
        float padElevation = gamepadInput.getActionStrength("LookUp") - gamepadInput.getActionStrength("LookDown");
        float padZoom = gamepadInput.getActionStrength("ZoomIn") - gamepadInput.getActionStrength("ZoomOut");
        if (Math.abs(padYaw) > 0.001f || Math.abs(padElevation) > 0.001f) {
            yaw += padYaw * delta * 115f;
            elevation = MathUtils.clamp(elevation + padElevation * delta * 75f, 6f, 75f);
            autoOrbit = false;
        }
        if (Math.abs(padZoom) > 0.001f) distance = MathUtils.clamp(distance - padZoom * delta * 9f, 6f, 32f);
        if (gamepadInput.isActionJustPressed("Jump")) {
            autoOrbit = !autoOrbit;
            controllers.rumble(0.35f, 0.65f, 120);
        }
        if (gamepadInput.isActionJustPressed("Interact")) {
            resetCamera();
            controllers.rumble(0.25f, 0.45f, 90);
        }
        if (gamepadInput.isActionJustPressed("Pause")) Gdx.app.exit();
        if (autoOrbit) yaw += delta * 7.5f;

        goldOrb.setPosition(0f, 2.25f + MathUtils.sin(elapsed * 1.6f) * 0.22f, 0f);
        goldOrb.setRotationEuler(0f, elapsed * 28f, 0f);
        orbiters.setRotationEuler(0f, elapsed * 24f, 0f);
        for (int i = 0; i < orbiters.getChildCount(); i++) {
            Node orbiter = orbiters.getChild(i);
            orbiter.setRotationEuler(elapsed * 40f * (i % 2 == 0 ? 1 : -1), elapsed * 60f, 0f);
        }

        updateCamera();
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Gdx.gl.glViewport(0, 0, width, height);
        renderer.render(sceneRoot, camera, width, height, null);

        hudBatch.getProjectionMatrix().setToOrtho2D(0f, 0f, width, height);
        hudBatch.begin();
        hudFont.setColor(1f, 0.82f, 0.45f, 1f);
        hudFont.draw(hudBatch, "JAVABLOCKS  |  NEON PLAZA", 22f, height - 20f);
        hudFont.setColor(0.78f, 0.86f, 1f, 1f);
        hudFont.draw(hudBatch, "Forward+ PBR  HDR  PCF shadows  Bloom  ACES  FXAA", 22f, height - 44f);
        String stats = String.format(java.util.Locale.ROOT,
                "FPS %d   |   %d meshes drawn, %d culled   |   %d shadow casters   |   %s   |   %s",
                Gdx.graphics.getFramesPerSecond(), renderer.stats().renderedMeshes(), renderer.stats().culledMeshes(),
                renderer.stats().shadowCasters(), renderer.stats().hdrFramebuffer() ? "RGBA16F HDR" : "RGBA8",
                renderer.stats().quality());
        hudFont.draw(hudBatch, stats, 22f, 76f);
        hudFont.setColor(0.65f, 0.72f, 0.85f, 1f);
        hudFont.draw(hudBatch, "Keyboard: Arrows orbit   +/- zoom   Space auto-orbit (" + (autoOrbit ? "on" : "off") + ")   Esc exit", 22f, 54f);
        hudFont.setColor(0.55f, 0.9f, 0.72f, 1f);
        hudFont.draw(hudBatch, "Xbox One: " + controllerStatus + "  |  Right stick orbit, LT/RT zoom, A auto-orbit, X reset, Menu exit", 22f, 32f);
        hudBatch.end();

        if (maxFrames > 0 && frameCount == Math.min(20, Math.max(1, maxFrames))) {
            System.out.println("JavaBlocks demo GL: " + Gdx.gl.glGetString(GL20.GL_VENDOR) + " | "
                    + Gdx.gl.glGetString(GL20.GL_RENDERER) + " | " + Gdx.gl.glGetString(GL20.GL_VERSION));
            System.out.println("JavaBlocks demo: " + renderer.stats());
        }
        if (maxFrames >= 90 && frameCount == 90) {
            System.out.println("JavaBlocks demo at frame 90: fps=" + Gdx.graphics.getFramesPerSecond() + " " + renderer.stats());
        }
        if (screenshotPath != null && !screenshotSaved && frameCount >= Math.min(20, Math.max(1, maxFrames))) {
            screenshotSaved = true;
            saveScreenshot(width, height);
        }
        if (maxFrames > 0 && frameCount >= maxFrames) {
            Gdx.app.exit();
        }
    }

    private void saveScreenshot(int width, int height) {
        try {
            Gdx.gl.glFinish();
            Pixmap raw = Pixmap.createFromFrameBuffer(0, 0, width, height);
            // glReadPixels returns the bottom row first; flip rows for a top-down PNG.
            Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) pixmap.drawPixel(x, y, raw.getPixel(x, height - 1 - y));
            }
            raw.dispose();
            java.io.File file = new java.io.File(screenshotPath);
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            PixmapIO.writePNG(Gdx.files.absolute(file.getAbsolutePath()), pixmap);
            pixmap.dispose();
            System.out.println("JavaBlocks demo screenshot saved: " + file.getAbsolutePath());
        } catch (RuntimeException e) {
            System.err.println("Demo screenshot failed: " + e.getMessage());
        }
    }

    @Override
    public void dispose() {
        if (controllers != null) controllers.close();
        if (renderer != null) renderer.dispose();
        if (hudBatch != null) hudBatch.dispose();
        if (hudFont != null) hudFont.dispose();
    }
}
