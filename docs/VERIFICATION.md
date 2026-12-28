# Verification Record

**Date:** 2026-12-27  
**Workspace:** `/home/reich/Projects/Java/JavaBlocks`  
**Environment:** Linux (Arch-like), OpenJDK 21.0.13.1, Gradle 8.8 wrapper, 4 CPU cores, AMD Radeon R9 M360 (Mesa radeonsi, OpenGL 4.6 Core), primary display 1600×900. Headless smoke runs use `xvfb-run` with Mesa software rendering (`LIBGL_ALWAYS_SOFTWARE=1`); interactive/GPU checks use `DISPLAY=:0.0` without that flag.

## 1. Full clean build

Command:

```bash
./gradlew clean build --console=plain
```

Result: **BUILD SUCCESSFUL in 14s** — 100 actionable tasks (59 executed, 41 from cache). All 15 Gradle modules compiled, tested, packaged and checked, including the new `:modelcreator` module (`modelcreator.jar`), the `jb model` CLI dependency wiring in `tools`, and the rebuilt Studio in `editor`/`client-desktop`. `./run.sh` installDist launchers (`:client-desktop:installDist`, `:tools:installDist`) also build successfully.

## 2. Fresh test run (no build cache)

Command:

```bash
./gradlew test --rerun-tasks --console=plain
```

Result: **BUILD SUCCESSFUL in 46s** — 58 actionable tasks executed. Test-result XML aggregation:

```
suites 43   tests 190   failures 0   errors 0   skipped 0   (14 modules with tests)
```

Suites:

| Module | Tests / suites | Test classes |
|---|---|---|
| core | 64 / 13 | MathAndSignalTest(5), SceneTreeTest(6), EcsWorldTest(4), SceneSerializerTest(2), ProfilerAndResourcePathTest(2), RenderPipelineTest(9), PhysicsTest(5), AudioTest(4), InputAndAccessibilityTest(5), ControllerManagerTest(5), NetworkingTest(6), ScriptingTest(5), AiAndProcGenTest(6) |
| ui | 18 / 2 | UiThemeAndAssetsTest(8), UiModelsTest(10) |
| editor | 22 / 6 | EditorModelTest(5), ModelSceneInstallerTest(5), StudioControllerBindingsTest(1), StudioThemeTest(3), StudioWindowTest(5), XboxMappingTest(3) |
| modelcreator | 57 / 11 | ModelRecipeFormatTest(7), MeshBuilderTest(7), ModelQualityAnalyzerTest(3), JavaBlocksExporterTest(6), OpenCodeIntegrationTest(7), OpenCodeStreamingTest(7), ModelWorkspaceTest(4), ModelGenerationServiceTest(3), McpServerTest(7), CliProcessorTest(4), CliStreamingTest(2) |
| opencode | 4 / 1 | OpenCodeIntegrationTest(4) |
| tools | 6 / 2 | CliProcessorTest(5), ModelCliTest(1) |
| assets | 5 / 1 | AssetsTest(5) |
| plugins | 3 / 1 | PluginManagerTest(3) |
| marketplace | 5 / 1 | MarketplaceServicesTest(5) |
| server | 1 / 1 | ApiServerTest(1) |
| benchmarks | 1 / 1 | BenchmarkSuiteTest(1) |
| client-android / ios / html | 2 / 1 / 1 | AndroidPlatformAdapterTest(2), IosPlatformAdapterTest(1), HtmlPlatformAdapterTest(1) |

(`client-desktop` has no JUnit tests; its verification is the scripted UI journey below.)

New/updated coverage for this integration:

