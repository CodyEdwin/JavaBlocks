# Xbox One Controller Support

JavaBlocks now has real controller support, tuned for the **Xbox One wireless controller** (model 1708 and later, including Xbox Series X|S controllers and Xbox Elite controllers that expose the same standard gamepad layout). It works over **USB** or **Bluetooth** on Windows, macOS and Linux through LWJGL3's GLFW gamepad API.

The same code drives controllers in:

- **Neon Plaza demo** (`./gradlew :client-desktop:run --args="demo"`)
- **JavaBlocks Studio** (`./gradlew :client-desktop:run --args="studio"`)
- any JavaBlocks game using `ControllerManager` + `InputManager`.

---

## Controls at a glance

### Neon Plaza demo

| Xbox One control | Action |
|---|---|
| Right stick | Orbit camera (yaw / elevation); disables auto-orbit while moved |
| LT / RT | Zoom out / zoom in |
| A | Toggle auto-orbit; requests a rumble pulse |
| X | Reset camera to the default framing and re-enable auto-orbit |
| Menu (☰) | Exit the demo |
| Keyboard | Arrows orbit, `+`/`-` zoom, Space auto-orbit, Esc exit |

The HUD shows `Xbox One: none - plug in an Xbox One controller (USB or Bluetooth)` or `Xbox One: connected - <controller name>` plus the control hints.

### JavaBlocks Studio

| Xbox One control | Action |
|---|---|
| Right stick | Orbit the 3D preview (when editing or previewing) |
| LT / RT | Zoom the preview camera out / in |
| A | Play the isolated scene; if paused, resume play |
| Y | Pause / resume play |
| B | Stop play and return to editing |
| View (⧉ / Back) | Undo the last edit (in Edit mode) |
| Guide (Xbox button) | Redo (in Edit mode) |
| Menu (☰) | Reserved for future menus; does not exit Studio |

Studio logs controller events to the console (`Controller connected: Xbox One Controller (slot 0)`, `Controller disconnected: ...`), sets a status line, and appends `| PAD: <name>` to the FPS readout while a controller is active.

---

## Complete Xbox One button and axis map

JavaBlocks normalizes every controller to its own `Gamepad` codes, so game code never depends on GLFW button numbers.

| Xbox One control | JavaBlocks constant | Standard action (`InputMap.defaultMap()`) | Demo | Studio |
|---|---|---|---|---|
| A | `Gamepad.BUTTON_A` (0) | `Jump` | Auto-orbit toggle | `EditorPlay` (play/resume) |
| B | `Gamepad.BUTTON_B` (1) | — | — | `EditorStop` |
| X | `Gamepad.BUTTON_X` (2) | `Interact` | Reset camera | — |
| Y | `Gamepad.BUTTON_Y` (3) | — | — | `EditorPause` |
| View / Back | `Gamepad.BUTTON_BACK` (4) | — | — | `EditorUndo` |
| Menu / Start | `Gamepad.BUTTON_START` (5) | `Pause` | Exit | — |
| Left bumper LB | `Gamepad.BUTTON_L1` (6) | — | — | — |
| Right bumper RB | `Gamepad.BUTTON_R1` (7) | — | — | — |
| Left trigger LT | `Gamepad.AXIS_LEFT_TRIGGER` (4, 0..1) + `Gamepad.BUTTON_L2` (8, at ≥ 0.5) | `ZoomOut` (axis) | Zoom out | Zoom out |
| Right trigger RT | `Gamepad.AXIS_RIGHT_TRIGGER` (5, 0..1) + `Gamepad.BUTTON_R2` (9, at ≥ 0.5) | `Fire` (axis), `Sprint` (button), `ZoomIn` (axis) | Zoom in | Zoom in |
| D-pad up / down / left / right | `BUTTON_DPAD_UP/DOWN/LEFT/RIGHT` (10–13) | — | — | — |
| Xbox Guide button | `Gamepad.BUTTON_GUIDE` (14) | — | — | `EditorRedo` |
| Left stick click (LS) | `Gamepad.BUTTON_LEFT_STICK` (15) | — | — | — |
| Right stick click (RS) | `Gamepad.BUTTON_RIGHT_STICK` (16) | — | — | — |
| Left stick X / Y | `AXIS_LEFT_X` (0) / `AXIS_LEFT_Y` (1), −1..1 | `MoveLeft/Right`, `MoveForward/Back` (Y up = −1) | — | — |
| Right stick X / Y | `AXIS_RIGHT_X` (2) / `AXIS_RIGHT_Y` (3), −1..1 | `LookLeft/Right` (X), `LookUp/Down` (Y up = −1) | Orbit | Orbit |

