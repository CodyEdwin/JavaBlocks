# JavaBlocks UI Guide

The `ui` module is JavaBlocks' in-house Scene2D design system and component library. It powers
JavaBlocks Studio end-to-end and is reusable by any tool, plugin panel, launcher or game menu that
already depends on LibGDX. Everything is generated at runtime from pure Java and theme tokens:
there are **no external images, atlas files, font files, JSON skins or third-party UI libraries** in
the dependency graph.

![JavaBlocks Studio dark mode](images/studio.png)

![JavaBlocks Studio light mode](images/studio-light.png)

---

## 1. Design principles

1. **Clarity first for human creators.** Actions use plain verbs with icons (`New`, `Save`, `Play`,
   `Apply Changes`), primary actions use a single accent fill, and every control has a hover and
   disabled state. The starter scene is immediately visible and editable.
2. **Progressive disclosure.** The inspector shows only what is useful for the current node in
   compact cards: `Node`, `Transform`, `Appearance` and `Details`. `Node` and `Details` start
   collapsed so selected-node properties and all eight material chips are visible without scrolling.
3. **Feedback for every action.** Save, undo/redo, play/pause/stop, add/delete, apply, controller
   connection, theme switches and AI results update the coloured status bar **and** raise a toast.
4. **Accessible contrast by construction.** Token pairs are checked against WCAG AA at build/test
   time (`UiTheme.contrastFailures()`); all three palettes (dark, dark high-contrast, light) pass.
5. **Generated, portable visuals.** Rounded nine-patches, pills, checkboxes, scrollbars and 33 icons
   are rasterised from alpha masks and tinted from tokens (`UiIconMasks`, `UiRoundedMask`,
   `UiDrawables`). Nothing needs to be shipped as binary art.
6. **Dark by default, light on demand.** `UiTheme.studioDark()` is the default for Studio. Light
   mode is a full peer theme, not an afterthought: switching rebuilds the UI from the same component
   code and preserves scene state, selection, tree expansion and edited material.
7. **Fit the screen.** `StudioWindow` clamps the initial window to the usable desktop area with room
   for title bars/taskbars, and the layout adapts its console height so the full interface fits on
   1600×900, 1366×768 and 1280×720 displays.
8. **Tested beyond pixels.** GL-free models (themes, icon/mask generators, tree, toasts, command
   palette) have JUnit tests; Studio has a scripted end-to-end UI journey under a real (virtual)
   display.

---

## 2. Quick start

```groovy
// settings.gradle
include 'ui'
```

```groovy
// your-module/build.gradle
dependencies {
    implementation project(':ui')
}
```

```java
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.javablocks.ui.*;

Skin skin = UiSkinBuilder.build();                    // Studio Dark (default)
// Skin light = UiSkinBuilder.build(UiTheme.light());
// Skin contrast = UiSkinBuilder.build(UiTheme.studioDarkHighContrast());
// Custom tokens: Skin custom = UiSkinBuilder.build(myTheme);

UiCollapsibleSection section = new UiCollapsibleSection(skin, "Transform", "camera", true, "Local");
section.content().add(UiComponents.field(skin, "compact", "X")).width(80f).height(28f);

UiStatusBar status = new UiStatusBar(skin);
status.setMessage("Ready", UiStatusBar.Tone.INFO);
status.setStats("Nodes 10  |  Meshes 8");
status.setFps(60);
```

The returned `Skin` owns every generated `Texture`, `BitmapFont` and drawable; dispose it with
`skin.dispose()`.

`UiSkinBuilder.build()` registers:

| Class | Names |
|---|---|
| `LabelStyle` | `default`, `body`, `caption`, `muted`, `heading`, `subtitle`, `title`, `brand`, `badge`, `mono`, `accent`, `success`, `warning`, `danger`, `info`, `console`, `console-command`, `console-warn`, `console-error`, `tooltip` |
| `TextButtonStyle` / `ImageTextButtonStyle` | `primary`, `secondary`, `ghost`, `danger`, `tool`, `tab`, `toggle`, `chip`, `selected` |
| `ImageButtonStyle` | `icon`, `icon-raised` |
| `TextFieldStyle` | `default`, `search`, `compact`, `console` |
| `CheckBoxStyle` | `default` |
| `ScrollPaneStyle` | `default` |
| `WindowStyle` | `default`, `dialog`, `floating` |
| `TextTooltipStyle` | `default` |
| `ListStyle`, `SelectBoxStyle`, `SliderStyle` | `default` |
| `Drawable` | `ui-white`, `canvas`, `brand-logo`, `panel`, `toolbar`, `section`, `card`, `window`, `window-scrim`, `viewport-chip`, `palette`, `palette-item`, `tooltip`, `row-selected`, `row-hover`, `kbd`, `field`, `field-focused`, `field-disabled`, `search`, `search-focused`, `compact`, `compact-focused`, `console-field`, `console-field-focused`, `scroll-track-v/h`, `scroll-knob-v/h`, `pill-neutral/accent/success/warning/danger/info/muted`, `toast`, `toast-info/success/warning/error`, `btn-*` state drawables, `check-*`, `icon-<name>` |
| `UiTheme` | `theme` (retrieve with `UiComponents.theme(skin)` or `skin.get("theme", UiTheme.class)`) |

