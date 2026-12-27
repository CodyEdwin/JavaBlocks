package com.javablocks.core.input;

import com.badlogic.gdx.utils.Array;

/** Named logical action with one or more physical bindings and an analog deadzone. */
public final class InputAction {
    private final String name;
    private final Array<InputBinding> bindings = new Array<>(true, 4);
    private float deadzone = 0.2f;
    private boolean toggle;

    InputAction(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("action name required");
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public Array<InputBinding> getBindings() {
        return bindings;
    }

    public InputAction addBinding(InputBinding binding) {
        if (binding == null) throw new IllegalArgumentException("binding required");
        if (!bindings.contains(binding, false)) bindings.add(binding);
        return this;
    }

    public boolean removeBinding(InputBinding binding) {
        return bindings.removeValue(binding, false);
    }

    public void clearBindings() {
        bindings.clear();
    }

    public InputAction bind(InputBinding binding) {
        clearBindings();
        addBinding(binding);
        return this;
    }

    public float getDeadzone() {
        return deadzone;
    }

    public InputAction setDeadzone(float deadzone) {
        if (!Float.isFinite(deadzone) || deadzone < 0f || deadzone >= 1f) {
            throw new IllegalArgumentException("deadzone must be in [0,1)");
        }
        this.deadzone = deadzone;
        return this;
    }

    public boolean isToggle() {
        return toggle;
    }

    public InputAction setToggle(boolean toggle) {
        this.toggle = toggle;
        return this;
    }
}
