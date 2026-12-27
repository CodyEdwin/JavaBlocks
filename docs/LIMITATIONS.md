# Limitations and Extension Points

JavaBlocks is a working foundation, not a finished Roblox-scale production platform. The following boundaries are intentional and documented so users can judge fit and extend the code.

## Rendering

- The active renderer is **forward+ single-pass PBR**; deferred rendering, SSAO, SSR, depth of field, motion blur, volumetric fog/froxels, ray tracing and voxel cone GI are represented by configuration/model fields and documented extension points, not active GL passes. The demo enables HDR, PCF directional shadows, bloom, ACES and FXAA.
- HDR uses an `RGBA16F` framebuffer when a GL30 context is present. Holders of the pure GL20 fallback get RGBA8 (LDR) output. The desktop launcher requests GL 3.3; other platforms depend on their context.
- Shadow support uses one directional shadow map with 3×3 PCF. Cascaded shadow splits are computed/configurable in `ShadowSettings`, but the GL path does not yet render per-cascade maps.
- Meshes come from built-in procedural primitives; OBJ import produces mesh data for CPU use but is not yet wired into GPU upload/skeletal skinning. PBR texture maps (albedo/normal/metallic-roughness) are declared in materials but the bundled shader path uses uniform colors + procedural environment lighting.
- There is no skeletal animation, FBX/GLTF import, terrain GPU LOD, custom material editor or visual shader graph in this build.
- Rendering tests validate pure logic and shader-source invariants. Runtime performance depends on the GL driver: the bundled demo reaches the 60 FPS vsync cap at HIGH quality / 1280×720 on an AMD Radeon R9 M360 (Mesa radeonsi OpenGL 4.6). Headless Xvfb smoke runs that force `LIBGL_ALWAYS_SOFTWARE=1` use CPU llvmpipe and reach only ~7–13 FPS; that flag is for CI and must not be used for interactive play.

## Platform clients

- `client-desktop` runs real LWJGL3 applications (Studio + Neon Plaza demo) and is smoke-tested.
- `client-android`, `client-ios`, `client-html` compile pure-Java platform adapters (touch controls, haptics/Game Center hooks, WebSocket URL derivation, export profiles). They do **not** produce APK/IPA/HTML binaries here: that requires Android SDK/NDK, macOS + RoboVM/Xcode, and the GWT SDK/LibGDX GWT backend, none of which are bundled.
- `jb export` stages project data + a platform manifest; it does not pretend to build a native package.
- No AR/VR runtime integration is implemented; input/rendering layers are extensible.

## Networking and multiplayer

- The pure-Java TCP transport is reliable and loopback-tested, not UDP/low-latency or production-scale. There is no NAT traversal, matchmaking service daemon, zone shard orchestration, automatic reconnection, voice transport or real-time collaborative scene editing (CRDT/OT).
- Anti-cheat is limited to server-authoritative movement checks (speed, input magnitude, delta-time, claimed displacement). It is not a production anti-cheat or moderation pipeline.
- `GameServer` has no TLS, authentication tokens or rate limiting beyond input queue bounds; do not expose it directly to the internet.

## Gameplay features

- **Xbox One controller:** full core + GLFW backend and demo/Studio controls are implemented and tested with fake backends, static GLFW mapping tests and live recognition of a connected Xbox Wireless Controller (`slot 0`, GUID `050000005e040000130b000009050000`, HUD `connected - Xbox Wireless Controller`). Automated tests do not press physical buttons; interactive button/stick feel is for manual user testing. Only one controller is active in `InputManager` at a time (four slots tracked); GLFW 3.3 has no rumble API, so vibration requests are dispatched as a no-op hook; generic non-gamepad joysticks without a GLFW/SDL mapping are ignored; no controller-glyph UI or native Android/iOS/HTML gamepad bridge yet. See [CONTROLLER_SUPPORT.md](CONTROLLER_SUPPORT.md).
- 3D physics supports boxes/spheres, AABB collisions, buoyancy and impulses; no rotational rigid body dynamics, convex hulls, meshes, soft bodies, ragdolls, vehicles or fractures. Use a JBullet integration as an extension.
- 2D physics uses real Box2D, but the editor does not yet have a Box2D world panel or collider gizmos.
- Audio logic (mixer, spatial math, adaptive music, voice processing) is fully tested, and a LibGDX audio facade exists; the desktop demo disables audio for headless compatibility. Microphone capture is an interface only.
- JB Script is a compact interpreter (no closures, classes, dictionaries, modules or debugger breakpoints). Start a fresh `JbScript` per script; step limits prevent infinite loops. GraalVM JS and a visual node-scripting graph are not included.
- Terrain/erosion/scatter generation is CPU-side; erosion quality is simple particle/thermal relaxation, not a full hydraulic simulation. There is no GPU terrain editor or foliage instancing renderer.

## Editor

