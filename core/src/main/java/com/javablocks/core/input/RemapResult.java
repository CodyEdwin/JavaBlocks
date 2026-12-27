package com.javablocks.core.input;

/** Result of capturing a new binding in {@link InputRemapper}. */
public record RemapResult(String action, InputBinding binding, String conflictingAction, InputBinding displacedBinding) {
    public boolean hadConflict() {
        return conflictingAction != null;
    }
}
