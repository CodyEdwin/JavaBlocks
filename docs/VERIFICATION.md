# Verification Record

**Date:** 2026-12-27  
**Workspace:** `/home/reich/Projects/Java/JavaBlocks`  
**Environment:** Linux (Arch-like), OpenJDK 21.0.13.1, Gradle 8.8 wrapper, 4 CPU cores, AMD Radeon R9 M360 (Mesa radeonsi, OpenGL 4.6 Core), primary display 1600×900. Headless smoke runs use `xvfb-run` with Mesa software rendering (`LIBGL_ALWAYS_SOFTWARE=1`); interactive/GPU checks use `DISPLAY=:0.0` without that flag.

## 1. Full build

Command:

```bash
./gradlew clean build --console=plain
```

Result: **BUILD SUCCESSFUL in 32s** — 94 actionable tasks (60 executed, 34 from cache). All 14 Gradle modules compiled, tested, packaged and checked, including the new `ui` module (`ui.jar`) and the rebuilt Studio in `editor`.

## 2. Fresh test run (no build cache)

Command:

```bash
./gradlew test --rerun-tasks --console=plain
```

Result: **BUILD SUCCESSFUL in 1m 7s** — 54 actionable tasks executed. Test-result XML aggregation:

```
suites 30   tests 127   failures 0   errors 0   skipped 0
```

Suites:

| Module | Test classes |
|---|---|
| core (13 suites) | MathAndSignalTest, SceneTreeTest, EcsWorldTest, SceneSerializerTest, ProfilerAndResourcePathTest, RenderPipelineTest, PhysicsTest, AudioTest, InputAndAccessibilityTest, ControllerManagerTest, NetworkingTest, ScriptingTest, AiAndProcGenTest |
| ui (2 suites, 18 tests) | UiThemeAndAssetsTest (8), UiModelsTest (10) |
| editor (5 suites, 16 tests) | EditorModelTest, StudioControllerBindingsTest, StudioThemeTest (3), StudioWindowTest (5), input.XboxMappingTest |
| assets | AssetsTest |
| plugins | PluginManagerTest |
| opencode | OpenCodeIntegrationTest |
| marketplace | MarketplaceServicesTest |
| server | ApiServerTest |
| client-android / ios / html | AndroidPlatformAdapterTest, IosPlatformAdapterTest, HtmlPlatformAdapterTest |
| tools | CliProcessorTest |
| benchmarks | BenchmarkSuiteTest |

New GL-free UI coverage:

- **`UiThemeAndAssetsTest`** — Studio Dark is the default dark theme and passes `contrastFailures()`; dark high-contrast and light also pass the WCAG checks; contrast math extremes (21:1, 1:1, luminance alpha independence); spacing/radius tokens; all 32 named icons rasterise with usable ink coverage, differ from each other and reject unknown names/small sizes; rounded/outline mask clamping and transparent interior; `UiDrawables.roundedPixmap` fill/border/transparent pixels; the documented style catalog constants.
- **`UiModelsTest`** — tree expansion/collapse/depth, badges, filter ancestor retention + auto-expand + restore, selection visibility, Up/Down wrapping, Left/Right collapse/expand/descend, leaf handling, mutation/validation; toast level defaults, expiry/progress, negative-delta guard, max-visible eviction, dismiss/clear/validation; command palette title-first ranking, fuzzy subsequence, multi-token AND matching, no-result state, wrap navigation, execute/close, duplicate/blank validation.
- **`StudioThemeTest`** — theme key normalisation defaults to dark, light/contrast mapping, material preset uniqueness/display names.
- **`StudioWindowTest`** — window fitting on 1920×1080, 1600×900, 1366×768, 1280×720, 1024×600 and null/tiny usable bounds; window never exceeds the usable desktop and reserves title-bar/taskbar margin.

Existing notable integration coverage still passes unchanged: real TCP multiplayer loopback, full HTTP marketplace/social/cloud-save/analytics round-trip, editor undo/redo/console/play/plugin/hot-reload, OpenCode NDJSON/session/scaffold tests, Xbox mapping/controller-manager tests and benchmark correctness.

## 3. Benchmarks