- Studio is a functional single-scene editor rebuilt on the in-house `ui` design system: branded toolbar with grouped icon/text actions, searchable icon scene tree with keyboard navigation, collapsible inspector cards with material chips and validation, coloured filterable console with history, status bar (message, stats, FPS, controller, mode), bottom-left toasts, `Ctrl+K` command palette, `F1` shortcut dialog, themed AI window, the AI Model Creator window (streaming generation log, running indicator, model library, quality report, auto-export and undoable scene insertion) and runtime dark/light theme switching (dark default). It does not yet implement drag-and-drop in the viewport, gizmo handles, multi-selection, a tabbed/dockable multi-viewport layout, timeline/animation editor, terrain sculpt brush, UI canvas designer, asset browser thumbnails, remote inspector or collab cursors.
- **UI library limits:** the `ui` module uses LibGDX's bundled bitmap font scaled to caption/body/heading/title sizes (no TrueType/FreeType custom font loading yet), generates icons/rounded nine-patches in code (no SVG/atlas import), and has no docking framework, virtualized tables, colour picker or focus-ring keyboard traversal. The light theme keeps the console as a light surface rather than a dark terminal. Studio's inspector exposes material presets/name and transforms; script properties are still set through `EditorModel`, console commands or `.jbs` files.
- **Window sizing:** Studio clamps its initial window to the usable desktop area (leaving room for title bars/taskbars), keeps a minimum width of 1248 px (fit to the computed bounds), and adapts console height to window height. Very small screens below ~1248×600 are not a design target; the console/inspector scroll rather than rearrange into a compact/mobile layout.
- Saving/loading uses explicit paths; there is no native file dialog. Scene-level undo covers edits; terrain brush and multi-user undo are not present.
- The AI panels are launched and their client/protocol paths are tested; no live model prompt is issued automatically during tests. OpenCode can edit files, but Studio does not auto-reload a saved scene from disk after an AI edit. Model generation auto-inserts the generated node tree; Undo removes the nodes but the registered procedural mesh ids/materials remain in the renderer for the session (harmless, reused on re-insert).
- The scripted `uiJourney` exercises real Scene2D input events under Xvfb/hardware (including a fake streaming model generation); physical mouse/keyboard feel, display-scaling edge cases (HiDPI/Wayland fractional scaling) and real window-manager decorations should be confirmed interactively.

## Backend, marketplace and economy

- H2 embedded is used for local/dev; there is no PostgreSQL adapter, cloud deployment, object storage, CDN, payment processor, tax handling, real-money payouts or 2FA/TOTP.
- JavaBucks is a simulated virtual currency. Signup bonus and 70/30 split are policy constants. There is no fraud detection, image moderation ML, review screenshot upload or distributed lock across multiple API instances.
- Analytics are aggregate counts and averages from ingested events; no retention cohort engine, crash symbolication or heatmap storage. Moderation is keyword/text + SHA-256 duplicate detection; no ML image/voice classification.
- The REST server uses plain HTTP on localhost with bearer session tokens and no TLS; use a reverse proxy and stronger secrets for anything public.
- The "cloud" is local; backup/load-balancing/auto-scaling designs are not implemented.

## AI integration

- AI relies on the locally installed OpenCode CLI and the user's OpenCode login/subscription. JavaBlocks does not bundle OpenCode or model access.
- Auto-approve permits edits to the working directory. Generated code should be reviewed/tested.
- **Streaming granularity follows OpenCode.** The AI Game Builder shows assistant text per response. The AI Model Creator decodes the CLI's NDJSON line-by-line and streams step starts, assistant text (incremental delta or replacement when the CLI updates a part), reasoning/thinking (`--thinking`, when the provider exposes visible thinking), tool activity, step tokens/cost, retries, errors and raw log lines, plus phase progress and a 10-second `HEARTBEAT` wait tick while OpenCode is quiet. The OpenCode CLI probed here (v2.6.7 with default `opencode-go/deepseek-v4.1-flash`) emits assistant text as a completed message snapshot and may hide encrypted reasoning, so a full AAA recipe can take several minutes; visible reasoning streams live when available, and the heartbeat/spinner/elapsed keep the run visibly alive through silent stretches. The default per-call timeout is 1800 s and Cancel kills the child process. Token-by-token assistant text streaming is not guaranteed. Leaving Model blank uses the local OpenCode default model (the same model used by `opencode`); no model is forced.
- **ModelCreator limits:** the standalone ModelCreator `render`/`desktop` modules were not ported — generation is previewed and inserted in Studio's PBR viewport. Generated meshes are triangle geometry with PBR materials (no skeletal animation, skinning or texture-map baking); the `.jbs` preview scene uses built-in primitive nodes, while full geometry (including torus/capsule/extrude/lathe) is in the OBJ and `.jbmodel.json`. Studio auto-insertion requires edit mode; in play mode the model is exported and can be added with **Add Selected to Scene** afterwards. Model library previews compile/score locally without AI. MCP exposes the five model tools over stdio JSON-RPC only. Automated tests use fake executables and an in-process streaming fake; no live model call is made during `./gradlew test` or `uiJourney`.
- The viewport `MODEL AI` activity chip sits behind the large Model AI window while it is open; the window's own RUNNING indicator, progress bar, live log and the status bar remain visible during generation.
- Session continuation is supported for the AI Game Builder; each ModelCreator generation starts a fresh OpenCode run (draft + optional refine passes).

## Testing

- `./gradlew test` covers logic, real TCP loopback, HTTP REST, H2 persistence, CLI flows and GL-free UI models/themes/masks/window fitting. Native GL, Android/iOS/GWT builds and external SDK packaging are outside JVM unit tests; GL is covered by Xvfb/hardware smoke runs and the scripted `:client-desktop:uiJourney` recorded in `docs/VERIFICATION.md`.
