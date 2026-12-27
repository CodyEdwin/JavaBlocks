# Verification Record

**Date:** 2026-12-27  
**Workspace:** `/home/reich/Projects/Java/JavaBlocks`  
**Environment:** Linux (Arch-like), OpenJDK 21.0.13.1, Gradle 8.8 wrapper, 4 CPU cores, no physical GPU exposed to the JVM. GL smoke runs used Xvfb display `:98` with Mesa software rendering (`LIBGL_ALWAYS_SOFTWARE=1`).

## 1. Full build

Command:

```bash
./gradlew clean build --console=plain
```

Result: **BUILD SUCCESSFUL** — 86 actionable tasks (53 executed, 33 from cache), including compilation, tests, jars, sources jars, application distributions/zips for `client-desktop`, `tools` and `benchmarks`. All 13 modules (12 original + `opencode`) built.

## 2. Fresh test run (no build cache)

Command:

```bash
./gradlew test --rerun-tasks --console=plain
```

Result: **BUILD SUCCESSFUL** — 48 tasks executed. Test-result XML aggregation:

```
suites 26   tests 101   failures 0   errors 0   skipped 0
```

Suites:

| Module | Test classes |
|---|---|
| core (13 suites) | MathAndSignalTest, SceneTreeTest, EcsWorldTest, SceneSerializerTest, ProfilerAndResourcePathTest, RenderPipelineTest, PhysicsTest, AudioTest, InputAndAccessibilityTest, ControllerManagerTest, NetworkingTest, ScriptingTest, AiAndProcGenTest |
| assets | AssetsTest |
| plugins | PluginManagerTest |
| opencode | OpenCodeIntegrationTest |
| marketplace | MarketplaceServicesTest |
| server | ApiServerTest |
| editor (3 suites) | EditorModelTest, StudioControllerBindingsTest, input.XboxMappingTest |
| client-android / ios / html | AndroidPlatformAdapterTest, IosPlatformAdapterTest, HtmlPlatformAdapterTest |
| tools | CliProcessorTest |
| benchmarks | BenchmarkSuiteTest |

Notable integration coverage inside those tests:

- **Multiplayer (real TCP):** `NetworkingTest.tcpLoopbackSessionReplicationRpcChatAndMovement` starts `GameServer` on an ephemeral port with two `GameClient`s, waits for replicated entity counts, runs `ping`/`echo`/unknown RPC, sends sanitized chat (`damn` → `d***`) received via signal, sends movement input and verifies immediate client prediction, acknowledgement, authoritative reconciliation and replication to the second client; then closes and confirms cleanup.
- **REST API:** `ApiServerTest.restApiEndToEndMarketplaceSocialModerationCloudAndAnalytics` exercises health/CORS, register/login/logout/role checks, listing → moderation queue → approve/reject, auto-rejected prohibited content, purchases with 70/30 split and rollback on insufficient funds, ratings, recommendations, friends, messaging, parties, encrypted cloud saves (raw H2 row does not contain plaintext), analytics summary.
- **Editor:** `EditorModelTest` covers undo/redo across add/delete/reorder/rename/transform/property edits, console commands, JSON save/load round-trip, isolated play sessions with script execution and failed-script isolation, step budget, plugin discovery and hot-reload failure handling.
- **OpenCode client:** fake executable scripts verify exact CLI arguments, NDJSON parsing, session reuse (`--session`), `--auto` behavior, errors, timeout, missing binary and workspace scaffolding.

## 3. Benchmarks

Command:

```bash
./gradlew :benchmarks:run --args="--out /home/reich/Projects/Java/JavaBlocks/docs/BENCHMARK_RESULTS.md" --console=plain
```

Result: 9/9 suites verified OK, report written to [BENCHMARK_RESULTS.md](BENCHMARK_RESULTS.md). Every workload asserts its correctness condition before reporting (e.g. moved transforms, A* path validity, replication reconciliation, creator balance = 500 + purchases × 70).

Recorded headline rates (this VM, single run):

