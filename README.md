# JavaBlocks

**A pure-Java game engine and creation suite that blends Roblox-style accessibility with Godot-style node scenes, signals and plugins — plus an AI game-building copilot powered by your OpenCode subscription.**

JavaBlocks is a working multi-module engine foundation built with **Java 21**, **LibGDX 1.13.1**, **Box2D**, and embedded **H2**. It includes a forward+ PBR renderer, node/ECS runtime, 2D/3D physics, spatial audio, unified input, authoritative multiplayer, a JB Script interpreter, AI/procedural generation tools, an undoable 3D Studio editor, marketplace/economy/social REST backend, mobile/web/desktop export adapters, CLI, tests and benchmarks.

![JavaBlocks Neon Plaza PBR demo](docs/images/neon-plaza-demo.png)

![JavaBlocks Studio dark mode](docs/images/studio.png)

*Studio Dark (default). [Light mode](docs/images/studio-light.png) and a full [UI Guide](docs/UI_GUIDE.md) are included.*

> **Scope note:** Everything in this repository is real, compiling, tested code. Android/iOS/HTML final binaries, cloud hosting, real-money payments and film-grade ray tracing require external SDKs/services and are represented by pure-Java adapters, export staging and honest extension points. See [docs/LIMITATIONS.md](docs/LIMITATIONS.md).

---

## Quick start

Requirements: JDK 21. The Gradle 8.8 wrapper is included.

```bash
cd JavaBlocks

# Run all unit/integration tests
./gradlew test

# Build every module (jars, application distributions)
./gradlew build

# Convenience launcher (builds distributions on first use)
./run.sh                              # Studio
./run.sh model ai "an arcane crystal lantern with a glowing core" --name "Arcane Lantern" --export
./run.sh model doctor                 # check Java, workspace and OpenCode CLI availability

# Run the interactive PBR showcase (arrow keys orbit, +/- zoom, Space auto-orbit, Esc quits)
./gradlew :client-desktop:run --args="demo"

# Run JavaBlocks Studio (live 3D viewport, searchable scene tree, collapsible inspector with
# material chips, coloured console, status bar, toasts, Ctrl+K command palette, light/dark theme,
# play mode, AI panel and the AI Model Creator). Window size automatically fits the current screen.
./gradlew :client-desktop:run --args="studio"

# Run the scripted Studio UI journey (real Scene2D input events, assertions and screenshots)
xvfb-run -a -s "-screen 0 1440x900x24" env LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :client-desktop:uiJourney

# Xbox One controller (USB or Bluetooth) works in both apps:
#   Demo:   right stick orbit, LT/RT zoom, A auto-orbit, X reset view, Menu exit
#   Studio: right stick orbit, LT/RT zoom, A play/resume, Y pause, B stop, View undo, Guide redo
# Full mapping and architecture: docs/CONTROLLER_SUPPORT.md

# Automated demo smoke run with screenshot (works under Xvfb too)
./gradlew :client-desktop:run --args="demo --frames 40 --screenshot /tmp/javablocks-demo.png"

# Start the local REST backend + demo catalog (http://127.0.0.1:8080)
./gradlew :server:run

# Run the benchmark suite
./gradlew :benchmarks:run --args="--out docs/BENCHMARK_RESULTS.md"
```

### Create a game and ask the AI copilot to build with you

The OpenCode integration uses the **locally installed, already-authenticated `opencode` CLI**, so your **OpenCode Go subscription** provides inference. JavaBlocks never asks for or stores an API key.

```bash
# 1. Scaffold a project (scene, sample JB Script, README, project.json AND OpenCode setup)
./gradlew :tools:run --args="new /tmp/MyGame --name \"My Game\""

# 2. Ask AI to add a feature. It receives the project scene and can edit project files.
./gradlew :tools:run --args="ai /tmp/MyGame Add a row of spinning gold coins and a jump script"

# Equivalent from an installed distribution:
#   ./tools/build/install/javablocks/bin/javablocks ai /tmp/MyGame "..."
```

