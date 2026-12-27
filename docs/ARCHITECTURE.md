# JavaBlocks Architecture

## 1. Module graph

```
                           ┌──────────────────────────────┐
                           │            client-*          │
                           │ desktop │ android │ ios │ html│
                           └────┬─────────┬───────┬─────┬──┘
                                │         └───────┴─────┘
                                ▼                 (pure adapters + export metadata)
        ┌───────────┐     ┌───────────┐     ┌──────────┐
        │  editor   │────▶│   assets  │     │  plugins │
        │ (Studio)  │     └─────┬─────┘     └────┬─────┘
        └─┬───┬───┬─┘           │                │
          │   │   └─────────────┼────────────────┘
          │   └────────────┐    ▼
          ▼                ▼  ┌──────────────────────────────────────┐
     ┌─────────┐      ┌─────────────┐        ┌───────────┐   ┌──────────────┐
     │ opencode│◀─────│    tools    │───────▶│   server  │──▶│  marketplace │
     │ (CLI AI)│      │  (jb CLI)   │        │ (REST API)│   │ (H2 domain)  │
     └────┬────┘      └─────────────┘        └─────┬─────┘   └──────┬───────┘
          │                                             │            │
          └──────────────────────┬──────────────────────┴────────────┘
                                 ▼
                         ┌────────────────┐       ┌──────────────────┐
                         │      core      │◀──────│    benchmarks    │
                         │ LibGDX+Box2D   │       └──────────────────┘
                         └────────────────┘
```

`core` is the hub. `assets`, `plugins`, `opencode` and `ui` extend it; `modelcreator` builds on `core`/LibGDX JSON for the AI 3D model pipeline; `editor` composes assets/plugins/opencode/modelcreator plus the `ui` design system; `marketplace` owns domain and persistence, and `server` exposes it over HTTP. `tools` wires every layer for the `jb` CLI (including `jb model ...` delegating to `modelcreator.cli`). Client modules are intentionally thin: desktop launches real applications, while Android/iOS/HTML contain pure-Java platform logic and metadata because their external SDKs are not available in this build environment.

## 2. Core runtime

```
SceneTree
 ├─ World (ECS)                     groups / deferred deletions / fixed-step clock
 │   ├─ Entity(id, generation) ───► ComponentStore<T> (dense, id-indexed)
 │   │                               TransformComponent, VelocityComponent, custom
 │   └─ EntitySystem[] (priority) + reusable Query.refresh()
 └─ root: Node
     ├─ local Transform3D ──► global transform by ancestor composition
     ├─ Signals: treeEntered, treeExiting, ready, freed, renamed, childAdded, childRemoved
     ├─ groups, process mode (INHERIT/ALWAYS/PHYSICS/IDLE/DISABLED), properties
     └─ children: Node...
```

- **Node ↔ ECS bridge:** entering the tree creates an `Entity` and attaches `NodeComponent(node)`; leaving destroys the entity. Gameplay systems can query ECS data while scene composition, signals and tooling stay Godot-like.
- **Process modes:** `ALWAYS` keeps running while paused; `PHYSICS` runs only on fixed steps; `IDLE` only on variable frames; `INHERIT` resolves up the tree (root means both). Physics uses a bounded catch-up loop (default 60 Hz, max 8 steps, frame delta clamped to 0.25 s).
- **Memory discipline:** component stores are dense arrays; queries reuse result arrays; node children use ordered LibGDX `Array`; transform math is allocation-free; `SceneSerializer` avoids reflection.
- **Signals:** typed `Signal<T>`, cancellable `Connection<T>`, deterministic listener order, safe disconnect during emission, late connections delivered on the next emission.

## 3. Scene format (`.jbs`)