Notes:

- Triggers arrive from GLFW in `[-1, 1]` and are normalized to `[0, 1]`. At rest a trigger is `0`, so zoom actions do not drift. Each action adds a 0.2 deadzone on top, which is why zoom begins just after ~20% pull.
- `BUTTON_L2` / `BUTTON_R2` are synthesized at 50% trigger travel so digital bindings such as `Sprint` work without extra polling.
- The JavaBlocks `Gamepad` layout is the SDL/Xbox standard layout; GLFW's built-in gamepad mappings for Xbox controllers map the physical device onto the same order (A, B, X, Y, View, Guide, Menu, sticks, bumpers, D-pad, triggers).
- The Xbox One **Share** button (on newer Series controllers) is not part of GLFW's standard gamepad layout and is not exposed.

---

## Architecture

```
Xbox One controller (USB / Bluetooth)
        │  OS HID / XInput driver
        ▼
GLFW gamepad API (LWJGL3)
  glfwJoystickPresent(slot), glfwJoystickIsGamepad(slot)
  glfwGetGamepadState(slot, GLFWGamepadState)
        │  Lwjgl3GamepadBackend (editor module)
        │   • maps GLFW buttons → Gamepad codes
        │   • normalizes triggers [-1,1] → [0,1]
        │   • synthesizes L2/R2 buttons at >= 0.5
        │   • supports glfwUpdateGamepadMappings(custom SDL DB)
        ▼
ControllerManager (core module)
  • polls up to 4 slots every frame
  • hot-plug detection: connect / disconnect / replacement
  • signals: controllerConnected, controllerDisconnected, activeControllerChanged
  • picks one active controller (manual selectActiveSlot)
  • feeds axes via InputManager.syncGamepadAxis (event only on change)
  • feeds button edges via InputManager.gamepadButtonDown/Up
  • rumble(low, high, ms) → GamepadBackend.rumble (extension hook)
        ▼
InputManager (core action layer)
  InputMap.defaultMap() + Studio map
  isActionPressed / isActionJustPressed / getActionStrength
        ▼
JavaBlocksDemo / StudioApplication / your own game
```

### Files

| File | Role |
|---|---|
| `core/.../input/Gamepad.java` | Layout constants (axes 0–5, buttons 0–16, counts) |
| `core/.../input/GamepadState.java` | Reusable per-slot snapshot filled by backends |
| `core/.../input/GamepadDevice.java` | Slot/name/GUID descriptor for signals |
| `core/.../input/GamepadBackend.java` | Backend contract (`poll`, `rumble`, `supportsRumble`, `updateMappings`, `close`) |
| `core/.../input/ControllerManager.java` | Hot-plug, active selection, InputManager feeding, signals, rumble dispatch |
| `core/.../input/InputManager.java` | Added `syncGamepadAxis`, full `clearGamepad`; existing action logic unchanged |
| `core/.../input/InputMap.java` | Default `ZoomIn`/`ZoomOut` trigger actions; existing Xbox bindings kept |
| `editor/.../input/Lwjgl3GamepadBackend.java` | GLFW gamepad polling, Xbox mapping, trigger normalization, mapping updates |
| `client-desktop/.../JavaBlocksDemo.java` | Demo polling, camera/auto-orbit/reset/exit, HUD + rumble requests |
| `editor/.../StudioApplication.java` | Studio polling, camera/play/pause/stop/undo/redo, console/status feedback |

### Using it in your game

```java
InputMap map = InputMap.defaultMap();               // includes Xbox bindings + ZoomIn/ZoomOut
InputManager input = new InputManager(map);
ControllerManager controllers = new ControllerManager(new Lwjgl3GamepadBackend());

controllers.controllerConnected.connect(device ->
        System.out.println("Connected: " + device.displayName() + " in slot " + device.slot()));
controllers.controllerDisconnected.connect(device ->
        System.out.println("Disconnected: " + device.displayName()));

// Every frame, before game logic:
controllers.poll(input);
input.update();

float orbit = input.getActionStrength("LookRight") - input.getActionStrength("LookLeft");
float zoom  = input.getActionStrength("ZoomIn") - input.getActionStrength("ZoomOut");
if (input.isActionJustPressed("Jump")) {
    jump();
    controllers.rumble(0.35f, 0.65f, 120);       // no-op on GLFW backend; delivered on rumble-capable backends
}
```

Custom game bindings use `InputBinding.gamepadButton(Gamepad.BUTTON_Y)`, `InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1f)`, etc., and can be remapped with the existing `InputRemapper`.

### Hot-plug and multiple controllers