`jb new` writes `opencode.json`, `AGENTS.md` and `.opencode/skills/javablocks/SKILL.md` into the project. In **Studio**, click **AI Help** to open the AI Game Builder window. It streams your request with the current `.jbs` scene as context, runs OpenCode asynchronously in the project directory and displays the answer. `/new <prompt>` starts a fresh OpenCode session. See [docs/OPENCODE_INTEGRATION.md](docs/OPENCODE_INTEGRATION.md).

### Generate a 3D model from a prompt

JavaBlocks also integrates **ModelCreator**: the AI writes a declarative model recipe, JavaBlocks compiles real geometry, scores it against an AAA quality rubric (with an optional critique/refine pass), exports a JavaBlocks bundle and inserts the model into the live Studio scene — while a streaming activity log shows every AI message, tool call, phase and step token/cost next to a running indicator.

```bash
# CLI: generate, score, export (streams live [ai]/[tool]/[step]/[wait]/[model] progress)
./run.sh model ai "a bronze steampunk lantern with a glowing blue core" --name "Steampunk Lantern" --export
./run.sh model list --workspace .
./run.sh model build models/steampunk-lantern.model.json
./run.sh model doctor

# MCP stdio server for interactive OpenCode sessions
./run.sh mcp --workspace .
```

In Studio click **Model AI** (or `Ctrl+K` → **Open AI Model Creator**), describe the model and press **Generate Model with AI**. Reasoning models can take several minutes per pass; the log shows OpenCode events as they arrive plus a 10-second heartbeat while the model is quiet, and **Cancel** stops the run. Artifacts land in `models/<slug>.model.json` and `exports/<slug>/` (OBJ, MTL, `.jbmodel.json`, `.jbs`), and the model is inserted undoably into the scene. Leaving the Model field blank uses your local OpenCode default model. Full guide: [docs/MODEL_CREATOR.md](docs/MODEL_CREATOR.md).

---

## Modules

| Module | Purpose |
|---|---|
| `core` | Node/SceneTree + ECS, typed signals, scene JSON, profiler; forward+ PBR rendering (HDR16F when GL30 is available, PCF shadows, bloom, ACES, FXAA, culling, LOD, sprite batching); Box2D 2D + pure-Java 3D physics; audio mixer/spatial/adaptive music/voice processing; input/action maps/remapping/accessibility + hot-plug `ControllerManager`; pure-Java TCP multiplayer (delta snapshots, prediction/reconciliation, RPC, chat, anti-cheat, matchmaking, zone streaming); JB Script interpreter; A*, FSM, behavior trees; terrain/noise/erosion/scatter |
| `assets` | OBJ importer, PNG/JPEG metadata, pure-Java PNG encoder, procedural textures, atlas packer, versioned `AssetRegistry` with SHA-256 checksums/dependency graph/rollback, `AssetPipeline`, `HotReloadService` |
| `plugins` | Permissioned plugin sandbox, namespaced commands/panels/events, rollback on failure, `ServiceLoader` discovery and a sample tutorial plugin |
| `opencode` | OpenCode CLI client (`opencode run --format json`), NDJSON event parser, session continuation, prompt builder, project scaffolding (`opencode.json`, `AGENTS.md`, skill) |
| `ui` | Procedural design system: `UiPalette`/`UiTheme` tokens (dark default, high-contrast, light), generated icons/rounded nine-patch drawables, `UiSkinBuilder`, styled components, tree view, collapsible sections, status bar, toasts, command palette, dialogs |
| `modelcreator` | AI 3D model creator: recipe DSL + validation/schema, procedural mesh compiler, AAA quality analyzer, JavaBlocks OBJ/MTL/`.jbmodel.json`/`.jbs` exporters, streaming OpenCode client (`AiStreamEvent`, `ModelGenerationListener`), workspace/library/generation services, MCP stdio server and `modelcreator` CLI |
| `marketplace` | H2 persistence, PBKDF2 auth/sessions/roles, JavaBucks wallet/ledger with 70/30 revenue split, catalog/search/recommendations, buyer ratings, moderation queue + text policy + duplicate fingerprinting, friends/messages/parties, AES-GCM cloud saves, analytics summaries |
| `server` | JDK HttpServer REST API over the marketplace services, demo seed data, runnable backend |
| `editor` | Undoable `EditorModel` (hierarchy, inspector, console, isolated play sessions, profiler), LWJGL3 **Studio** built on the `ui` design system with live 3D preview, AI panel, AI Model Creator window and `ModelSceneInstaller`, `StudioWindow` screen-fitting window sizing, and `Lwjgl3GamepadBackend` (GLFW Xbox standard gamepad mapping) |
| `client-desktop` | Runnable desktop launcher: Studio and the interactive Neon Plaza PBR demo |
| `client-android`, `client-ios`, `client-html` | Pure-Java platform adapters (touch controls, Game Center/haptic hooks, WebSocket URL derivation) and honest export profiles for unavailable SDK toolchains |
| `tools` | `jb` CLI: project scaffolding, scene validation, AI prompts, `jb model ...` AI model creator commands, export staging, plugin listing |
| `benchmarks` | Nine deterministic throughput/correctness benchmarks with Markdown report |

