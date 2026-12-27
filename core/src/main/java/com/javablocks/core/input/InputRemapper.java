package com.javablocks.core.input;

/**
 * Editor remapping helper. Capturing a control rebinds an action; conflicts are either overwritten
 * (removed from the other action) or swapped with the target's previous primary binding.
 */
public final class InputRemapper {
    public enum ConflictPolicy { OVERWRITE, SWAP }

    private final InputMap map;
    private final ConflictPolicy policy;

    public InputRemapper(InputMap map, ConflictPolicy policy) {
        if (map == null || policy == null) throw new IllegalArgumentException("map and policy required");
        this.map = map;
        this.policy = policy;
    }

    public RemapResult capture(String actionName, InputBinding binding) {
        InputAction target = map.requireAction(actionName);
        InputBinding displaced = target.getBindings().size > 0 ? target.getBindings().get(0) : null;
        InputAction conflict = map.findConflict(binding, actionName);
        if (conflict != null) {
            conflict.removeBinding(binding);
            if (policy == ConflictPolicy.SWAP && displaced != null) {
                conflict.addBinding(displaced);
            }
        }
        target.bind(binding);
        return new RemapResult(actionName, binding, conflict == null ? null : conflict.getName(),
                policy == ConflictPolicy.SWAP ? displaced : null);
    }
}
