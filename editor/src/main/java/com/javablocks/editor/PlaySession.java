package com.javablocks.editor;

import com.badlogic.gdx.graphics.Color;
import com.javablocks.core.debug.Profiler;
import com.javablocks.core.node.Node;
import com.javablocks.core.node.SceneTree;
import com.javablocks.core.script.JbScript;
import com.javablocks.core.script.SceneScriptHost;

/**
 * Isolated play-test runtime: runs a cloned scene in its own SceneTree and executes top-level JB
 * Script attached via the {@code script} node property without mutating the edited scene.
 */
public final class PlaySession {
    private final SceneTree tree;
    private final Node sceneRoot;
    private final EditorConsole console;
    private final Profiler profiler;
    private int frames;
    private double playTime;
    private boolean started;
    private boolean stopped;

    public PlaySession(SceneTree tree, EditorConsole console, Profiler profiler) {
        if (tree == null || console == null || profiler == null) throw new IllegalArgumentException("tree, console and profiler required");
        this.tree = tree;
        this.console = console;
        this.profiler = profiler;
        this.sceneRoot = tree.getRoot().getChildCount() > 0 ? tree.getRoot().getChild(0) : tree.getRoot();
    }

    public void start() {
        if (started) return;
        started = true;
        executeScripts(sceneRoot);
    }

    private void executeScripts(Node node) {
        Object scriptValue = node.getProperty("script", null);
        if (scriptValue instanceof String source && !source.isBlank()) {
            try {
                JbScript script = new JbScript(new SceneScriptHost(tree));
                script.execute(source);
                for (Object line : script.output()) console.info("[script:" + node.getName() + "] " + line);
                console.info("Started script on " + node.getName());
            } catch (RuntimeException e) {
                console.error("Script error on " + node.getName() + ": " + e.getMessage());
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) executeScripts(node.getChild(i));
    }

    /** Advances one play frame and records it in the editor profiler. */
    public void step(float delta) {
        if (!started || stopped) return;
        long begin = System.nanoTime();
        tree.process(delta);
        profiler.record("Play", System.nanoTime() - begin);
        profiler.endFrame(Math.max(1L, Math.round(delta * 1_000_000_000.0)));
        frames++;
        playTime += delta;
    }

    public void stop() {
        if (stopped) return;
        stopped = true;
        tree.clear();
    }

    public SceneTree tree() {
        return tree;
    }

    public Node sceneRoot() {
        return sceneRoot;
    }

    public int frames() {
        return frames;
    }

    public double playTime() {
        return playTime;
    }

    public boolean isStopped() {
        return stopped;
    }
}