Dependency graph and internals: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## What works today

### AAA-oriented rendering pipeline (`core/render`)

`LibGdxSceneRenderer` implements:

- linear HDR scene rendering (`RGBA16F` when the GL30 context is available, RGBA8 fallback);
- metallic/roughness PBR with GGX specular, Smith geometry, Fresnel-Schlick, clearcoat, sheen, transmission, IBL approximation and emissive materials;
- directional sun + up to 8 local point/spot lights and procedural sky with sun disc;
- 3×3 PCF shadow mapping with slope-scaled bias;
- bright-pass + separable Gaussian bloom at half resolution;
- ACES filmic tone mapping, gamma, vignette and edge-directed FXAA composite;
- CPU frustum culling, distance LOD groups, opaque material sorting, back-to-front transparency;
- quality tiers (`LOW`/`MEDIUM`/`HIGH`/`ULTRA`), hardware recommendation and adaptive hysteresis governor;
- batched 2D overlay queue for HUD/2D modes.

The **Neon Plaza** demo exercises this live. On the build machine's AMD Radeon R9 M360 (`radeonsi`, OpenGL 4.6 Core) it holds **60 FPS at the vsync cap with HIGH quality** at 1280×720 — HDR RGBA16F, 12 shadow casters, bloom, ACES and FXAA all enabled. Headless CI smoke runs that force `LIBGL_ALWAYS_SOFTWARE=1` use CPU llvmpipe instead and are much slower (~7–13 FPS); never set that flag for interactive play. The bundled demo screenshot was captured with the Xbox Wireless Controller connected and hardware GL when available.

### Engine foundations

```java
SceneTree tree = new SceneTree();
Node player = new Node("Player").setPosition(2, 0, 0);
player.addToGroup("actors");
player.ready.connect(n -> System.out.println(n.getName() + " is ready"));
tree.setCurrentScene(player);
tree.process(1f / 60f);            // idle + fixed physics step + deferred deletions
```

```java
World world = new World();
Entity e = world.createEntity();
e.set(TransformComponent.TYPE, new TransformComponent());
e.set(VelocityComponent.TYPE, new VelocityComponent());
Query moving = world.query(TransformComponent.TYPE, VelocityComponent.TYPE);
for (Entity entity : moving.refresh()) { /* batch logic */ }
```

Scenes serialize to `.jbs` JSON with node type/name, transforms, groups, process modes and arbitrary properties (mesh, material, script, tags, nested data).