- **`ModelRecipeFormatTest`, `MeshBuilderTest`, `ModelQualityAnalyzerTest`, `JavaBlocksExporterTest`, `McpServerTest`, `OpenCodeIntegrationTest`, `ModelWorkspaceTest`, `ModelGenerationServiceTest`, `CliProcessorTest`** — the original ModelCreator suites ported into `:modelcreator` (48 tests) still pass unchanged.
- **`OpenCodeStreamingTest` (7 tests)** — line-by-line NDJSON streaming: step_start / incremental `TEXT_DELTA` append / replacement `TEXT` / reasoning, `tool_use` status+detail extraction, `step_finish` tokens/cost accumulation, retry/error/raw events, timeout emits an error event, heartbeat events while a quiet process is still working, cancellations (`OpenCodeClient.cancel()`) terminate the child and return a `Generation cancelled` failure promptly, and `ModelGenerationListener` phase/quality/save/complete callbacks across a draft+refine run. `OpenCodeIntegrationTest` also asserts the CLI receives `--format json --thinking [--model ...] [--agent ...] [--title ...] [--auto]`.
- **`CliStreamingTest` (2 tests)** — `generate` alias streams phases, `[ai]` text with deltas joined on one line, `[tool]`, `[step]` tokens/cost, quality and save/export lines to stdout; `--json` keeps stdout pure JSON while streaming the log to stderr.
- **`ModelCliTest` (1 test)** — `jb model` help/schema/`generate` (via a fake `opencode` executable) + exported files/`list`/`build`/`export` + unknown-command error; existing `CliProcessorTest` (5 tests) confirms old CLI commands are unchanged.
- **`ModelSceneInstallerTest` (5 tests)** — mesh-id/material-name helpers, procedural mesh registration (`MeshData.of`), PBR material conversion from recipe material specs, root+material-children node tree with provenance properties, `.jbmodel.json` bundle parsing and export-directory loading/registration (including skipping malformed bundles).
- **`UiThemeAndAssetsTest` / `UiModelsTest`** — updated icon count (33, including `loader`) and progress-bar drawables; all existing palette/contrast/mask/tree/toast/palette tests pass.
- **`StudioThemeTest` / `StudioWindowTest`** — unchanged, still pass (theme keys, material presets, window fitting on 1920×1080 → 1024×600).

## 3. Benchmarks

The benchmark module compiles and `BenchmarkSuiteTest` passes in the fresh test run above. The recorded report remains [BENCHMARK_RESULTS.md](BENCHMARK_RESULTS.md); benchmarks were not modified or re-run for this feature.

## 4. Studio UI verification

### 4.1 Scripted end-to-end UI journey

Command (software GL under Xvfb; the real app, real Scene2D `Stage` mouse/key events, real
skin/renderer):

```bash
xvfb-run -a -s "-screen 0 1440x900x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  ./gradlew :client-desktop:uiJourney --console=plain
```

Also run against the hardware display at the same window size:

```bash
env DISPLAY=:0.0 ./gradlew :client-desktop:uiJourney --console=plain
```

Result: **BUILD SUCCESSFUL**, `[UI-JOURNEY] UI journey PASSED`, **135 PASS / 0 FAIL**. Full
transcript, 16 inspected screenshots and the generated model workspace are written to
`client-desktop/build/ui-journey/` (`journey-report.txt`, `journey_01_tree_collapsed.png` …
`journey_16_model_in_scene.png`, `workspace/models/`, `workspace/exports/`).

Journey assertions cover:

| Area | Verified behaviour |
|---|---|
| Initial state | 10-node starter scene, Studio Dark default, 10 rendered tree rows, EDIT mode, status bar present, compact inspector default expansion (`Node`/`Details` collapsed, `Transform`/`Appearance` expanded) |
| Viewport zoom | Real mouse-wheel scroll events over the viewport zoom the camera (`orbitDistance` 12 → 13.1 on wheel-down and back to 12 on wheel-up); scrolling with the pointer over the inspector does not zoom the viewport. Verified through the real GLFW wheel path on hardware/Xvfb with `xdotool` clicks (8 wheel-up ticks → orbitDistance clamped at 4, visibly zoomed-in GoldOrb) as well as through `stage.scrolled` in the journey |
| Scene tree | Clicking the `GoldOrb` row selects it and updates inspector header/fields; `Down`/`Up` keyboard navigation moves selection to `Pedestal` and back; clicking the `Environment` chevron collapses to 2 rows and expands back to 10 |
| Command palette | Toolbar button opens it and focuses search; typing `add cube` through `Stage.keyTyped` ranks `Add Cube` first and filters to one result; `Enter` executes, closes the palette, adds `Cube`, selects it, refreshes tree to 11 nodes, updates inspector and raises a toast |
| Undo + material chips | Toolbar Undo removes `Cube` and returns to 10 nodes; selecting `GoldOrb`; clicking the `Brushed Steel` chip fills the material field and marks the chip checked **without** changing the model yet; `Apply Changes` applies `brushed_steel` (visible in the 3D preview and inspector) with status + toast |
| Collapsible inspector | Clicking `NODE` header expands it and exposes the editable name field; clicking again collapses it |
| Runtime theme switch | Theme toolbar button rebuilds Studio in Light mode; selection, edited material and 10 tree rows survive; theme toast shown; toggling back restores Dark mode |
| Console | Clicking focuses the console input; typing `spawn Crate cube gold` + Enter creates and selects `Crate` |
| Playback | Play button enters `PLAY` mode and updates button states; Pause enters `PAUSED`; Stop returns to `EDIT` and restores button states |
| AI window | AI Help opens the floating window and focuses the prompt; typing fills it and hides the custom placeholder; Esc closes the window |
| Help + shortcuts | `F1` opens the modal shortcut dialog; Esc closes it; `Ctrl+Z` undoes console spawn; `Ctrl+Y` restores `Crate`; `Ctrl+K` opens/closes the palette; `Ctrl+S` writes `studio_scene.jbs`; `Ctrl+N` creates a new empty `Scene` |
| Model workspace startup | `prepareModelWorkspace()` builds a clean workspace containing one pre-exported `starter-beacon` bundle; the journey verifies startup registration registered all its mesh groups in the renderer, the Model AI window starts hidden, and the library lists the pre-exported model (`1 model`) |
| Model AI window | Toolbar **Model AI** opens the window; log reports `OpenCode CLI ready` and has a live activity placeholder; clicking the prompt focuses the text area; typing fills `arcane lantern hero prop`; pressing Generate starts a fake streaming OpenCode run |
| Running state (mid-run) | `isGenerating()` true, Generate/prompt disabled, **Cancel enabled**, RUNNING pill visible, viewport `MODEL AI` chip visible, status bar `Model AI: ...`; while the fake client holds the partial stream the log contains `AI step started`, the first streamed text chunk `Drafting `, then the incremental delta joined on the same line (`Drafting the Arcane Lantern `), the heartbeat row updated in place (`Still waiting for OpenCode... 20s elapsed`, with no duplicate `10s elapsed` row), progress > 5%, spinner visible, phase label shows the design/validate/refine pass |
| Completion | Draft and refine AI messages both logged, `Tool write [completed]` activity logged, step token/cost line + run total (`$0.0330`) logged, draft and final quality reports logged, `MODEL READY`, exported-bundle path and `Added 'Arcane Lantern' to the Studio scene` logged; status card `Done - Arcane Lantern (4390 triangles, score 85/100)`; controls re-enabled; Cancel disabled; viewport chip hidden; completion toast shown; library refreshed to 2 models; quality report panel populated; generated model selected in library |
| Generated artifacts | `models/arcane-lantern.model.json` saved (temporary prompt-slug recipe cleaned up); `exports/arcane-lantern/` contains `.obj`, `.mtl`, `.jbmodel.json`, `.jbs` |
| Scene insertion | Root node `Arcane Lantern` added to the edited scene with `modelSource = modelcreator`, children equal the material groups, every child `mesh` id registered in the renderer (`arcane-lantern__glow` verified), inserted root selected, scene tree expanded to 11 visible rows with MODEL badge; after closing the panel the rendered model remains in the scene and selected |
| Screenshots | 16 captured including `journey_14_model_streaming.png` (RUNNING window + streamed log), `journey_15_model_done.png` (quality + completed log) and `journey_16_model_in_scene.png` (generated model rendered in the live PBR viewport) |