Only toggle-style buttons (`tab`, `toggle`, `chip`) expose a `checked` look. Plain action buttons
leave LibGDX's internal checked drawables `null` so clicking them never leaves them stuck highlighted.

---

## 3. Theme tokens

### 3.1 Palettes

`UiPalette` is an immutable set of semantic colour roles. Components never use raw colours, so a new
palette restyles every screen. Three presets ship:

| Preset | Constructor | Notes |
|---|---|---|
| Studio Dark (default) | `UiTheme.studioDark()` | Deep navy surfaces, cobalt primary fill, teal secondary, AA-verified text |
| Studio Dark High Contrast | `UiTheme.studioDarkHighContrast()` | Boosts muted text, borders, focus ring and selection for low-light/accessibility |
| Light | `UiTheme.light()` | Light `#E9EFF6` canvas, white surfaces, darker accent for white text, light viewport chips & console |

Key dark tokens (approximate sRGB):

| Token | Dark | Light | Role |
|---|---|---|---|
| `canvas` | `#070A12` | `#E9EFF6` | Backdrop / clear colour |
| `background` | `#0C111C` | `#F3F6FB` | Input fields, nested backgrounds |
| `surface` | `#121928` | `#FFFFFF` | Panels, toolbars, windows |
| `surfaceRaised` | `#182236` | `#FFFFFF` | Cards, section cards, raised buttons |
| `surfaceHover` | `#1E2B45` | `#E9F0FA` | Hover fill |
| `surfacePressed` | `#0F1626` | `#DEE8F5` | Pressed fill |
| `border` / `borderStrong` | `#24314A` / `#394B6D` | `#D7E0ED` / `#B8C5DA` | Hairlines and emphasised outlines |
| `textPrimary` | `#EEF3FF` | `#172033` | Body copy (≥7:1 on panels) |
| `textSecondary` | `#B7C4DC` | `#47546D` | Secondary copy |
| `textMuted` | `#8493B0` | `#616F89` | Captions, placeholders (≥4.5:1) |
| `textDisabled` | `#58657E` | `#9AA6BA` | Disabled labels |
| `accent` | `#2564E0` | `#2460DA` | Primary button fill (white text ≥4.5:1) |
| `accentHover` / `accentPressed` | `#2E6FE8` / `#1C52C7` | lighter / darker fill | Primary button states |
| `accentSoft` | `#1A2D52` | `#E0EBFF` | Selected rows, checked toggles/chips |
| `accentText` | `#FFFFFF` | `#FFFFFF` | Text/icons on accent fill |
| `accentOnSurface` | `#73ABFF` | `#2460DA` | Accent-coloured text/icons on surfaces |
| `secondary` | `#3ED6C4` | `#0E8F82` | Secondary brand accent |
| `success` / `warning` / `danger` / `info` | `#3DDC97` / `#FFB454` / `#FF5D6C` / `#62B8FF` | darker AA variants | Status semantics |
| `selection` / `selectionBorder` | `#1C355E` / `#4D8DFF` | `#D9E7FF` / `#2E6FE8` | Selected tree rows |
| `focusRing` | `#7FB0FF` | `#2E6FE8` | High-visibility focus accents |
| `scrim` | black 72% | navy 45% | Modal scrims behind dialogs |
| `consoleBackground` | `#080C15` | `#F1F5FB` | Console log/surface binding |
| `viewportChrome` | navy 86% | near-white 92% | Translucent viewport overlay chips |

Contrast helpers are public:

```java
double ratio = UiTheme.contrast(Color.WHITE, color);     // WCAG 2.x contrast ratio 1..21
double lum = UiTheme.relativeLuminance(color);           // sRGB relative luminance
List<String> problems = theme.contrastFailures();        // empty when the theme passes the bar
Color mixed = UiTheme.mix(palette.surface, palette.accent, 0.2f);
Color alpha = UiTheme.withAlpha(palette.border, 0.45f);
```