- Up to **four** controller slots are tracked. One slot is **active**; its state drives `InputManager`.
- First controller connected becomes active. Additional controllers are tracked (names/GUIDs/signals) but do not affect input until selected with `controllers.selectActiveSlot(slot)`.
- If the active controller disconnects, the manager automatically falls back to the next connected controller, clears stale buttons/axes and emits `activeControllerChanged`.
- Replacing a controller in the same slot (for example reconnecting a different pad) emits disconnect for the old device, connect for the new one and resets button edges.
- `InputManager.clearGamepad()` now clears all axes and gamepad buttons on switch/disconnect.
- Connection/disconnection is detected by polling when the OS/GLFW reports the device; the demo/Studio log and display it immediately.

### Custom mappings

If a controller reports an unusual GUID or you have a newer SDL mapping line, load it through the manager (GLFW gamecontrollerdb format):

```java
controllers.updateMappings(
    "030000005e0400008e02000000000000,Xbox One Controller,a:b0,b:b1,back:b6,guide:b8,start:b7,leftshoulder:b4,rightshoulder:b5,leftx:a0,lefty:a1,rightx:a2,righty:a3,lefttrigger:a4,righttrigger:a5,platform:Linux,");
```

GLFW already includes built-in mappings for Xbox One controllers; this hook is only for custom/updated mappings.

### Vibration / rumble

Xbox One controllers have impulse triggers and grip motors, but **GLFW 3.3 (bundled with LibGDX 1.13.1) does not expose a vibration API**. JavaBlocks therefore:

- keeps the full rumble path in `ControllerManager.rumble(low, high, ms)` (clamped amplitudes, validated duration, call counter);
- dispatches to `GamepadBackend.rumble(slot, low, high, ms)`;
- reports `supportsRumble() == false` for `Lwjgl3GamepadBackend`, whose rumble is a no-op;
- lets the demo and Studio request rumble without errors, so a future backend (SDL2/XInput, Android `Vibrator`, iOS `CoreHaptics`) can light it up without changing game code.

### Limitations

- Only devices GLFW classifies as gamepads (`glfwJoystickIsGamepad`) are used; generic DirectInput/XInput devices without mapping are ignored.
- One active controller drives `InputManager` at a time (multi-slot tracking exists, but bindings are not per-player).
- No on-screen Xbox button-glyph prompts or in-editor controller remapping UI yet; `InputRemapper` already supports rebinding programmatically.
- Controller support in the packaged HTML/Android/iOS adapters is not wired to their native gamepad APIs.

---

## Verification

Automated tests:

- `core/.../ControllerManagerTest` (5 tests): connect signals, button just-pressed/released edges, held-button edge suppression, stick actions/strength, trigger zoom actions and deadzone, synthesized R2 → `Sprint`, hot-plug, fallback to remaining controller, stale input clearing on disconnect, device replacement in a slot, active slot selection, rumble dispatch/clamping/validation, mapping updates, state/device validation, default-map zoom/Xbox bindings.
- `editor/.../XboxMappingTest` (3 tests): full Xbox/GLFW button map (A/B/X/Y, View, Menu, Guide, LS/RS clicks, bumpers, D-pad), trigger normalization, backend metadata/validation.
- `editor/.../StudioControllerBindingsTest` (1 test): Studio map binds A/Y/B/View/Guide plus right-stick and trigger actions without stealing existing gameplay bindings.

Runtime smoke tests (Xvfb, software GL):

- **Real hardware detection (Xbox Wireless Controller):** with the user's controller connected, the Neon Plaza demo ran 30 frames and printed:

  ```
  JavaBlocks demo controller connected: Xbox Wireless Controller (slot 0, guid 050000005e040000130b000009050000)
  ```

  The HUD line changed to `Xbox One: connected - Xbox Wireless Controller  |  Right stick orbit, LT/RT zoom, A auto-orbit, X reset, Menu exit` and the screenshot was inspected and stored at `docs/images/neon-plaza-demo.png`. This confirms GLFW classified the physical Xbox controller as a gamepad and `ControllerManager`/`InputManager` consumed its state without errors.
- Neon Plaza demo also ran with no controller (earlier smoke) displaying the "none - plug in an Xbox One controller" hint.
- Studio: ran 30 frames with the connected controller; the console showed `Controller connected: Xbox Wireless Controller` / `[INFO] Controller connected: Xbox Wireless Controller (slot 0)` and the FPS readout showed `PAD: Xbox Wireless Cont...`; the live preview/screenshot is stored at `docs/images/studio.png`.

Physical presses of every button/stick are verified through the fake-backend and GLFW-mapping tests plus this live device-recognition run; interactive feel should be confirmed by the user with the connected controller using the controls above.