### 4.2 Window sizing on a 1600×900 display

The user's desktop is 1600×900. `StudioWindow` reserves 32 px horizontally and 72 px vertically around AWT's usable desktop bounds, clamps the preferred 1440×900 size and centres the window. Measured earlier on `DISPLAY=:0.0` with `xdotool getwindowgeometry`:

```
screen: 1600 900
X=80  Y=63  WIDTH=1440  HEIGHT=801
```

The window client area ends at `80+1440=1520` horizontally and `63+801=864` vertically, leaving room for the title bar above and the desktop panel below — **the full window fits on screen**. On 1366×768 or 1280×720 desktops `StudioWindow.fit` clamps further (`StudioWindowTest`), and Studio sizes its console relative to window height. `StudioLauncher` keeps a minimum width of 1248 px (or the computed bounds if smaller) so the toolbar fits the added Model AI button.

### 4.3 Hardware screenshots (inspected)

Captured on `DISPLAY=:0.0` with the AMD Radeon R9 M360 and inspected visually. Final images in `docs/images/`:

| State | Command properties | Output |
|---|---|---|
| Default dark | `-Djavablocks.studio.maxFrames=140 -Djavablocks.studio.screenshotFrame=128` | `studio.png`, 1440×801 |
| GoldOrb selected | `-Djavablocks.studio.select=GoldOrb` | `studio-mesh.png`, 1440×801 |
| Light mode | `-Djavablocks.studio.theme=light` | `studio-light.png`, 1440×801 |
| Command palette | `-Djavablocks.studio.open=palette` | `studio-palette.png`, 1440×801 |
| AI Game Builder window | `-Djavablocks.studio.open=ai` | `studio-ai.png`, 1440×801 |
| Shortcut help | `-Djavablocks.studio.open=help` | `studio-help.png`, 1440×801 |
| AI Model Creator (idle, empty workspace) | `-Djavablocks.studio.open=model -Djavablocks.modelWorkspace=/tmp/opencode/model_hw_ws -Djavablocks.studio.screenshot=/tmp/opencode/model_panel_hw_final.png -Djavablocks.studio.screenshotFrame=90 -Djavablocks.studio.maxFrames=120` | `model-creator.png`, 1440×801 — window spans x=265..1185, y=77..755 inside the 1440×801 client area; prompt placeholder, AAA refine checkbox, Generate + disabled Cancel buttons, model placeholder `OpenCode default`, idle indicator, empty library/quality states, workspace path, OpenCode readiness line explaining blank Model uses the OpenCode default; FPS 48 |
| AI Model Creator streaming | `env DISPLAY=:0.0 ./gradlew :client-desktop:uiJourney` | `model-creator-streaming.png`, 1440×900 — RUNNING pill, spinner, Generate disabled + Cancel enabled, `AI is designing the model recipe (pass 1/2)...`, progress fill, elapsed, `AI step started`, heartbeat wait row `Still waiting for OpenCode... 20s elapsed`, streamed `AI Drafting the Arcane Lantern` |
| AI Model Creator completed | same journey | `model-creator-done.png` — green `Done - Arcane Lantern (4390 triangles, score 85/100)`, token/cost summary, full streamed log, library 2 models, final quality report, console milestones |
| Generated model in scene | same journey | `model-creator-scene.png` — panel closed, `Arcane Lantern` selected in tree with `MODEL` badge and 9 material children, rendered in the live viewport, toast + console summary |

Software Xvfb smoke runs (`maxFrames=30`, `LIBGL_ALWAYS_SOFTWARE=1`) also completed with `BUILD SUCCESSFUL` for Studio.

### 4.4 Runtime/visual defects found and fixed during this feature's verification