`contrastFailures()` enforces ≥7:1 for primary text on surfaces/backgrounds/raised surfaces, ≥4.5:1
for secondary/muted/accent-on-surface/button/chip/pill text and console text, and ≥3:1 for semantic
status colours. `UiThemeAndAssetsTest` asserts all three presets pass.

### 3.2 Metrics and typography

`UiTheme` also exposes layout tokens consumed by the skin and components:

| Token group | Values |
|---|---|
| Spacing scale | `spacingUnit = 4`; `theme.space(n)` = 4, 8, 12, 16, 24… px |
| Radii | `radiusSmall = 6`, `radiusMedium = 10`, `radiusLarge = 14`, `radiusPill = 18` |
| Borders | `borderWidth = 1` px (2 px outlines for focus/checkbox masks) |
| Controls | `controlHeight = 34`, `controlHeightSmall = 28`, `fieldHeight = 32`, `toolbarHeight = 60`, `statusBarHeight = 30` |
| Typography scale | caption 0.78×, body 0.95×, subtitle 1.06×, heading 1.22×, title 1.46× over LibGDX's bundled bitmap font |

The default LibGDX bitmap font is used deliberately: it is already inside `gdx.jar`, so the UI has no
external font assets. Textures use linear filtering, and fonts are instantiated per scale and
disposed with the skin.

---

## 4. Generated assets

### 4.1 Icons (`UiIconMasks`)

33 monochrome icons are defined as vector-like signed shape combinators on a 24×24 grid and
rasterised with 3×3 supersampling to any square pixel size:

```
cube, sphere, folder, layers, play, pause, stop, plus, trash, save, undo, redo,
sparkles, terminal, controller, search, settings, eye, chevronDown, chevronRight,
close, check, warning, info, refresh, scene, code, camera, light, dot, sun, moon, loader
```

```java
List<String> names = UiIconMasks.names();
byte[] alpha = UiIconMasks.rasterize("cube", 20);   // 0..255 per pixel, GL-free
int ink = UiIconMasks.coverage(alpha, 20);
String ascii = UiIconMasks.preview("check", 16);    // '#' / '.' test preview
```

`UiSkinBuilder` turns every icon into a white alpha texture registered as `icon-<name>` (18 px
minimum display size). Components tint it with `.tint(color)` (`UiComponents.iconDrawable`) or by
setting an `Image`'s colour. It also registers a `ProgressBarStyle "default"` built from the
`progress-track`/`progress-fill` nine-patches (used by the Model AI running indicator). Adding an
icon means adding its name to `UiIconMasks.names()` and a `case` in `shape(String)` returning a
`Shape`.

### 4.2 Rounded masks and nine-patches (`UiRoundedMask`, `UiDrawables`)

`UiRoundedMask.rasterize(size, radius)` produces anti-aliased rounded-rectangle alpha masks;
`rasterizeOutline(size, radius, borderWidth)` produces ring masks. `UiDrawables` builds nine-patch
drawables from them:

```java
NinePatchDrawable rounded = UiDrawables.rounded(
        skin, "my-panel", palette.surface, palette.border, 12f, 1);
NinePatchDrawable padded = UiDrawables.rounded(
        skin, "my-chip", palette.accentSoft, palette.accent, 12f, 1, 11f, 5f);
TextureRegionDrawable check = UiDrawables.checkbox(
        skin, "check-on", palette.accent, palette.accentHover, palette.accentText);
```

- The generated texture size is `2 × (radius + 1) + 2`; corners stay pixel-accurate while the 2 px
  middle band stretches. Padding is exposed as widget padding (`left/right/top/bottom`).
- Fill and border are composited from an outer mask and an inset inner mask, so rounded corners and
  partial-alpha anti-aliasing stay smooth in every theme.
