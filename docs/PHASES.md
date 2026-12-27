# JavaBlocks — Phased Implementation Guide

JavaBlocks was built in five vertical phases inside one Gradle multi-project. Each phase produced compiling code, JUnit tests and a usable artefact. This guide explains what was built, how to use it and what remains an extension point.

---

## Phase 0 — Multi-module Gradle build

**Modules:** `core, assets, plugins, opencode, marketplace, server, editor, client-desktop, client-android, client-ios, client-html, tools, benchmarks`.

```groovy
// settings.gradle
include 'core', 'assets', 'plugins', 'opencode', 'marketplace', 'server',
        'editor', 'client-desktop', 'client-android', 'client-ios',
        'client-html', 'tools', 'benchmarks'
```

Gradle 8.8 wrapper, Java 21 toolchain, version catalog (`gradle/libs.versions.toml`), parallel/cached builds. LibGDX 1.13.1 (core, LWJGL3 backend, Box2D, headless test backend) and H2 2.3.232 are the only runtime dependencies; JUnit 5.11.4 is test-only.

**Try it:** `./gradlew projects`, `./gradlew build`.

---

## Phase 1 — Core foundations

### 1.1 Nodes, signals and scene trees

```java
SceneTree tree = new SceneTree();
Node arena = new Node("Arena").setPosition(0, 0, 0);
Node crate = new Node("Crate").setPosition(2, 1, 0).setScale(2, 2, 2);
crate.setProperty("mesh", "cube").setProperty("material", "gold");
crate.addToGroup("physics");
crate.ready.connect(node -> System.out.println(node.getName() + " ready"));
arena.addChild(crate);
tree.setCurrentScene(arena);
tree.process(1f / 60f);
```

- `root → Arena → Crate` lifecycle: `treeEntered` → `_enterTree` → children … → `_ready` (children first) → `ready` signal.
- Global transforms compose parent position/rotation/scale; change the parent and child globals update lazily.
- `queueFree()` defers to frame end; `free()` is immediate; groups are indexed by `SceneTree`.
- Process modes include `ALWAYS` (runs while paused), fixed-step `PHYSICS`, variable `IDLE`, `DISABLED` and `INHERIT`.

### 1.2 ECS

```java
World world = new World();
Entity e = world.createEntity();
e.set(TransformComponent.TYPE, new TransformComponent(0, 0, 0));
VelocityComponent velocity = new VelocityComponent();
velocity.linear.set(3, 0, 0);
e.set(VelocityComponent.TYPE, velocity);

world.addSystem(new EntitySystem() {
    final Query query = world.query(TransformComponent.TYPE, VelocityComponent.TYPE);
    @Override public void update(World w, float dt) {
        for (Entity entity : query.refresh()) {
            entity.require(TransformComponent.TYPE).local.position
                  .addScaled(entity.require(VelocityComponent.TYPE).linear, dt);
        }
    }
});
world.update(1f / 60f);
```

Entity ids are recycled with monotonically increasing generations; stale handles fail `isAlive()`. Components live in dense id-indexed stores. Nodes expose their ECS entity via `node.getEntity()`.

### 1.3 Serialization and profiling

`SceneSerializer.save(Path, Node, NodeRegistry)` writes pretty `.jbs` JSON. Profiles use `Profiler.start/stop` or `record` + `endFrame`; `report()` prints average/last/peak per section.

### 1.4 Rendering (AAA-oriented pipeline)

```java
MaterialLibrary materials = MaterialLibrary.withDefaults();
LightingEnvironment env = new LightingEnvironment();
env.getSun().direction.set(-0.5f, -0.8f, -0.35f).normalize();
env.add(Light.point(3, 2, -1, 12).color(0.1f, 0.8f, 1f).intensity(24));

LibGdxSceneRenderer renderer = new LibGdxSceneRenderer(env, materials, QualitySettings.forTier(QualityTier.HIGH));
renderer.setShadowFocus(0, 0.8f, 0);
renderer.render(sceneRoot, camera, width, height, null);
```