- **Model AI window clipped the refine checkbox, model placeholder and library at the first hardware screenshot** (`/tmp/opencode/model_panel_initial.png`): fixed sizing/padding/text (checkbox `AAA critique + refine pass (2-pass)`, compact fields), raised the window height budget to `min(680, stageH-110)`, and made opening the Model AI window dismiss stale viewport toasts so they don't overlap it. Re-verified by hardware screenshots at 1440×801 (`model-creator.png`).
- **Initial journey assertion for the pre-run log placeholder was wrong** (the placeholder label is removed once lines are appended): replaced with a log-line-count assertion; journey passes 135/135.
- **Mouse-wheel zoom did nothing in Studio**: LibGDX 1.13 `Stage.scrolled(amountX, amountY)` dispatches to the hovered `ScrollPane` (`scrollFocus`) or the stage root, never hit-testing children, so the `scrolled` listener on the viewport widget was never called. Fixed by handling scroll on the stage root (`StudioApplication.createViewportScrollListener`) and zooming only when `stage.hit(...)` resolves to the viewport (or its overlay), leaving panel/console/window scrolling intact. Verified with journey scroll assertions (135/135) and real `xdotool` wheel events against the hardware/Xvfb GLFW path.
- **Model AI looked hung on real use via `./run.sh`**: with the local OpenCode default model (`opencode-go/deepseek-v4.1-flash`) a full recipe prompt streams only `step_start` for minutes while the model reasons (reasoning hidden/encrypted), the previous 300 s timeout killed real runs that needed ~9.5 min, and closing Studio left `opencode run` processes orphaned and still generating. Fixed by passing `--thinking` (visible reasoning streams as `reasoning` events when the provider exposes it), raising the default per-call timeout to 1800 s, emitting a 10 s `HEARTBEAT` wait row (`Still waiting for OpenCode... Ns elapsed`) in Studio/CLI, adding a **Cancel** button that kills the OpenCode child process (and cancelling on panel dispose), showing the Model placeholder as `OpenCode default` (blank = same default model as `opencode`, no forced model), capping recipe guidance at 24-60 parts/max 80 with concise planning, clamping huge streamed log rows to 4000 chars, and adding unit/journey coverage (heartbeat, cancel, button states). See section 6 for the live verification with the real CLI: the same default model now completes a 60-part 100/100 model in ~2.6 minutes with streamed `[thinking]` and heartbeat lines.
- **Model toolbar width**: `StudioLauncher` minimum width was raised to 1248 px so the added Model AI button never clips the toolbar on smaller clamped windows.
- Earlier UI-found defects (window clamping, LibGDX window title padding, hidden focused placeholders, sticky checked buttons, toast overlap, inspector clipping, light-theme viewport/console contrast) remain fixed and covered by the journey.

## 5. Desktop runtime smoke tests (Neon Plaza PBR demo)

### GPU run (hardware accelerated — interactive target)

```bash
env DISPLAY=:0.0 ./gradlew :client-desktop:run --args="demo --frames 100 --screenshot /tmp/opencode/verify_demo_hw.png" --console=plain
```

Observed: AMD Radeon R9 M360, OpenGL 4.6, `RenderStats[renderedMeshes=18, ... hdrFramebuffer=true, shadowPass=true, bloomPass=true, quality=HIGH]`, **~60 FPS at the vsync cap at HIGH quality** (1280×720, HDR RGBA16F, 12 shadow casters, bloom, ACES, FXAA). No quality settings were reduced.

### Software Xvfb smoke

`Mesa | llvmpipe` reports identical `RenderStats` and `BUILD SUCCESSFUL`. `LIBGL_ALWAYS_SOFTWARE=1` forces CPU llvmpipe and low FPS; it is only for headless CI/smoke.

## 6. Real OpenCode CLI probes (streaming path and long runs)