```
{ "format": "javablocks-scene", "version": 1, "type": "Node", "name": "Scene",
  "visible": true, "processMode": "INHERIT", "processing": true, "physicsProcessing": true,
  "position": [0,0,0], "rotation": [0,0,0,1], "scale": [1,1,1],
  "groups": ["level"],
  "properties": { "mesh": "sphere", "material": "gold", "script": "host(\"move\", ...)" },
  "children": [ ... ] }
```

Properties are JSON-compatible primitives, lists, maps and vectors. `NodeRegistry` maps stable type names to constructors; `SceneSerializer` handles arbitrary Node subclasses by their nearest registered type.

## 4. Rendering pipeline

```
EditorModel / SceneTree nodes
        │  RenderQueue.collect(camera, root, materials, lods, frustum, cull)
        ▼
┌────────────────────┐  18 visible meshes, LOD-selected, sorted opaque/transparent
│ RenderQueue        │
└────────┬───────────┘
         │ shadow casters
         ▼
┌────────────────────┐  RGBA-packed depth, orthographic light camera, PCF-ready
│ Shadow pass        │  (single directional sun map, configurable resolution)
└────────┬───────────┘
         ▼
┌──────────────────────────────────────────────────────────────────────┐
│ Scene pass → HDR RGBA16F FBO (GL30) or RGBA8 fallback                 │
│  procedural sky + sun disc                                           │
│  opaque PBR: GGX + Smith + Fresnel-Schlick, 3×3 PCF shadow sampling,  │
│              hemisphere/IBL approximation, clearcoat/sheen/transmission│
│  transparent: back-to-front, blended, depth-write off                 │
└────────┬─────────────────────────────────────────────────────────────┘
         ▼
┌────────────────────┐  soft-knee threshold at half resolution
│ Bright pass        │
└────────┬───────────┘
         ▼
┌────────────────────┐  5-tap separable Gaussian, ping-pong pairs
│ Bloom blur ×2..4   │
└────────┬───────────┘
         ▼
┌──────────────────────────────────────────────────────────────────────┐
│ Composite → default framebuffer                                      │
│  scene + bloom, FXAA edge pass, exposure, ACES tone map, gamma, vignette│
└────────┬─────────────────────────────────────────────────────────────┘
         ▼
┌────────────────────┐  optional 2D overlay (SpriteRenderQueue) or Scene2D UI
│ Overlay / Studio   │  GL state restored (depth test off, active texture 0)
└────────────────────┘
```

Key pure-logic components (all unit tested without GL): `PbrMaterial`, `MaterialLibrary`, `Light`, `ShadowSettings`, `LightingEnvironment`, `PostProcessSettings`, `QualitySettings`, `AdaptiveQualityManager`, `Frustum`, `LodGroup`, `RenderQueue`, `SpriteRenderQueue`, `MeshData`, `ShaderSourceFactory`.

Mesh library: procedural cube, plane, UV sphere, cylinder, cone. GL30 is requested by the desktop launcher so the HDR `RGBA16F` framebuffer path is active; GL20 contexts automatically fall back to RGBA8.

**Runtime lessons fixed during smoke testing:** PBR vertex shader must project `u_projView * (u_world * position)`; shadow bias matrix is `T(0.5)·S(0.5)·lightViewProj`; the renderer resets active texture unit 0, depth test and blend state before UI/HUD drawing.

## 5. Physics

- **2D (`PhysicsWorld2D`):** Box2D facade with fixed units (meters/radians), box/circle bodies, compound fixtures and sensors, closest-hit raycasts, distance/revolute joints, gravity updates.
- **3D (`PhysicsWorld3D`):** deterministic sub-stepped solver: integrate → buoyancy/drag → sweep-and-prune on X → narrowphase (sphere-sphere, AABB box-box, sphere-box) → impulse with restitution + Coulomb friction → sleeping. Includes `FluidVolume` with wave surface. Rotational rigid-body dynamics and arbitrary convex hulls are documented extension points.

## 6. Multiplayer protocol and state

Frames: `int payloadLength | byte type | payload`. Payloads use `DataOutputStream` primitives and UTF strings.