- HDR `RGBA16F` FBO when GL30 is active (desktop launcher requests GL 3.3); RGBA8 fallback otherwise.
- GGX metallic/roughness PBR + clearcoat/sheen/transmission, directional shadow map with 3×3 PCF, bloom, ACES, FXAA, sky shader.
- `RenderQueue` culls via `Frustum`, selects LODs, sorts opaque by material/mesh and transparent back-to-front.
- `QualitySettings` and `AdaptiveQualityManager` drive tier selection/hysteresis.
- `SpriteRenderQueue` handles culling/layer ordering/batching for 2D overlays.

Run the showcase: `./gradlew :client-desktop:run --args="demo"`.

### 1.5 Physics, audio and input

- `PhysicsWorld2D`: Box2D bodies, shapes, fixtures, sensors, raycasts, joints.
- `PhysicsWorld3D`: boxes/spheres, sweep-and-prune, impulses/friction/restitution, sleep, raycasts, fluid buoyancy, custom gravity.
- `AudioMixer` (Master→Music/SFX/Voice/UI), `SpatialAudioCalculator` (attenuation/pan/Doppler), `AdaptiveMusic` crossfades, `VoiceProcessor` (gate/AGC/limiter), `LibGdxAudioEngine`.
- `InputManager` actions for keyboard/mouse/gamepad/virtual joystick/touch, just-pressed/released edges, toggle actions; `InputRemapper` SWAP/OVERWRITE; `AccessibilitySettings`.

### 1.6 Networking, scripting and AI

```java
GameServer server = new GameServer(60, 6f, "lobby");
server.start(8081);
GameClient client = new GameClient("127.0.0.1", 8081, "Ada");
client.connect();
client.sendInput(1, 0, 90, 1f / 60f);
client.replication().localPosition();               // predicted immediately
client.callRpcBlocking("ping", "", 2000);           // "pong"
```

- TCP framing/protocol in `Protocol`; authoritative `ReplicationServer`; `ReplicationClient` prediction/replay; `MatchmakingQueue`; `ZoneStreamService`.
- Anti-cheat: input length normalization, delta-time clamping, claimed-displacement validation, violation counter and flag threshold.
- JB Script: indentation language with functions/recursion, loops, lists, built-ins, `SceneScriptHost`, step budget.
- AI toolkit: A* (`NavigationGrid`), `StateMachine`, `BehaviorTree`, `PerlinNoise`, terrain/biomes, thermal & hydraulic erosion, prop scattering.

---

## Phase 2 — Editor basics

`EditorModel` is the headless Studio core; `StudioApplication` binds it to Scene2D.ui.

```java
EditorModel model = new EditorModel(NodeRegistry.defaultRegistry());
Node cube = model.addMeshNode("Crate", "cube", "gold", 1, 2, 3);
model.setPosition(cube, 4, 2, 3);
model.setProperty(cube, "material", "neon_cyan");
model.undo();
model.addNode(cube, new Node("Lid").setPosition(0, 0.6f, 0));
model.saveScene(Path.of("scenes/arena.jbs"));
model.play();                        // isolated clone
model.stepPlay(1f / 60f);
model.stopPlay();
```

- Undo/redo commands: add, remove (preserves index and instance), move/reorder, rename, transform, visibility, process mode, set/remove property.
- Validation: unique sibling names, scene-root protection, no edits during play, selection moved to parent on delete.
- Console: `spawn`, `delete`, `rename`, `select`, `play`, `pause`, `stop`, `save`, `load`, `stats`, `help`, `clear`.
- Play mode serializes the edited scene, builds a fresh `SceneTree`, runs top-level `script` properties through `SceneScriptHost`, ticks at 60 Hz and feeds `Profiler`.
- Studio UI: live 3D viewport, scene tree, inspector, console, toolbar (New/Save/Undo/Redo/AI Help/Play/Pause/Stop), starter showcase scene, plugin loading.

Screenshot: `docs/images/studio.png` (captured under Xvfb with software rendering).

---

## Phase 3 — Multiplayer, social and collaboration features