### Physics, audio, input

- **2D:** `PhysicsWorld2D` wraps Box2D (`addBox`, `addCircle`, raycasts, distance/revolute joints, sensors, stepping).
- **3D:** `PhysicsWorld3D` provides boxes/spheres, sweep-and-prune broadphase, impulse/friction/restitution, stacking/sleep, raycasts, and buoyancy/drag with configurable gravity and wave surfaces.
- **Audio:** `AudioMixer` bus hierarchy, `SpatialAudioCalculator` (linear/inverse/logarithmic rolloff, pan, Doppler), `AdaptiveMusic` state crossfades, `VoiceProcessor` noise gate/AGC/limiter, and `LibGdxAudioEngine` for actual playback.
- **Input:** `InputManager` action maps for keyboard/mouse/gamepad/virtual joystick, edge detection, toggle actions, `InputRemapper` (swap/overwrite), `AccessibilitySettings` (colour-blind transforms, inversion, high contrast, UI/text scaling, reduce motion).
- **Xbox One controller:** `ControllerManager` polls up to four slots through a `GamepadBackend`, detects hot-plug/device replacement, emits connect/disconnect/active signals, feeds buttons (edge-detected) and axes into `InputManager`, and dispatches rumble requests. `Lwjgl3GamepadBackend` uses GLFW's standard gamepad layout (A/B/X/Y, View, Menu, Guide, bumpers, sticks, D-pad, triggers normalized to 0..1 with synthesized L2/R2 buttons). Demo and Studio controls, full mapping and extension notes: [docs/CONTROLLER_SUPPORT.md](docs/CONTROLLER_SUPPORT.md).

### Multiplayer

```java
GameServer server = new GameServer(60, 6f, "lobby");
server.replication().registerRpc("echo", (playerId, args) -> "echo:" + args);
server.start(8081);

try (GameClient client = new GameClient("127.0.0.1", 8081, "Explorer")) {
    client.connect();
    client.sendInput(1f, 0f, 90f, 1f / 60f);
    String answer = client.callRpcBlocking("echo", "hello", 2000);
}
```

The integration test runs a real TCP loopback session with two clients: delta replication, prediction/reconciliation replay, RPC, sanitized chat broadcast and disconnect cleanup. `ReplicationServer` flags forged positions, oversized inputs and bad delta-times; `MatchmakingQueue` and `ZoneStreamService` cover matchmaking and seamless asset streaming.

### Scripting, AI and procedural generation

```
func fib(n):
    if n < 2:
        return n
    return fib(n - 1) + fib(n - 2)

for i in range(1, 8):
    host("spawn_mesh", "Orb", "sphere", "gold", i * 1.5, 1, 0)
    print("spawned", i, fib(i))
```

JB Script supports variables, functions/recursion, if/elif/else, while, for-in, break/continue, lists, string operations, 14 built-ins and a host bridge (`spawn`, `spawn_mesh`, `move`, `set_property`, `get_property`, `remove`, `node_exists`). Execution is step-limited. A* pathfinding, finite state machines, behavior trees, Perlin/fBm noise, biome terrain, thermal/hydraulic erosion, terrain meshing and deterministic prop scattering are included.

### JavaBlocks Studio

Studio is rebuilt on the in-house **`ui` design system** (`com.javablocks.ui`) and ships dark mode by
default with a runtime **light mode** toggle (toolbar sun/moon button or command palette). Everything
is generated at runtime — rounded panels, 33 icons, checkboxes, scrollbars — with no external image
or font assets.

- **Branded toolbar** with grouped icon + text actions: New, Save, Undo/Redo, AI Help, Model AI,
  Play/Pause/Stop, command palette, theme toggle and help.
- **Searchable scene tree** with type icons, count badges, selection highlights, chevron
  expand/collapse and full keyboard navigation (arrows + Enter).
