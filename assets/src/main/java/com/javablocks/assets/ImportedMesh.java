package com.javablocks.assets;

/** Parsed triangle mesh data produced by importers and consumable by the rendering subsystem. */
public record ImportedMesh(float[] vertices, int vertexCount, int triangleCount, String[] materialNames,
                           float[] boundsMin, float[] boundsMax) {
    public ImportedMesh {
        vertices = vertices.clone();
        materialNames = materialNames.clone();
        boundsMin = boundsMin.clone();
        boundsMax = boundsMax.clone();
    }

    @Override
    public float[] vertices() {
        return vertices.clone();
    }

    @Override
    public String[] materialNames() {
        return materialNames.clone();
    }

    @Override
    public float[] boundsMin() {
        return boundsMin.clone();
    }

    @Override
    public float[] boundsMax() {
        return boundsMax.clone();
    }
}