The benchmark module compiles and `BenchmarkSuiteTest` passes in the fresh test run above. The recorded report remains [BENCHMARK_RESULTS.md](BENCHMARK_RESULTS.md); benchmarks were not modified or re-run for this UI-only change.

## 4. Studio UI verification

### 4.1 Scripted end-to-end UI journey

Command (software GL under Xvfb; the real app, real Scene2D `Stage` mouse/key events, real skin/renderer):

```bash
xvfb-run -a -s "-screen 0 1440x900x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  ./gradlew :client-desktop:uiJourney --console=plain
```

Result: **BUILD SUCCESSFUL**, `[UI-JOURNEY] UI journey PASSED`, **74 PASS / 0 FAIL**. Full transcript and 13 inspected screenshots are written to `client-desktop/build/ui-journey/` (`journey-report.txt`, `journey_01_tree_collapsed.png` … `journey_13_new_scene.png`).

Journey assertions cover:

| Area | Verified behaviour |
|---|---|
| Initial state | 10-node starter scene, Studio Dark default, 10 rendered tree rows, EDIT mode, status bar present, compact inspector default expansion (`Node`/`Details` collapsed, `Transform`/`Appearance` expanded) |
| Scene tree | Clicking the `GoldOrb` row selects it and updates inspector header/fields; `Down`/`Up` keyboard navigation moves selection to `Pedestal` and back; clicking the `Environment` chevron collapses to 2 rows and expands back to 10 |
| Command palette | Toolbar button opens it and focuses search; typing `add cube` through `Stage.keyTyped` ranks `Add Cube` first and filters to one result; `Enter` executes, closes the palette, adds `Cube`, selects it, refreshes tree to 11 nodes, updates inspector and raises a toast |
| Undo + material chips | Toolbar Undo removes `Cube` and returns to 10 nodes; selecting `GoldOrb`; clicking the `Brushed Steel` chip fills the material field and marks the chip checked **without** changing the model yet; `Apply Changes` applies `brushed_steel` (visible in the 3D preview and inspector) with status + toast |
| Collapsible inspector | Clicking `NODE` header expands it and exposes the editable name field; clicking again collapses it |
| Runtime theme switch | Theme toolbar button rebuilds Studio in Light mode; selection, edited material and 10 tree rows survive; theme toast shown; toggling back restores Dark mode |
| Console | Clicking focuses the console input; typing `spawn Crate cube gold` + Enter creates and selects `Crate` |
| Playback | Play button enters `PLAY` mode and updates button states; Pause enters `PAUSED`; Stop returns to `EDIT` and restores button states |
| AI window | AI Help opens the floating window and focuses the prompt; typing fills it and hides the custom placeholder; Esc closes the window |
| Help + shortcuts | `F1` opens the modal shortcut dialog; Esc closes it; `Ctrl+Z` undoes console spawn; `Ctrl+Y` restores `Crate`; `Ctrl+K` opens/closes the palette; `Ctrl+S` writes `studio_scene.jbs`; `Ctrl+N` creates a new empty `Scene` |

### 4.2 Window sizing on a 1600×900 display

The user's desktop is 1600×900. `StudioWindow` reserves 32 px horizontally and 72 px vertically around AWT's usable desktop bounds, clamps the preferred 1440×900 size and centres the window.

Measured with `xdotool getwindowgeometry` while Studio was running on `DISPLAY=:0.0`:

```
screen: 1600 900
WINDOW=69206023
X=80
Y=63
WIDTH=1440
HEIGHT=801
```

The window client area ends at `80+1440=1520` horizontally and `63+801=864` vertically, leaving room for the title bar above and the desktop panel below — **the full window fits on screen**. On 1366×768 or 1280×720 desktops `StudioWindow.fit` clamps further (`StudioWindowTest`), and Studio sizes its console relative to window height (19%, 136–168 px) so the viewport, tree and inspector still fit.

### 4.3 Hardware screenshots (inspected)

Captured on `DISPLAY=:0.0` with the AMD Radeon R9 M360 and inspected visually. Final images in `docs/images/`:

| State | Command properties | Output |
|---|---|---|
| Default dark | `-Djavablocks.studio.maxFrames=140 -Djavablocks.studio.screenshotFrame=128` | `studio.png`, 1440×801, FPS 60 green, toast bottom-left, full inspector with all 8 chips |
| GoldOrb selected | `-Djavablocks.studio.select=GoldOrb` | `studio-mesh.png`, 1440×801, FPS 60, Gold chip checked, material field `gold` |
| Light mode | `-Djavablocks.studio.theme=light` | `studio-light.png`, 1440×801, FPS 60, light canvas/panels/chips/console |
| Command palette | `-Djavablocks.studio.open=palette` | `studio-palette.png`, 1440×801, search icon + placeholder, ranked rows, shortcut keycaps, footer hints |
| AI window | `-Djavablocks.studio.open=ai` | `studio-ai.png`, 1440×801, floating window below viewport overlay row, prompt placeholder, status, Ask button |
| Shortcut help | `-Djavablocks.studio.open=help` | `studio-help.png`, 1440×801, modal dialog over dimmed workspace |

Fresh verification run (GoldOrb, hardware):

```
JavaBlocks Studio screenshot saved: /tmp/opencode/verify_studio_hw.png
BUILD SUCCESSFUL
verify_studio_hw.png 1440 x 801
```

Software Xvfb smoke runs (`maxFrames=30`, `LIBGL_ALWAYS_SOFTWARE=1`) also completed with `BUILD SUCCESSFUL`.

### 4.4 Runtime defects found and fixed during UI verification

- **Initially generated 1440×900 window was taller than the user's 1600×900 desktop once title bar/decorations were added.** Fixed with `StudioWindow` usable-bounds clamping/centring in both desktop launchers, `StudioWindowTest`, and proportional console height.
- **LibGDX `Window` draws its title inside top padding**, so the first themed window had the title overlapping content; reserved title-bar space in `UiComponents.window` (42 px) and `UiDialogs.dialog` (46 px), and added a `floating` `WindowStyle` without a dimming scrim for the AI copilot.
- **LibGDX hides `TextField` placeholder text while focused**, so focused palette/AI inputs looked blank; added `Stack`-based custom placeholders that hide only when text is entered.
- **Plain `Button`s toggle their internal checked state**, so action buttons using styles with a `checked` drawable would stick highlighted; checked drawables are now registered only for toggle styles (`tab`, `toggle`, `chip`).
- **Toasts overlapped the viewport Reset View button / AI window**; moved the host to the bottom-left of the viewport above the console with oldest-on-top stacking.
- **Inspector clipped horizontally/vertically** from content wider than the scroll viewport and tall stacked transform captions; tightened paddings, constrained widths and switched Transform to compact `Position / Rotation / Scale` form rows so all material chips and the material field are visible at 1440×801.
- **Light-mode viewport hint chips were dark-on-dark**; light palette `viewportChrome` is now a light frosted surface and light console uses a light surface for readable dark text.
- **String tooltip and runtime theme rebuild leftovers**: tooltips/actors are rebuilt on theme switch; palette/shortcut overlay state is closed before disposing the old stage; scene tree expansion, selection and edited model state are preserved.

## 5. Desktop runtime smoke tests (Neon Plaza PBR demo)

### GPU run (hardware accelerated — interactive target)

```bash
env DISPLAY=:0.0 ./gradlew :client-desktop:run --args="demo --frames 100 --screenshot /tmp/opencode/verify_demo_hw.png" --console=plain
```

Observed output:

```
JavaBlocks demo GL: AMD | AMD Radeon R9 M360 (radeonsi, verde, ACO, DRM 3.64, 7.3.11-arch1-2) | 4.6 (Core Profile) Mesa 26.3.3-arch1.1
JavaBlocks demo: RenderStats[renderedMeshes=18, submittedMeshes=18, culledMeshes=0, shadowCasters=12, drawCalls=30,
triangles=12738, transparentMeshes=2, hdrFramebuffer=true, shadowPass=true, bloomPass=true, quality=HIGH]
JavaBlocks demo screenshot saved: /tmp/opencode/verify_demo_hw.png
JavaBlocks demo at frame 90: fps=61 RenderStats[...quality=HIGH]
BUILD SUCCESSFUL
```