- **Collapsible inspector cards**: Node (name, visible toggle), Transform (compact Position /
  Rotation / Scale rows), Appearance (8 material preset chips + custom material field) and Details.
  Apply/revert buttons with validation, error/success toasts and undoable changes; inputs are
  disabled in play mode.
- **Viewport overlay**: mode pill (EDIT MODE / PLAYING / PAUSED), orbit/zoom hint, Reset View, and
  shortcuts hint over the live PBR preview.
- **Coloured console** with INFO/COMMAND/WARN/ERROR styles, live output filter, Clear button and
  command history (`Up`/`Down`).
- **Status bar** with tone-coloured messages, scene stats, FPS pill (green/amber/red), controller
  pill and mode pill.
- **Toasts** (auto-dismissing, stacked bottom-left of the viewport) for save, undo/redo, play/pause/
  stop, add/delete, apply, console clear, controller connection and AI results.
- **Command palette** (`Ctrl+K` or toolbar search button): fuzzy search over New/Save, playback,
  undo/redo, add cube/sphere, delete, reset camera, toggle light/dark theme, AI window, clear console
  and shortcuts.
- **Keyboard shortcuts**: `Ctrl+S` save, `Ctrl+N` new scene, `Ctrl+Z` / `Ctrl+Y` (or
  `Ctrl+Shift+Z`) undo/redo, `Ctrl+I` AI panel, `F1` help dialog, `Delete` delete node.
- **Themed AI Game Builder window** wired to OpenCode with prompt placeholder, auto-approve option,
  status line, async request handling, response scroller and toast/console feedback.
- **AI Model Creator window** (`Model AI` toolbar button or command palette **Open AI Model
  Creator**): prompt/name/model fields (blank model = the local OpenCode default model), AAA
  critique+refine toggle, animated running spinner + phase label + progress bar + elapsed time +
  token/cost totals, a **Cancel** button that kills the running OpenCode process, a colour-coded
  streaming live log of every AI message/reasoning chunk, tool call, step token/cost, retry, error,
  heartbeat wait tick and quality/save/export milestone, plus a model library, quality report and
  **Add Selected to Scene**. Generated models are auto-exported to `exports/<slug>/`, registered as
  `MeshData` groups + PBR materials and inserted undoably into the live scene. Previously exported
  bundles are registered at Studio startup. See [docs/MODEL_CREATOR.md](docs/MODEL_CREATOR.md).
- **Play mode** runs an **isolated clone** of the scene and executes attached JB Scripts; editing is
  locked while playing. Plugins are loaded through `ServiceLoader`.
- **Fits the screen**: `StudioWindow` clamps the initial size to the usable desktop area (e.g.
  1440×801 client area on a 1600×900 display, smaller on 768p/720p laptops) and the console height
  adapts to window height.
- Headless `EditorModel` is fully tested; the UI library has GL-free model/theme/mask tests and
  Studio has an end-to-end scripted UI journey (`./gradlew :client-desktop:uiJourney`) covering 135
  assertions (including viewport mouse-wheel zoom and a fake streaming AI model generation) and 16 screenshots. See
  [docs/UI_GUIDE.md](docs/UI_GUIDE.md).

### Marketplace, economy, social and backend API

- 70% creator / 30% platform split with atomic purchases (wallet debit, creator credit, purchase row and download count in one transaction).
- JavaBucks signup bonus and append-only transaction ledger; insufficient funds and duplicate purchases roll back cleanly.
- PBKDF2-HMAC-SHA256 (120k iterations by default), 24-hour bearer sessions, role checks, bootstrap admin.
- Catalog only exposes approved listings; text policy auto-rejects prohibited listings; moderation queue supports approve/reject; SHA-256 duplicate fingerprints.
- Friends, mutual-request auto-accept, blocks, sanitized messages, parties (max 8, leader transfer/disband).
- Cloud saves encrypted with AES-256-GCM at rest, versioned per player/slot.
- Analytics ingestion and dashboard summary (events, unique players, sessions, crashes, average session length).
- REST API covered by an end-to-end HttpServer test (`/api/health`, `/api/auth/*`, `/api/me`, `/api/marketplace/*`, `/api/moderation/*`, `/api/social/*`, `/api/cloud/saves`, `/api/analytics/*`).