- `UiDrawables.roundedPixmap(...)` returns a `Pixmap` for pixel-level tests without GL.
- `UiDrawables.tint(Drawable, Color)` handles both `TextureRegionDrawable` and `NinePatchDrawable`
  safely (LibGDX's `Drawable` interface itself has no `tint` method).
- `UiDrawables.white(skin)` provides the shared 1×1 white drawable (`ui-white`) used by separators,
  cursors and selections.

---

## 5. Component catalogue

All factories live in `UiComponents`; GL-free models and Scene2D widgets are separate classes.

### 5.1 Labels and buttons

```java
Label heading = UiComponents.heading(skin, "Transform");
Label caption = UiComponents.caption(skin, "3 nodes selected");
Label muted   = UiComponents.muted(skin, "Right-drag to orbit");
Label badge   = UiComponents.badge(skin, "SCENE");
Label wrapped = UiComponents.wrappedMuted(skin, "Long hint text that wraps...");

TextButton primary   = UiComponents.primaryButton(skin, "Apply Changes", this::apply);
ImageTextButton play = UiComponents.primaryButton(skin, "Play", "play", this::play);
TextButton secondary = UiComponents.secondaryButton(skin, "Cancel", this::cancel);
TextButton ghost     = UiComponents.ghostButton(skin, "Revert", this::revert);
TextButton danger    = UiComponents.dangerButton(skin, "Delete", this::delete);
ImageTextButton tool = UiComponents.toolButton(skin, "Save", "save", this::save);
ImageButton icon     = UiComponents.iconButton(skin, "search", "Command palette (Ctrl+K)", this::openPalette);
ImageButton raised   = UiComponents.raisedIconButton(skin, "undo", "Undo (Ctrl+Z)", this::undo);
TextButton chip      = UiComponents.chip(skin, "Gold", selected, () -> select("gold"));
TextButton toggle    = UiComponents.toggleButton(skin, "Visible", true, () -> toggle());
UiComponents.tooltip(icon, skin, "Command palette (Ctrl+K)");
```

- `primaryButton(skin, text, icon, action)` and `toolButton(...)` return `ImageTextButton` (which
  extends `Button`, not `TextButton`). Store them as `ImageTextButton` or `Button`.
- Button styles: `primary` (accent fill), `secondary` (neutral raised surface), `ghost` (quiet
  borderless), `danger` (soft red tint with full-contrast text), `tool` (toolbar icon+text), `tab`,
  `toggle`, `chip` (pill), `selected`. Icon-only: `icon` (transparent until hover) and
  `icon-raised` (always outlined).
- Disabled buttons ignore clicks (`Button` checks `isDisabled`) and use muted text/background.

### 5.2 Text fields, pills, key hints and dividers

```java
TextField name = UiComponents.field(skin, "default", "Node name");
TextField search = UiComponents.field(skin, "search", "Search nodes...");
TextField compact = UiComponents.field(skin, "compact", "0");
TextField console = UiComponents.field(skin, "console", "Type a command...");

Table ok   = UiComponents.pill(skin, "FPS 60", "success");   // also neutral/accent/warning/danger/info/muted
Table hint = UiComponents.keyHint(skin, "Ctrl+K", "Commands");
Image hLine = UiComponents.divider(skin);
Image vLine = UiComponents.verticalDivider(skin);
```

Pills evaluate text contrast against their tinted background and fall back to `textPrimary` when a
tone would not reach 4.5:1. Key hints wrap a keycap (`kbd` drawable) and an optional caption.

> LibGDX does not draw `TextField` placeholder text while the field is focused. For always-focused
> inputs (command palette search, AI prompt) place a custom placeholder label in a `Stack` above the
> field and hide it while the text is non-empty — see `UiCommandPaletteOverlay`/`StudioApplication`.

### 5.3 Windows and dialogs

```java
// Floating, movable, non-modal window (no stage scrim); top padding reserves the title bar.
Window ai = UiComponents.window(skin, "AI Game Builder  |  OpenCode");
ai.pad(42f, 16f, 14f, 16f);   // already applied by UiComponents.window

// Modal centred dialog with scrim, primary button, Esc/Enter dismissal.
Window help = UiDialogs.message(skin, stage, "Keyboard Shortcuts", bodyText, () -> { });
UiDialogs.center(help, stage);

// Empty themed modal shell for custom content.
Window custom = UiDialogs.dialog(skin, "Preferences");
stage.addActor(custom);
UiDialogs.center(custom, stage);
```

`Window` draws its title inside the top padding area; `UiComponents.window` and `UiDialogs.dialog`
reserve that space automatically (`floating` style has no `stageBackground`, `dialog` uses
`window-scrim`). `UiDialogs.message` closes on its primary button, Esc or Enter.

### 5.4 Status bar (`UiStatusBar`)

```java
UiStatusBar bar = new UiStatusBar(skin);
bar.setMessage("Saved scene", UiStatusBar.Tone.SUCCESS);
bar.setStats("Nodes 10  |  Meshes 8  |  Scripts 0  |  Undo 1");
bar.setMode("EDIT MODE", UiStatusBar.Tone.ACCENT);   // EDIT/PLAY/PAUSED pill
bar.setFps(60);                                      // green ≥50, amber ≥30, red below
bar.setController("Xbox Wireless Controller");       // accent pill; null hides it
```

Tones: `NEUTRAL`, `INFO`, `SUCCESS`, `WARNING`, `ERROR`, `ACCENT`. The message cell is fixed-width
(540 px) with ellipsis; stats centre and pills right-align.

### 5.5 Toast notifications (`UiToastQueue` + `UiToastHost`)

`UiToastQueue` is pure Java and fully unit tested:

```java
UiToastQueue queue = new UiToastQueue(4);                 // max visible (oldest evicted)
UiToastQueue.Toast t = queue.show(UiToastQueue.Level.SUCCESS, "Scene saved", "/path/scene.jbs");
queue.show(UiToastQueue.Level.INFO, "Auto title from level", "Message");       // INFO/SUCCESS/WARNING/ERROR
queue.show(UiToastQueue.Level.WARNING, "Title", "Message", 8f);                // explicit seconds
queue.tick(1f / 60f);                                     // advances and expires toasts
queue.active(); queue.current(); queue.dismiss(t.id()); queue.dismissCurrent(); queue.clear();
```

Default durations: INFO 3.5 s, SUCCESS 3.0 s, WARNING 4.5 s, ERROR 6.0 s. Levels provide default
titles and icons.

`UiToastHost` renders the queue as cards with a tone-coloured border/icon, title, wrapped message and
close button, fading each new card in. Add it directly to the `Stage` (not inside a layout table):

```java
UiToastHost toasts = new UiToastHost(skin);                // or new UiToastHost(skin, queue)
stage.addActor(toasts);
toasts.dock(leftEdge, bottomEdge, topEdge);                // stack grows upward from bottomEdge
toasts.show(UiToastQueue.Level.SUCCESS, "Changes applied", "GoldOrb updated.");
// every frame, before stage.act/draw:
toasts.tick(Gdx.graphics.getDeltaTime());
```

Oldest cards are on top, newest nearest the dock edge. Studio docks toasts at the bottom-left of the
viewport (above the console) so they never cover the viewport overlay buttons or the AI window.

### 5.6 Collapsible section (`UiCollapsibleSection`)

```java
UiCollapsibleSection appearance = new UiCollapsibleSection(skin, "Appearance", "eye", true, "Material");
appearance.content().add(UiComponents.caption(skin, "Presets")).left();
appearance.content().row();
appearance.content().add(presetChips).growX();
appearance.setSummary("Brushed Steel");
appearance.setExpanded(false);   // animated chevron; content is removed from layout when collapsed
appearance.toggle();
if (appearance.isExpanded()) { /* ... */ }
```

Header: animated disclosure chevron (rotates 90° over 0.12 s), optional 15 px icon, uppercase caption
title, right-aligned summary and hover background. `header()` exposes the clickable header table for
automation/tests; `titleLabel()` and `summaryLabel()` are available for custom updates.

### 5.7 Scene tree (`UiTreeModel` + `UiTreeView`)

`UiTreeModel` is GL-free and generic over any key (`Object`):

```java
UiTreeModel model = new UiTreeModel();
var root = model.addRoot(sceneRoot, "Studio Showcase", "scene", "SCENE");
var env = model.addChild(root, environment, "Environment", "folder", "8");
model.addChild(env, floor, "Floor", "cube");

model.setExpanded(env, true);
model.toggle(env);
model.expandAll(); model.collapseAll();
model.setFilter("orb");             // case-insensitive; ancestors auto-expand, matches/descendants stay visible
model.rows();                       // List<Row(entry, depth, expanded, hasChildren, matchesFilter)>
model.findByKey(node);
model.select(entry);                // only succeeds if visible
model.moveSelection(1);             // arrow keys, wraps
model.collapseOrSelectParent();     // Left
model.expandOrSelectFirstChild();   // Right
model.toggleSelected();
```

`UiTreeView` renders the model with an optional inline search field:

```java
UiTreeView tree = new UiTreeView(skin, model, row -> {
    if (row.entry().key() instanceof Node node) editor.select(node);
});
panel.add(tree).grow();
tree.refresh();                     // call after rebuilding the model
tree.visibleRowCount();
tree.row(i); tree.rowActor(i);      // inspection / automation hooks
```

- Rows show indentation, a disclosure chevron for parents (`chevronDown`/`chevronRight`), a tinted
  icon, ellipsized label, optional badge pill and selected/hover backgrounds.
- Clicking a chevron toggles expansion; clicking elsewhere selects and focuses the tree.
- Keyboard: `Up`/`Down` move selection, `Left` collapses or jumps to parent, `Right` expands or
  descends to the first child, `Enter` activates selection. The inline search field filters live and
  preserves the view state when cleared.
- `UiTreeView.act` polls the search field text so backspace/delete filtering works with LibGDX's
  `TextField` event model.

### 5.8 Command palette (`UiCommandPalette` + `UiCommandPaletteOverlay`)

`UiCommandPalette` is a GL-free command registry + fuzzy ranker:

```java
UiCommandPalette palette = new UiCommandPalette();
palette.add("save", "Save Scene", "File", "Ctrl+S", "save", this::save);
palette.add(new UiCommandPalette.Command("play", "Play / Resume", "Scene", "", "play", this::play));

palette.open();
palette.setQuery("sv");            // fuzzy subsequence / multi-token, title hits outrank category/id hits
palette.filtered();                // ranked, stable for ties
palette.selected(); palette.moveSelection(1); palette.setSelectedIndex(0);
palette.executeSelected();         // closes, runs action, returns Command
palette.execute("save");           // run by id
palette.close();
```

Every whitespace token must match title/category/id/shortcut; title exact > prefix > substring >
subsequence > category/shortcut/id-only.

`UiCommandPaletteOverlay` is a full-stage modal overlay added once to the stage:

```java
UiCommandPaletteOverlay overlay = new UiCommandPaletteOverlay(skin, palette, stage);
stage.addActor(overlay);
overlay.open();   // clears query, focuses search, shows scrim + panel; or overlay.toggle()
```

- Search field with magnifier icon and custom placeholder (visible while focused/empty); typed text
  filters as you type.
- Rows show icon, title, category pill and shortcut key hint; scrolls to the highlighted row.
- `Up`/`Down` navigate (wrapping), `Enter` runs, `Esc` or clicking the scrim closes; clicking a row
  runs it. A capture listener intercepts navigation keys before the focused `TextField` consumes them.
- Empty state explains no commands matched and suggests shorter words.

![Command palette](images/studio-palette.png)

---

## 6. Studio on the UI library

`StudioApplication` is rebuilt from these components while keeping `EditorModel`, the controller
input layer and `LibGdxSceneRenderer` behaviour intact.

| Region | Implementation |
|---|---|
| Toolbar | Brand mark (`brand-logo` + cube icon), scene chip, grouped `New`/`Save`, undo/redo icon buttons, `AI Help`, `Model AI`, playback group (`Play` primary, `Pause`, `Stop`), palette/theme/help icon buttons with tooltips |
| Scene panel | `UiTreeView` with live search, node-type icons (scene/folder/cube/sphere/layers/light/code/dot/model) and count badges; `Cube`, `Sphere` and delete buttons below |
| Viewport | Live PBR preview with translucent overlay: `EDIT MODE`/`PLAYING`/`PAUSED` pill, camera hint chip, `Reset View`, `Ctrl+K`/`F1` hint chip, and a `MODEL AI` running chip (spinner + phase + elapsed) while a model generation is in flight. Mouse-wheel zoom is handled by a root-level `Stage` scroll listener gated by a hit test against the viewport (LibGDX 1.13 `Stage.scrolled` targets the hovered `ScrollPane` or stage root rather than hit-testing children), so the wheel zooms the camera when over the viewport and scrolls panels/windows when over them. |
| Inspector | Selection card + `UiCollapsibleSection` cards: `Node` (collapsed by default: name, visible), `Transform` (expanded: horizontal Position/Rotation/Scale rows), `Appearance` (expanded: 8 material chips, material name field), `Details` (collapsed: scene/render stats); sticky `Apply Changes` + revert buttons |
| Console | Coloured per-level lines, output filter field, `Clear`, command input with history (`Up`/`Down`) and Enter submit |
| Status bar | `UiStatusBar` with tone-coloured status message (including `Model AI: <phase> (<elapsed>s)` while generating), scene stats, FPS pill, controller pill and mode pill |
| Overlays | Bottom-left `UiToastHost`, `UiCommandPaletteOverlay`, shortcut `UiDialogs.message`, themed floating AI Game Builder window, and the theme-fitting **AI Model Creator** window (`ModelCreatorPanel`: prompt/name/model/AAA-refine controls, Generate + Cancel buttons, animated loader + progress bar + elapsed/token/cost indicator, live streaming activity log with heartbeat wait ticks, model library, quality report) |

Runtime light/dark switching (`toggleThemeFromUi` → `applyTheme`) disposes and rebuilds the stage and
skin from the new `UiTheme`, then restores selection, tree expansion, edited model state, console
history, the AI window and the Model AI window if they were open. Switching is deferred with a
warning toast while a model generation is running so the live log is preserved.

| Shortcut | Action |
|---|---|
| `Ctrl+K` | Toggle command palette |
| `Ctrl+S` | Save scene (`studio_scene.jbs` or last path) |
| `Ctrl+N` | New scene |
| `Ctrl+Z` / `Ctrl+Shift+Z` or `Ctrl+Y` | Undo / redo |
| `Ctrl+I` | Toggle AI Game Builder |
| `Esc` | Close the focused floating AI / Model AI window |
| `F1` | Keyboard shortcut & controller reference |
| `Delete` | Delete selected node (when a text field is not focused) |
| `Enter` | Apply inspector field / run console command |
| Right-drag / scroll | Orbit / zoom viewport |

Themes: Studio Dark is the default. Toggle light/dark with the sun/moon toolbar button (or command
palette → `Toggle Light / Dark Theme`). Force a theme at launch with
`-Djavablocks.studio.theme=dark|light|contrast`.

Screenshots (captured on AMD Radeon hardware at 1440×801, the clamped client size for a 1600×900
desktop):

| State | Image |
|---|---|
| Default dark, Environment selected | [images/studio.png](images/studio.png) |
| GoldOrb selected with Gold chip highlighted | [images/studio-mesh.png](images/studio-mesh.png) |
| Light mode | [images/studio-light.png](images/studio-light.png) |
| Command palette | [images/studio-palette.png](images/studio-palette.png) |
| AI Game Builder window | [images/studio-ai.png](images/studio-ai.png) |
| AI Model Creator window (idle, 1440×801) | [images/model-creator.png](images/model-creator.png) |
| AI Model Creator running with streamed log | [images/model-creator-streaming.png](images/model-creator-streaming.png) |
| AI Model Creator completed with quality report | [images/model-creator-done.png](images/model-creator-done.png) |
| Generated model inserted into the scene | [images/model-creator-scene.png](images/model-creator-scene.png) |
| Shortcut / controller help dialog | [images/studio-help.png](images/studio-help.png) |

### Window sizing

`StudioWindow` (used by `StudioLauncher.configureStudioWindow`, which both desktop entry points
call) fits the window to `GraphicsEnvironment.getMaximumWindowBounds()`: preferred 1440×900, margins
32 px horizontal / 72 px vertical for borders/title bar/taskbar, centred, with minimum size limits
capped to the computed size. On a 1600×900 desktop this yields a 1440×801 client area; on 1366×768
and 1280×720 laptops it shrinks further. `StudioApplication` sizes the console proportionally
(19% of window height, 136–168 px) so the rest of the layout scales cleanly. Override the preferred
size with `-Djavablocks.studio.windowWidth=...` / `-Djavablocks.studio.windowHeight=...` (still
clamped to the screen).

### Smoke and verification hooks

| Property | Purpose |
|---|---|
| `javablocks.studio.maxFrames=N` | Exit after N frames (smoke runs) |
| `javablocks.studio.screenshot=path.png` | Save an upright PNG of the frame buffer |
| `javablocks.studio.screenshotFrame=N` | Capture frame (default `min(18, maxFrames)`) |
| `javablocks.studio.theme=dark\|light\|contrast` | Initial theme |
| `javablocks.studio.select=<node>` | Select a node after startup |
| `javablocks.studio.open=palette\|ai\|help\|model` | Open an overlay/dialog/Model AI window on frame 3 (`model`, `model-ai`, `modelcreator` accepted) |
| `javablocks.modelWorkspace=<dir>` | Model workspace root for AI Model Creator (`models/`, `exports/`); default process cwd |
| `javablocks.opencode.bin=<path>` | OpenCode executable for Studio Model AI (also `JAVABLOCKS_OPENCODE_BIN` / `MODELCREATOR_OPENCODE_BIN`) |
| `javablocks.model.timeoutSeconds=<n>` | Model AI generation timeout per OpenCode call (default 1800 = 30 min) |

Scripted end-to-end verification:

```bash
# Headless-ready UI journey (real Scene2D events + screenshots + assertions)
xvfb-run -a -s "-screen 0 1440x900x24" env LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :client-desktop:uiJourney

# Unit tests for tokens, icons, masks, tree, toasts and command palette
./gradlew :ui:test :editor:test
```

`StudioUiJourney` (client-desktop test source) drives the real app through: initial state,
viewport mouse-wheel zoom in/out (plus a check that wheel scrolling over the inspector does not
move the camera),
tree row click, keyboard navigation, chevron collapse/expand, command palette typing + Enter,
toolbar undo, material chip + Apply, inspector section collapse/expand, runtime light/dark switch,
console input, Play/Pause/Stop, AI window open/type/Escape, F1 help dialog + Escape,
`Ctrl+Z/Y/K/S/N` shortcuts, and the AI Model Creator flow (startup registration of a pre-exported
bundle, toolbar Model AI button, library listing, prompt typing, a fake streaming OpenCode client
with incremental text deltas/tool/step events, RUNNING pill/spinner/progress/status-bar/viewport
chip assertions mid-run, completion with quality report, auto-exported files, inserted + selected
node tree and registered meshes, and the rendered model after closing the panel); it writes
`journey-report.txt` and 16 screenshots to `client-desktop/build/ui-journey/`. Latest recorded run:
**135/135 assertions passed**. See [MODEL_CREATOR.md](MODEL_CREATOR.md) for the ModelCreator
architecture, streaming events and CLI/MCP.

---

## 7. Theming and extension guide

### 7.1 Add a custom theme

1. Add a palette factory in `UiPalette` (copy `studioDark()` and adjust roles; `Builder` is private
   to that class). Keep AA contrast in mind — run the check below.
2. Add a `UiTheme` factory that wraps it, e.g. `UiTheme.ocean()`.
3. Verify:

```java
UiTheme ocean = UiTheme.ocean();
for (String problem : ocean.contrastFailures()) System.err.println(problem);
Skin skin = UiSkinBuilder.build(ocean);
```

4. Register it in your app's theme selector (Studio's is `StudioApplication.themeFor(String)` plus
   `normalizeThemeKey`). All widgets pick up the new colours with no changes because styles are
   generated from the palette.