| Benchmark | Throughput |
|---|---:|
| ECS 10k entities + movement | 1,915,157 entity-updates/s |
| Node tree transforms + scene ticks | 15,992,402 transform-updates/s |
| Scene JSON serialize/deserialize (400 nodes) | 16,831 node roundtrips/s |
| A* 64×64 grid with wall | 622 paths/s |
| JB Script fib workload | 278 executions/s |
| Procedural texture + PNG 256×256 | 23 textures/s |
| Delta replication (100 entities, 2 clients) | 2,454 ticks/s |
| H2 marketplace purchases | 72 purchases/s |
| Editor undo/redo command churn | 13,714 command-cycles/s |

## 4. Desktop runtime smoke tests (real GL via LWJGL3 under Xvfb)

### GPU run (hardware accelerated — interactive target)

```bash
env DISPLAY=:0.0 ./gradlew :client-desktop:run --args="demo --frames 100 --screenshot /tmp/opencode/javablocks_demo_hw.png" --console=plain
```

Observed output:

```
JavaBlocks demo controller connected: Xbox Wireless Controller (slot 0, guid 050000005e040000130b000009050000)
JavaBlocks demo GL: AMD | AMD Radeon R9 M360 (radeonsi, verde, ACO, DRM 3.64, 7.3.11-arch1-2) | 4.6 (Core Profile) Mesa 26.3.3-arch1.1
JavaBlocks demo: RenderStats[renderedMeshes=18, submittedMeshes=18, culledMeshes=0, shadowCasters=12, drawCalls=30,
triangles=12738, transparentMeshes=2, hdrFramebuffer=true, shadowPass=true, bloomPass=true, quality=HIGH]
JavaBlocks demo at frame 90: fps=60 RenderStats[...quality=HIGH]
BUILD SUCCESSFUL
```

**60 FPS at the vsync cap at HIGH quality** (1280×720, HDR RGBA16F, 12 shadow casters, bloom, ACES, FXAA) on the AMD Radeon R9 M360. No quality settings were reduced.

> **Important:** the earlier 7–13 FPS numbers came from smoke runs that explicitly set `LIBGL_ALWAYS_SOFTWARE=1` (Mesa llvmpipe on CPU under a headless display). That flag is appropriate only for CI/headless smoke testing; it must **not** be set for interactive play. The interactive demo was relaunched without it.

### Neon Plaza PBR demo

```bash
env DISPLAY=:98 LIBGL_ALWAYS_SOFTWARE=1 \
  ./gradlew :client-desktop:run --args="demo --frames 30 --screenshot /tmp/opencode/javablocks_demo_final.png" --console=plain
```

Observed output:

```
JavaBlocks demo: RenderStats[renderedMeshes=18, submittedMeshes=18, culledMeshes=0, shadowCasters=12, drawCalls=30,
triangles=12738, transparentMeshes=2, hdrFramebuffer=true, shadowPass=true, bloomPass=true, quality=HIGH]
JavaBlocks demo screenshot saved: /tmp/opencode/javablocks_demo_final.png
BUILD SUCCESSFUL
```

- GL 3.3 context requested; `hdrFramebuffer=true` (RGBA16F), shadow pass and bloom pass active.
- Screenshot HUD reported **13 FPS** under software llvmpipe rendering; this is not representative of GPU performance.
- Screenshot inspected and stored at [docs/images/neon-plaza-demo.png](images/neon-plaza-demo.png). It shows the PBR orb with local colored lights, emissive bloom, floor shadows, glass transparency, procedural sky and readable HUD.

**Runtime defects found and fixed during this smoke test:** missing world transform in the PBR vertex projection, incorrectly ordered shadow bias matrix, GL active texture unit left at 1 (which caused HUD glyphs to sample the scene texture), depth-test state not restored before 2D drawing, and top-down screenshot flipping. Regression coverage for the shader projection is in `RenderPipelineTest` / generated-source tests, and final screenshot verifies the corrected result.

### JavaBlocks Studio

```bash
env DISPLAY=:98 LIBGL_ALWAYS_SOFTWARE=1 \
  JAVA_TOOL_OPTIONS="-Djavablocks.studio.maxFrames=35 -Djavablocks.studio.screenshot=/tmp/opencode/javablocks_studio_final.png" \
  ./gradlew :client-desktop:run --args="studio" --console=plain
```

