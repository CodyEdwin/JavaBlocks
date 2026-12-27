package com.javablocks.editor;

/** Command backed by two runnables; used for property/transform edits where an inverse closure is trivial. */
public final class LambdaCommand implements Command {
    private final String description;
    private final Runnable apply;
    private final Runnable revert;

    public LambdaCommand(String description, Runnable apply, Runnable revert) {
        if (apply == null || revert == null) throw new IllegalArgumentException("apply and revert runnables required");
        this.description = description == null ? "Edit" : description;
        this.apply = apply;
        this.revert = revert;
    }

    @Override
    public void execute() {
        apply.run();
    }

    @Override
    public void undo() {
        revert.run();
    }

    @Override
    public String description() {
        return description;
    }
}
