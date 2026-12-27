package com.javablocks.core.render;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.utils.Disposable;
import com.javablocks.core.node.Node;

/** Renderer abstraction implemented by the LibGDX GL pipeline and usable by tests/tools. */
public interface SceneRenderer extends Disposable {
    void render(Node sceneRoot, Camera camera, int viewportWidth, int viewportHeight, SpriteRenderQueue overlay);

    void resize(int width, int height);

    void applyQuality(QualitySettings settings);

    RenderStats stats();
}