**~60 FPS at the vsync cap at HIGH quality** (1280×720, HDR RGBA16F, 12 shadow casters, bloom, ACES, FXAA) on the AMD Radeon R9 M360. No quality settings were reduced. (`fps=61` is LibGDX's 1-second frame counter rounding around the 60 Hz vsync cap; earlier runs report 60.)

### Software Xvfb smoke

```bash
xvfb-run -a -s "-screen 0 1280x720x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  ./gradlew :client-desktop:run --args="demo --frames 24 --screenshot /tmp/opencode/verify_demo_xvfb.png" --console=plain
```

Observed: `Mesa | llvmpipe (LLVM 23.1.7, 256 bits) | 4.6 ...`; identical `RenderStats` (`renderedMeshes=18`, `shadowCasters=12`, `hdrFramebuffer=true`, `shadowPass=true`, `bloomPass=true`, `quality=HIGH`); `BUILD SUCCESSFUL`.

> **Important:** `LIBGL_ALWAYS_SOFTWARE=1` forces CPU llvmpipe and single-digit/low FPS; it is only for headless CI/smoke testing. Interactive play must not set it. The bundled Neon Plaza screenshot was captured with the Xbox Wireless Controller connected and hardware GL.

## 6. Real OpenCode CLI smoke (OpenCode Go subscription path)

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

This is the exact `opencode run --format json --auto` invocation shape and event schema parsed by `OpenCodeCliClient` (verified with stub-executable tests, including session continuation). Studio's AI window opens, focuses its prompt, accepts input, hides the placeholder and closes on Esc in the UI journey; no live model call is issued automatically during automated tests.

## 7. Xbox One controller verification

- **Automated:** `ControllerManagerTest` (5 tests: hot-plug, active fallback, device replacement, button edges, sticks, trigger zoom, rumble dispatch, signals, validation), `XboxMappingTest` (3 tests: full GLFW/Xbox button map, trigger normalization, backend metadata), `StudioControllerBindingsTest` (1 test: Studio play/pause/stop/undo/redo + camera/zoom bindings). All pass in the 127-test run above.
- **Physical hardware detection:** the user connected an **Xbox Wireless Controller**; earlier 30-frame demo run printed `JavaBlocks demo controller connected: Xbox Wireless Controller (slot 0, guid 050000005e040000130b000009050000)` and updated the HUD to `Xbox One: connected - Xbox Wireless Controller`. This is stored at [docs/images/neon-plaza-demo.png](images/neon-plaza-demo.png).
- **Studio:** logs `Controller connected: Xbox Wireless Controller (slot 0)` and shows the connected device in a `PAD  <name>` pill in the new status bar (replacing the old toolbar FPS suffix).

## 8. Reproducibility

```bash
./gradlew clean build
./gradlew test --rerun-tasks --console=plain
xvfb-run -a -s "-screen 0 1440x900x24" env LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :client-desktop:uiJourney --console=plain
# on the desktop / hardware GL:
./gradlew :client-desktop:run --args="studio"
./gradlew :client-desktop:run --args="demo"
```

Studio verification properties: `javablocks.studio.theme=dark|light|contrast`, `javablocks.studio.select=<node>`, `javablocks.studio.open=palette|ai|help`, `javablocks.studio.maxFrames=N`, `javablocks.studio.screenshotFrame=N`, `javablocks.studio.screenshot=path.png`, `javablocks.studio.windowWidth/Height`. See [UI_GUIDE.md](UI_GUIDE.md).

## 9. Out of scope for runtime verification

Android APK, iOS IPA, GWT web bundle, controller hardware vibration, non-Xbox gamepads, automated physical button/stick presses, physical mouse/keyboard feel, platform window-manager decoration variations (Windows/macOS/Wayland/HiDPI scaling), cloud deployment, payment processing and live multi-user editing were not executable in this environment. The UI journey drives real Scene2D events under Xvfb; the window-fit geometry was measured on the real 1600×900 X display; physical controller button feel and live OpenCode prompting remain manual checks. See [CONTROLLER_SUPPORT.md](CONTROLLER_SUPPORT.md), [UI_GUIDE.md](UI_GUIDE.md) and [LIMITATIONS.md](LIMITATIONS.md).