Run `./gradlew :server:run`, then log in with demo users `admin`, `creator`, `player` (password `javablocks123`).

### Assets, plugins and CLI

- OBJ (including quads/negative indices), PNG/JPEG metadata, PNG encoding, procedural textures (checker, grid, bricks, noise, radial, marble), atlas packing with padding/bounds guarantees.
- Resource versions, checksums, dependency graph, topological load order, cycle/missing-dependency errors, rollback and hot-reload events (successful reload invalidates dependents; failed reload preserves the previous asset).
- Controlled plugins with per-plugin permissions and failure rollback; the sample `SampleTutorialPlugin` registers a greeting command and welcome panel.
- `jb new`, `jb validate`, `jb ai`, `jb model ...` (AI 3D model creator: `ai`/`generate`, `list`,
  `build`, `export`, `schema`, `doctor`, `new`, `mcp`), `jb export`, `jb plugins`, `jb version`.

---

## Documentation

- [Architecture and diagrams](docs/ARCHITECTURE.md)
- [Phased build guide (phases 1–5, code examples)](docs/PHASES.md)
- [Tutorials for beginners](docs/TUTORIALS.md)
- [OpenCode AI integration](docs/OPENCODE_INTEGRATION.md)
- [AI Model Creator (ModelCreator integration)](docs/MODEL_CREATOR.md)
- [UI library and design system guide](docs/UI_GUIDE.md)
- [Xbox One controller support](docs/CONTROLLER_SUPPORT.md)
- [Verification record](docs/VERIFICATION.md)
- [Benchmark results](docs/BENCHMARK_RESULTS.md)
- [Limitations and honest non-goals](docs/LIMITATIONS.md)

## Testing

`./gradlew test` runs the JUnit 5 suites across all modules. Highlights:

- core: math/signals/nodes/ECS/serialization, render pipeline logic, Box2D + custom 3D physics, audio, input, real TCP multiplayer, JB Script, A*/FSM/behavior trees, procedural terrain/erosion/scatter;
- assets and plugins: importer/encoder/atlas/versioning/hot reload, ServiceLoader sample plugin, sandbox/rollback;
- opencode: NDJSON parsing, session continuation, failure/timeout/missing binary, scaffold and prompt context with a fake executable;
- modelcreator: recipe format/validation/schema, mesh compiler + quality analyzer, JavaBlocks exporters, MCP stdio server, OpenCode streaming/phase events (incl. heartbeat and cancellation of quiet runs), workspace/generation services, CLI streaming log + `--json` separation (11 suites, 57 tests);
- marketplace/server: H2 services and full REST round-trip (auth → listing → moderation → purchase → rating → social → cloud save → analytics);
- ui: palette contrast for dark/high-contrast/light, WCAG math, all 33 icon masks, rounded/outline masks, rounded pixmap pixels, tree expand/collapse/filter/selection/navigation, toast expiry/capacity/dismissal, command palette fuzzy ranking/navigation/execution/validation;
- editor: undo/redo, inspector, console, isolated play mode, plugin scripts, `ModelSceneInstaller` (mesh/material registration, PBR mapping, node tree, bundle loading), Studio theme normalization and screen-fitting window bounds;
- clients/tools/benchmarks: touch controls, WebSocket URLs, CLI scaffolding/export/AI with stub clients, `jb model` delegation/streaming, benchmark correctness; `:client-desktop:uiJourney` drives Studio through real Scene2D mouse/key events — including a fake streaming model generation, live log/indicator checks, auto-export and scene insertion — and captures screenshots.

## License

MIT — see [LICENSE](LICENSE).