Implemented:

- Real TCP game server/client (two clients in the integration test), delta snapshots, RPC, sanitized chat relay, prediction/reconciliation, matchmaking, zone streaming and anti-cheat.
- Social backend: friend requests (idempotent, mutual auto-accept), blocks that remove friendships and stop messages, sanitized private messages, parties with leadership transfer/disband.
- Cloud saves (AES-GCM encrypted at rest, versioned, per-player), analytics events and dashboard summaries.
- Hot reload events: `HotReloadService.notifyChanged(path, bytes)` preserves dependencies and notifies dependents; failures keep old content.

Real-time multi-user **scene editing** (live cursors/CRDT) and voice transport are not implemented; the plugin/event bus, hot reload, room/RPC layer, cloud saves and social graph are the building blocks. Voice capture is an interface (`VoiceCapture`) with processing ready; transport/moderation of audio streams remains an extension point.

---

## Phase 4 — Marketplace, publishing and monetization

```java
AuthService auth = new AuthService(db, new PasswordHasher(1000));
EconomyService economy = new EconomyService(db);
MarketplaceService market = new MarketplaceService(db, economy);
ModerationService moderation = new ModerationService(db, market);

User creator = auth.register("maya", "password123", "Maya").user();
User buyer = auth.register("alex", "password123", "Alex").user();
var listing = market.createListing(creator.id(), "Neon Blade", "Glowing sword", "Weapons", "MODEL", 199, "neon,sword");
var item = moderation.submitListing(listing.id(), creator.id());
moderation.moderate(item.id(), adminId, true, "great");
var receipt = market.purchase(listing.id(), buyer.id());   // creator +139, platform 60
```

- 70/30 split with integer math (`creatorShare = price * 70 / 100`), atomic transaction rollback on insufficient funds/duplicate purchase.
- Buyer-only rating upsert (1–5), average recomputed in SQL.
- Catalog search by text/category/type/max price/min rating; sorts newest, price, rating, downloads, trending.
- Recommendations use purchase category/tag affinity plus rating/popularity.
- Moderation queue + auto-reject for prohibited terms + SHA-256 duplicate fingerprint registry.
- REST API in `ApiServer` (sessions, wallet history, everything above, social, cloud, analytics).
- Export staging in `jb export <platform> <project>` copies the project bundle and writes `export-manifest.json` with platform backend/toolchain notes; native binaries require external SDKs.

Run backend: `./gradlew :server:run` → `GET http://127.0.0.1:8080/api/health`.

---

## Phase 5 — Polish, security, extendability and AI copilot

- **Plugins:** `PluginManager` with permission-scoped `PluginContext`, guarded data directories, namespaced commands/panels, event subscriptions cleaned on unload, rollback on load failure and ServiceLoader discovery (`META-INF/services/com.javablocks.plugins.Plugin`).
- **Assets:** OBJ/PNG/JPEG import, PNG encoder, procedural textures, atlas packing, checksums/version history/rollback/hot reload.
- **AI copilot (OpenCode):** `opencode` module invokes the user's local `opencode` CLI (`opencode run --format json`), parses NDJSON events, keeps session ids, builds scene-aware prompts and scaffolds project config/skill. Studio has an async AI Help window; `jb ai` does the same from the terminal.
- **CLI:** `jb new`, `validate`, `ai`, `export`, `plugins`, `version`.
- **Benchmarks:** 9 workloads with correctness assertions (`docs/BENCHMARK_RESULTS.md`).
- **Testing:** every subsystem has JUnit tests, including a real TCP loopback session, HTTP API round-trip, GL runtime smoke screenshots under Xvfb and deterministic benchmarks.

### Deliberate non-goals / extensions

See [LIMITATIONS.md](LIMITATIONS.md): full cloud deployment, real-money payments, production anti-cheat, full FBX/GLTF/skeletal animation, GraalVM JS, deferred rendering/SSAO/SSR/volumetric GI, Android/iOS/GWT native packaging, and a full CRDT collaborative editor are outside this offline pure-JVM deliverable.