| Direction | Packet | Payload |
|---|---|---|
| C→S | HELLO | player name |
| S→C | WELCOME | playerId, zone, tickRate, moveSpeed, spawnX/Z |
| C→S | INPUT | seq, moveX/Z, yaw, dt, claimedX/Y/Z |
| S→C | SNAPSHOT | tick, ackedInputSeq, changed EntityStates, removed ids |
| C→S / S→C | RPC | callId, method, args / callId, success, result |
| C→S / S→C | CHAT | text / sender, sanitized text |
| C→S / S→C | PING / PONG | timestamp |

```
Client                                      Server (ReplicationServer + GameServer)
  │ predictInput() -> advance predicted pos    │
  ├── INPUT(seq, move, dt, claimedPos) ────────▶ enqueueInput
  │                                             ├─ tick(): validate length/dt/claimed displacement
  │                                             ├─ move authoritative entity, velocity, yaw
  │                                             └─ violations++ when forged/clamped
  │◀── SNAPSHOT(tick, ack=lastSeq, changed, removed) ── buildSnapshotFor(player) delta vs baseline
  ├─ apply changed/removed
  ├─ drop pending seq <= ack
  ├─ authoritativePos + replay pending  ──► predictedPos (reconciliation)
  └─ error = |new predicted − old predicted|; >1 counts hard correction
```

Each client has its own baseline, so late joiners get a complete first snapshot and subsequent deltas. Chat is sanitized and broadcast. RPC invocation is bounded to registered handlers.

## 7. JB Script

```
source ──► lexer (indent stack → INDENT/DEDENT/NEWLINE tokens)
       ──► recursive-descent parser (statements + precedence-climbing expressions)
       ──► AST (records) ──► tree-walking interpreter with lexical Env chains
                             natives, user functions, step budget, host bridge
```

Control flow uses lightweight stackless exceptions (`ReturnSignal`, `BreakSignal`, `ContinueSignal`). Host functions are registered via `JbScript.registerNative` or the `SceneScriptHost` bridge. A 1,000,000-step default budget stops runaway loops.

## 8. Assets and plugins

- `AssetRegistry` stores immutable `AssetRecord`s (path, version, type, metadata, bytes, SHA-256, dependency paths) and history. `put` increments versions; `rollback` restores old content as a new version; `resolutionOrder` does DFS cycle detection and missing-dependency checks; `allDependentsOf` BFS feeds hot reload.
- `AssetPipeline` maps extensions to importers. `HotReloadService.notifyChanged` re-imports while preserving dependencies, emits success/failure events and leaves the prior version intact on errors.
- `PluginManager` creates a `GuardedContext` per plugin. Every API checks an `EnumSet<PluginPermission>`; contribution names are prefixed with `pluginId`; data directories are confined under the manager root; failures call `onUnload` and remove partial registrations.

## 9. Marketplace, economy and REST backend

```
Editor / Game client / CLI ──HTTP JSON──► ApiServer (JDK HttpServer, bearer auth)
                                             │
        ┌──────────────┬──────────────┬──────┴───────┬───────────────┐
        ▼              ▼              ▼              ▼               ▼
   AuthService   MarketplaceService  ModerationService SocialService  CloudSaveService / Analytics
        │              │  │                 │              │                    │
        └──────────────┴──┴────── H2 Database (embedded) ─┴────────────────────┘
```

H2 tables: `users`, `sessions`, `wallets`, `wallet_transactions`, `listings`, `purchases`, `ratings`, `moderation_queue`, `content_fingerprints`, `cloud_saves`, `friend_requests`, `friendships`, `blocked_users`, `social_messages`, `parties`, `party_members`, `analytics_events`.