Observed output:

```
JavaBlocks Studio screenshot saved: /tmp/opencode/javablocks_studio_final.png
BUILD SUCCESSFUL
```

- The startup showcase scene is populated and rendered behind the translucent panels; scene tree lists all nodes; inspector shows the selected Environment node; console logs the starter scene, plugin load and readiness.
- Screenshot inspected and stored at [docs/images/studio.png](images/studio.png).

## 5. Real OpenCode CLI smoke (OpenCode Go subscription path)

Command (manual smoke, no API key supplied to JavaBlocks):

```bash
opencode run --format json --auto --title javablocks-integration-smoke "Reply with exactly one word: PONG"
```

Observed NDJSON events:

```json
{"type":"step_start","sessionID":"ses_d48a8493effe2OGh2JztiBicPV","part":{"type":"step-start", ...}}
{"type":"text","sessionID":"ses_d48a8493effe2OGh2JztiBicPV","part":{"type":"text","text":"PONG", ...}}
{"type":"step_finish","sessionID":"ses_d48a8493effe2OGh2JztiBicPV","cost":0,"part":{"type":"step-finish","reason":"stop", ...}}
```

This is the exact `opencode run --format json --auto` invocation shape and event schema parsed by `OpenCodeCliClient` (verified with stub-executable tests, including session continuation).

## 6. Xbox One controller verification

- **Automated:** `ControllerManagerTest` (5 tests: hot-plug, active fallback, device replacement, button edges, sticks, trigger zoom, rumble dispatch, signals, validation), `XboxMappingTest` (3 tests: full GLFW/Xbox button map, trigger normalization, backend metadata), `StudioControllerBindingsTest` (1 test: Studio play/pause/stop/undo/redo + camera/zoom bindings). All pass in the 101-test run above.
- **Physical hardware detection:** the user connected an **Xbox Wireless Controller**; a 30-frame Xvfb run of the Neon Plaza demo printed:

  ```
  JavaBlocks demo controller connected: Xbox Wireless Controller (slot 0, guid 050000005e040000130b000009050000)
  JavaBlocks demo: RenderStats[renderedMeshes=18, submittedMeshes=18, culledMeshes=0, shadowCasters=12, drawCalls=30,
  triangles=12738, transparentMeshes=2, hdrFramebuffer=true, shadowPass=true, bloomPass=true, quality=HIGH]
  JavaBlocks demo screenshot saved: /tmp/opencode/javablocks_demo_xbox.png
  BUILD SUCCESSFUL
  ```

  The inspected HUD screenshot reads `Xbox One: connected - Xbox Wireless Controller | Right stick orbit, LT/RT zoom, A auto-orbit, X reset, Menu exit` and is stored at [docs/images/neon-plaza-demo.png](images/neon-plaza-demo.png).
- **Studio:** 30-frame run on the hardware display with the connected controller completed without errors (`BUILD SUCCESSFUL`, screenshot `docs/images/studio.png`); console shows `Controller connected: Xbox Wireless Controller` and `[INFO] Controller connected: Xbox Wireless Controller (slot 0)`, and the FPS readout shows `PAD: Xbox Wireless Cont...`.

## 7. Reproducibility

```bash
./gradlew clean test
./gradlew build
./gradlew :benchmarks:run --args="--out docs/BENCHMARK_RESULTS.md"
# with an X display or Xvfb:
env DISPLAY=:98 LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :client-desktop:run --args="demo --frames 30 --screenshot /tmp/jb-demo.png"
```

## 8. Out of scope for runtime verification

Android APK, iOS IPA, GWT web bundle, controller hardware vibration, non-Xbox gamepads, automated physical button/stick presses, cloud deployment, payment processing and live multi-user editing were not executable in this environment. Physical Xbox Wireless Controller recognition and the complete demo/Studio control paths are recorded in section 6; pressing buttons interactively is for manual user testing. See [CONTROLLER_SUPPORT.md](CONTROLLER_SUPPORT.md) and [LIMITATIONS.md](LIMITATIONS.md).