### 7.2 Add an icon

Add the name to `UiIconMasks.names()` and a `case` in `UiIconMasks.shape(String)` returning a
`Shape` built from `union`, `cut`, `overlay`, `line`, `rect`, `roundRect`, `circle`, `ring`, `arc`,
`ellipseRing`, `triangle`, `diamond` and `star4`. Keep ink coverage between ~4% and ~80% (the unit
test checks every icon). `UiSkinBuilder` automatically registers `icon-<name>`; use it from
`UiComponents.icon(skin, "<name>", color, size)`, `UiTreeModel` entries, toasts (`Level.icon()`), or
`UiCommandPalette.Command.icon`.

### 7.3 Add a styled container or state

Call `UiDrawables.rounded(skin, uniqueName, fill, border, radius, borderWidth, padX, padY)` and
register it in `UiSkinBuilder.buildPanels()` (and `DRAWABLE_NAMES` for documentation tests). Use
`UiTheme.mix`/`withAlpha` to derive tints from palette roles. For new button looks, add a
`registerButton(...)` call in `UiSkinBuilder.buildButtons()`; set the final `toggle` flag only when
the style is checkable. For labels, `label(name, font, color, background)` adds a new
`LabelStyle`.

### 7.4 Compose new views

- Put scrollable panels in a `ScrollPane` with `setFadingScrollBars(false)`, horizontal scrolling
  disabled for vertical lists (`setScrollingDisabled(true, false)`), and `.grow()` in a fixed-height
  cell. Table backgrounds apply drawable padding automatically; if you call `.pad(...)` explicitly,
  remember panel backgrounds have zero padding by design.