- `purchase` runs in one JDBC transaction: listing check → self-purchase check → duplicate check → wallet debit (`balance >= price`) → creator credit (70%) → purchase row → downloads+1. Any failure rolls everything back.
- Cloud saves encrypt with AES-256-GCM using a 12-byte random IV per write and a SHA-256-derived key from the server secret. Raw H2 rows never contain plaintext.
- REST errors map domain codes: VALIDATION 400, UNAUTHORIZED 401, INSUFFICIENT_FUNDS 402, FORBIDDEN 403, NOT_FOUND 404, CONFLICT 409.

## 10. Controller / Xbox One input

```
Xbox One pad (USB/Bluetooth) → GLFW gamepad API
   → Lwjgl3GamepadBackend (button map, trigger [-1,1]→[0,1], L2/R2 synthesis)
   → ControllerManager (4 slots, hot-plug, replacement, active slot, signals, rumble dispatch)
   → InputManager (syncGamepadAxis + edge-detected gamepad buttons)
   → InputMap actions (Move/Look/Jump/Interact/ZoomIn/ZoomOut/EditorPlay/…)
   → JavaBlocksDemo / StudioApplication
```

- `Gamepad` defines the SDL/Xbox standard button (0–16) and axis (0–5) codes. `GamepadState` is a reusable per-slot snapshot; `GamepadBackend` is the polling contract.
- `ControllerManager.poll(input)` runs every frame before `input.update()`. It emits `controllerConnected`, `controllerDisconnected` and `activeControllerChanged`, feeds one active controller into `InputManager`, clears stale state on disconnect, and exposes `rumble(low, high, ms)` and `updateMappings(sdlMapping)`.
- `Lwjgl3GamepadBackend` lives in `editor` and uses `glfwJoystickIsGamepad`/`glfwGetGamepadState`, so GLFW's built-in Xbox mappings apply. GLFW 3.3 has no vibration API: `supportsRumble()` is false and rumble is a no-op hook.
- Default map additions: `ZoomIn` (RT axis / `=`), `ZoomOut` (LT axis / `-`). Studio adds `EditorPlay` (A), `EditorPause` (Y), `EditorStop` (B), `EditorUndo` (View), `EditorRedo` (Guide).
- See [CONTROLLER_SUPPORT.md](CONTROLLER_SUPPORT.md) for the full Xbox One table and smoke/test evidence.

## 11. OpenCode AI integration

```
Studio AI panel / jb ai
   │ OpenCodePromptBuilder (project name + .jbs scene + request)
   ▼
OpenCodeClient (interface) ──► OpenCodeCliClient
                                  │ ProcessBuilder: opencode run --format json
                                  │   [--session ID] [--model ...] [--agent ...] [--auto] <prompt>
                                  ▼
                         local OpenCode background service (user's OpenCode Go subscription)
                                  │ NDJSON events: step_start, text(part), step_finish, error
                                  ▼
                text parts, sessionID, cost, errors ──► Studio response / CLI output
```

No API keys are stored. The first call starts a session; the returned `sessionID` is passed via `--session` on follow-ups so the AI retains project context. `OpenCodeWorkspace.scaffold` installs `opencode.json`, `AGENTS.md` and the `javablocks` skill into new projects.

## 12. AI Model Creator (`modelcreator` + Studio)

The standalone ModelCreator project was ported into one JavaBlocks module `:modelcreator`
(`com.javablocks.modelcreator.{format,mesh,javablocks,opencode,workspace,mcp,cli}`); the standalone
desktop/render modules were replaced by Studio's PBR viewport and `ModelSceneInstaller`. Full guide:
[MODEL_CREATOR.md](MODEL_CREATOR.md).

