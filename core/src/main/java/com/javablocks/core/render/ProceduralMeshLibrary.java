package com.javablocks.core.render;

import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * GPU upload and registry for procedural primitive meshes. Custom meshes (importer output, terrain)
 * can be registered under any string id and referenced from scene Node properties.
 */
public final class ProceduralMeshLibrary implements Disposable {
    private final ObjectMap<String, Mesh> meshes = new ObjectMap<>();
    private final ObjectMap<String, Integer> triangleCounts = new ObjectMap<>();

    public ProceduralMeshLibrary() {
        register("cube", MeshData.cube());
        register("plane", MeshData.plane());
        register("sphere", MeshData.sphere(20, 32, 0.5f));
        register("cylinder", MeshData.cylinder(28, 0.5f, 1f));
        register("cone", MeshData.cone(28, 0.5f, 1f));
    }

    public Mesh register(String id, MeshData data) {
        Mesh mesh = new Mesh(false, data.vertexCount, 0, VertexAttribute.Position(), VertexAttribute.Normal(),
                VertexAttribute.TexCoords(0));
        mesh.setVertices(data.vertices);
        return register(id, mesh, data.vertexCount / 3);
    }

    public Mesh register(String id, Mesh mesh, int triangleCount) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("mesh id required");
        Mesh old = meshes.get(id);
        if (old != null && old != mesh) old.dispose();
        meshes.put(id, mesh);
        triangleCounts.put(id, triangleCount);
        return mesh;
    }

    public Mesh get(String id) {
        Mesh mesh = meshes.get(id);
        if (mesh == null) throw new IllegalArgumentException("Unknown procedural mesh: " + id);
        return mesh;
    }

    public boolean has(String id) {
        return meshes.containsKey(id);
    }

    public int triangleCount(String id) {
        Integer count = triangleCounts.get(id);
        return count == null ? 0 : count;
    }

    public Array<String> names() {
        Array<String> result = new Array<>();
        for (String key : meshes.keys()) result.add(key);
        return result;
    }

    public static void render(Mesh mesh, ShaderProgram shader) {
        mesh.render(shader, com.badlogic.gdx.Gdx.gl.GL_TRIANGLES);
    }

    public static VertexAttributes vertexAttributes() {
        return new VertexAttributes(VertexAttribute.Position(), VertexAttribute.Normal(), VertexAttribute.TexCoords(0));
    }

    @Override
    public void dispose() {
        for (Mesh mesh : meshes.values()) mesh.dispose();
        meshes.clear();
        triangleCounts.clear();
    }
}