- Use `UiComponents.wrappedMuted(skin, text)` for paragraphs; give it a cell width so wrapping is
  deterministic.
- For inputs that keep focus, overlay a placeholder with `Stack` (see section 5.2).
- Provide hover/selected backgrounds from the `row-hover`/`row-selected`/`palette-item` drawables
  and keep rows `Touchable.enabled`.
- Extend Studio by adding commands in `StudioApplication.buildCommandPalette()`, material presets in
  `StudioApplication.MATERIAL_PRESETS`, or inspector cards using `UiCollapsibleSection`.

### 7.5 Limitations and future work

- No docking framework, draggable tabs, multi-viewport split or keyboard focus ring traversal yet.
- The bitmap font is fixed (no TrueType/FreeType loading); typography is a scale of LibGDX's built-in
  font. A `UiFontProvider` using FreeType would be the extension point for custom fonts.
- Widgets not yet wrapped: slider/select boxes are skinned for completeness but not used in Studio;
  no colour picker, table/grid virtualization, tooltip pinning or animations beyond chevron rotation
  and toast fade-in.
- Light mode uses the same structure with lighter tokens; code editors/console remain light surfaces
  rather than switching to a dark terminal.
- See [VERIFICATION.md](VERIFICATION.md) for the latest test/journey evidence and
  [LIMITATIONS.md](LIMITATIONS.md) for broader platform limits.