```
Studio ModelCreatorPanel / jb model ai / MCP tools
   │ ModelGenerationService(workspace, OpenCodeClient, refine) + ModelGenerationListener
   ▼
ModelAiGenerator ──► OpenCodeCliClient ──► ProcessBuilder: opencode run --format json --auto [--model] <prompt>
   │                    │ line-by-line NDJSON parser (OpenCodeStreamParser)
   │                    ▼
   │   AiStreamEvent: STEP_START │ TEXT/TEXT_DELTA │ REASONING/REASONING_DELTA │ TOOL │
   │                   STEP_FINISH(tokens,cost) │ RETRY │ ERROR │ RAW
   │   + listener phases: preparing → drafting → validating-draft → (refining → validating-refine) → finalizing | failed
   ▼
ModelRecipe JSON (format: validate, 9 shapes, PBR materials, schema)
   ▼
MeshBuilder (mesh: interleaved position/normal/uv, material groups, bounds) ──► ModelQualityAnalyzer (score/grade/warnings)
   ▼
ModelWorkspace: models/<slug>.model.json   +   exports/<slug>/{<slug>.obj, .mtl, .jbmodel.json, .jbs}
   ▼
Studio ModelSceneInstaller: register MeshData groups (<slug>__<material>) + PBR materials
   ──► EditorModel.addNode(root with provenance props + material children) → undoable, rendered live
```

- **Streaming pipeline:** `OpenCodeClient.ask(prompt, Consumer<AiStreamEvent>)` keeps legacy
  `ask(prompt)` intact and adds `cancel()`. `ModelGenerationListener` receives phases with progress,
  streamed AI events (plus client-side 10 s `HEARTBEAT` ticks while OpenCode is quiet), info/warnings,
  quality reports, saved recipe paths and a single `onComplete(result)`. Studio marshals callbacks
  to the GL thread via a queue ticked each frame and its Cancel button terminates the OpenCode child
  process; the CLI prints events directly (`--json` routes the stream to stderr). Default per-call
  timeout is 1800 s because reasoning models can take minutes to write a complete recipe.
- **Workspace:** `models/` + `exports/` under the process working directory (overridable with
  `-Djavablocks.modelWorkspace` / `--workspace`). Exported `.jbmodel.json` bundles are registered at
  Studio startup so saved scenes re-render.
- **MCP / CLI:** `McpServer` exposes `recipe_schema`, `list_models`, `get_model`, `create_model`,
  `export_model` over stdio JSON-RPC 2.0. `jb model ...` delegates to `modelcreator.cli.CliProcessor`
  (`ai|generate`, `list`, `build`, `export`, `schema`, `doctor`, `new`, `mcp`).

## 13. UI design system (`ui`)

```
UiTheme (name, dark flag, metrics, typography scales)
  └─ UiPalette (semantic colour roles: canvas/background/surface/…/accentOnSurface/status colours)
UiIconMasks (33 anti-aliased icons on a 24-grid)      UiRoundedMask (rounded / outline alpha masks)
        │                                                      │
        └──────────────► UiDrawables (nine-patch panels, checkboxes, icon textures, 1×1 white) ◄─┘
                                  │
                         UiSkinBuilder.build(UiTheme)
                                  │  Label/Button/TextField/CheckBox/ScrollPane/Window/Tooltip/List/Select/Slider styles
                                  ▼
   ┌───────────────────────────────────────────────────────────────────────────────────────┐
   │ UiComponents factories    UiTreeModel + UiTreeView    UiCollapsibleSection             │
   │ UiStatusBar               UiToastQueue + UiToastHost  UiCommandPalette + Overlay       │
   │ UiDialogs (modal/floating windows)                                                     │
   └───────────────────────────────────────────────────────────────────────────────────────┘
                                  │
                         StudioApplication (editor)
```

- **Tokens first:** `UiTheme` exposes a palette, 4 px spacing scale, radii, control heights and font
  scales. `UiTheme.contrast()` implements WCAG relative luminance; `contrastFailures()` verifies the
  key foreground/background pairs and all three presets pass (see [UI_GUIDE.md](UI_GUIDE.md)).
- **No external UI assets:** icons and rounded nine-patches are rasterised from pure-Java masks into
  `Texture`s registered on the `Skin`; the bundled LibGDX bitmap font is scaled into caption/body/
  heading/title instances. Disposing the `Skin` releases every generated texture and font.