The local `opencode` CLI was probed/run manually (no API key supplied to JavaBlocks; uses the
user's OpenCode login/OpenCode Go subscription, CLI version 2.6.7):

1. **Simple prompt** (`opencode run --format json --auto "Reply with exactly one word: OK"`) →
   `step_start`, one complete `text` part, `step_finish` with tokens, exit 0 in ~1.5 s.
2. **`--thinking` probe** (train-arrival reasoning prompt, `--model opencode-go/deepseek-v4.1-flash
   --thinking --format json --auto`) → `step_start` at 1.31 s, a `reasoning` event with 190 chars of
   visible thinking at 2.07 s, `text` at 2.09 s, `step_finish` at 2.10 s. Without `--thinking`, no
   reasoning event was emitted. This is why `OpenCodeCliClient` now always passes `--thinking`.
3. **Long tool-using prompt** (`opencode run --format json --thinking --auto` in a scratch
   directory): over several seconds emitted `step_start`, `tool_use` events with
   `part.state.{status,title,input.path,output}` as each tool ran, assistant text and `step_finish`
   with tokens/cost.
4. **Full recipe generation, default OpenCode model, tuned prompt**
   (`./run.sh model ai "a small golden treasure chest with iron bands and a glowing blue gem
   lock" --single-pass --timeout 900 --export`, default model `opencode-go/deepseek-v4.1-flash`,
   no model override, prompt capped at 24-60 parts): completed in **155.7 s** with 14 `[wait]`
   heartbeat lines every 10 s during the quiet reasoning period, then streamed `[thinking]`
   reasoning text, `[tool] write [completed]`, first `[step] finished (tool-calls) | tokens in=7167
   out=6019 reasoning=23323`, the assistant summary, `[step] finished (stop)`, quality **100/100
   (grade S, AAA-ready), 60 parts, 5 materials, 10480 triangles**, and exported the complete bundle
   (`models/gilded-sapphire-treasure-chest.model.json` + `exports/gilded-sapphire-treasure-chest/
   {obj,mtl,jbmodel.json,jbs}`), exit 0. This confirms the same model as the local OpenCode
   default works end-to-end out of the box with the new heartbeat/`--thinking`/timeout/compact
   prompt.
5. **Full recipe generation with the same model at lower reasoning effort** (`--model
   "opencode-go/deepseek-v4.1-flash#low"`, prompt `a small wooden treasure chest with iron bands
   and a brass lock`, `--single-pass`): completed in **126.4 s** with `[wait]` heartbeat lines every
   10 s during the quiet reasoning period, then streamed `[thinking]` reasoning text, `[tool]
   write [completed]`, `[step] finished (tool-calls)` with tokens, quality **97/100 (grade S,
   AAA-ready), 61 parts, 5 materials, 3932 triangles**, final AI summary and the exported bundle
   (`models/small-wooden-treasure-chest.model.json` + `exports/small-wooden-treasure-chest/{obj,
   mtl,jbmodel.json,jbs}`).
6. An earlier full run with the uncapped prompt (no `--thinking`) took **~9.5 minutes** including
   one automatic retry after a provider `WebSocket closed with code 1006` at 2m39s; it produced a
   182-part, 42 KB recipe that builds to **100/100 (grade S, AAA-ready)** (`models/starship-hauler-1.model.json`).
   That run motivated the 1800 s default timeout, heartbeat, `--thinking`, Cancel and the more
   compact part-count guidance.

### 6.1 Findings and fixes for the "generation hangs forever" report

Investigation of the user's Studio attempts (DB session timestamps + live `opencode` processes):

- A full recipe run on the default reasoning model spends minutes in hidden reasoning: stdout may
  contain only `step_start` and the model's first step can take 2–5+ minutes before the tool write
  and text appear. The old 300 s timeout cancelled legitimate runs, the log showed nothing new
  during reasoning, and closing Studio left the `opencode run` child alive and still generating
  (one orphaned run later wrote `models/starship-hauler-1.model.json` at ~9.5 min).
- Fixes verified: default timeout raised to **1800 s**; **`--thinking`** added so visible reasoning
  streams; **10 s `HEARTBEAT`** events render an updating wait row in Studio and `[wait]` lines in
  the CLI; **Cancel** button (and dispose) calls `OpenCodeClient.cancel()` to kill the child
  process; the Model field shows `OpenCode default` so blank uses the same default model as local
  OpenCode (no forced model); recipe guidance now targets 24–60 parts / max 80 to keep reasoning and
  output bounded; the start-of-run log explains multi-minute runs and the heartbeat.
- Result: with the tuned prompt the same default model completed in **155.7 s** (60 parts, 100/100,
  exported), and `#low` variant in **126.4 s** (61 parts, 97/100); both streamed heartbeat wait lines
  and thinking text. Real CLI runs, heartbeat lines, thinking stream, tool event, timeout/cancel
  tests and journey heartbeat/Cancel assertions all pass.

Automated CI coverage still uses fake executable scripts and an in-process fake streaming client
(`StudioUiJourney.FakeStreamingModelClient`); no live model call is made by `./gradlew test` or
`uiJourney`. The live runs above were manual diagnostics on the user's machine.

## 7. Xbox One controller verification

- **Automated:** `ControllerManagerTest` (5 tests: hot-plug, active fallback, device replacement, button edges, sticks, trigger zoom, rumble dispatch, signals, validation), `XboxMappingTest` (3 tests: full GLFW/Xbox button map, trigger normalization, backend metadata), `StudioControllerBindingsTest` (1 test: Studio play/pause/stop/undo/redo + camera/zoom bindings). All pass in the 190-test run above.
- **Physical hardware detection:** an Xbox Wireless Controller was detected earlier (`slot 0`, GUID `050000005e040000130b000009050000`, HUD `connected - Xbox Wireless Controller`), and Studio logs `Controller connected: ...` and shows a `PAD` pill. Automated tests do not press physical buttons.

## 8. Reproducibility

```bash
./gradlew clean build
./gradlew test --rerun-tasks --console=plain
xvfb-run -a -s "-screen 0 1440x900x24" env LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :client-desktop:uiJourney --console=plain
# on the desktop / hardware GL:
./gradlew :client-desktop:uiJourney
./run.sh                       # Studio
./run.sh model doctor
./run.sh model schema
./gradlew :client-desktop:run --args="demo"
```

Studio verification properties: `javablocks.studio.theme=dark|light|contrast`,
`javablocks.studio.select=<node>`, `javablocks.studio.open=palette|ai|help|model`,
`javablocks.modelWorkspace=<dir>`, `javablocks.opencode.bin=<path>`,
`javablocks.model.timeoutSeconds=<n>`, `javablocks.studio.maxFrames=N`,
`javablocks.studio.screenshotFrame=N`, `javablocks.studio.screenshot=path.png`,
`javablocks.studio.windowWidth/Height`. See [UI_GUIDE.md](UI_GUIDE.md) and
[MODEL_CREATOR.md](MODEL_CREATOR.md).

## 9. Out of scope for runtime verification

Android APK, iOS IPA, GWT web bundle, controller hardware vibration, non-Xbox gamepads, automated
physical button/stick presses, physical mouse/keyboard feel, platform window-manager decoration
variations (Windows/macOS/Wayland/HiDPI scaling), cloud deployment, payment processing and live
multi-user editing were not executable in this environment. Live OpenCode prompting from Studio
and true token-by-token AI text streaming (limited by the installed OpenCode CLI) remain manual /
CLI-dependent checks; the streaming parser, phase pipeline, CLI log and Studio live log/indicator
are verified with controlled fake streams and real CLI protocol probes. See
[CONTROLLER_SUPPORT.md](CONTROLLER_SUPPORT.md), [UI_GUIDE.md](UI_GUIDE.md),
[MODEL_CREATOR.md](MODEL_CREATOR.md) and [LIMITATIONS.md](LIMITATIONS.md).