- **Models are GL-free:** `UiTreeModel`, `UiToastQueue`, `UiCommandPalette`, `UiTheme`,
  `UiIconMasks` and `UiRoundedMask` contain no GL calls and are covered by JUnit tests. Scene2D
  widgets (`UiTreeView`, `UiCollapsibleSection`, `UiStatusBar`, `UiToastHost`,
  `UiCommandPaletteOverlay`, `UiDialogs`) are verified by the scripted Studio UI journey.
- **Studio layout (`StudioApplication`):** a fill-parent root table holds a rounded toolbar, a main
  row (scene panel → live 3D viewport with overlay cells → collapsible inspector), a coloured console
  panel and a status bar. Toasts, the command palette overlay, dialogs, the AI Game Builder window
  and the AI Model Creator window (`ModelCreatorPanel`) are stage-level actors above the root. Dark
  mode is the default; switching themes disposes the stage/skin, rebuilds from the new `UiTheme`,
  re-applies tree expansion/selection and preserves the edited `EditorModel`; theme switching is
  deferred while a model generation is running so its live log is not lost.
- **AI Model Creator window (`ModelCreatorPanel`):** prompt TextArea with custom placeholder,
  optional name/model fields (blank model = OpenCode's configured default), AAA refine checkbox,
  Generate + Cancel buttons, animated loader + phase label + progress bar + elapsed/token/cost
  card, running pill, colour-coded auto-scrolling live log (streaming AI text deltas/replacements,
  thinking, tool calls, step tokens/cost, retry/error, heartbeat wait ticks, phase,
  quality/save/export/insert milestones), model library, quality report and Add Selected to Scene.
  A viewport `MODEL AI` activity chip and the status bar mirror phase/elapsed progress while
  generating; completion/failure shows toasts and console milestones.
- **Window fitting (`StudioWindow`):** launchers query AWT's usable desktop bounds, reserve 32×72 px
  for window chrome/taskbars, clamp to the screen and centre the window. The console height is
  relative to window height so the UI remains usable on 1600×900, 1366×768 and 1280×720 displays.
- **Input:** Studio's stage-root listener maps shortcuts (`Ctrl+K/S/N/Z/Y/I`, `F1`, `Delete`) to the
  same action methods used by toolbar buttons, command palette entries and the Xbox controller.
  The UI journey injects real Scene2D touch/key events through the `Stage` to verify selection,
  chevrons, palette typing/Enter, chips/Apply, theme switching, console input, playback, AI window
  and shortcuts.

## 14. Key design decisions

| Decision | Rationale |
|---|---|
| Nodes own scene structure, ECS backs data-oriented work | Keeps Godot-style composition while enabling batch systems and fast queries |
| Generic `Node` properties for renderable data | Scene JSON stays forward-compatible and editor-inspectable without reflection |
| Pure-Java TCP + binary protocol | Zero native/third-party serialization dependencies; fully testable loopback |
| Server-authoritative movement with client replay | Responsive controls with deterministic reconciliation and explicit anti-cheat checks |
| H2 embedded DB behind service classes | Local zero-install dev, PostgreSQL-shaped SQL for a future production swap |
| FBO-based post stack with GL30 detection | Works on GLES2/GL20 fallback and unlocks HDR where available |
| AI via authenticated local CLI | Reuses the user's OpenCode Go subscription and project permissions without storing secrets |
| ModelCreator vendored as one `:modelcreator` module; Studio replaces its desktop/render modules | Keeps the recipe→mesh→quality→export pipeline pure Java, avoids a second UI stack and lets generated meshes register directly with the existing PBR renderer |
| Streaming events decoded line-by-line into `AiStreamEvent` + listener phases | Lets Studio and the CLI show live AI activity/progress for long OpenCode runs without changing the legacy non-streaming API |
