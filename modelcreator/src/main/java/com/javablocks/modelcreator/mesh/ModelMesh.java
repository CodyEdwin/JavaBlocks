package com.javablocks.modelcreator.mesh;

import java.util.ArrayList;
import java.util.List;

/** Compiled model geometry: material-grouped triangle meshes plus bounds and statistics. */
public final class ModelMesh {
    private final List<MeshGroup> groups;
    private final float[] boundsMin;
    private final float[] boundsMax;
    private final int vertexCount;
    private final int triangleCount;
    private final int partCount;

    ModelMesh(List<MeshGroup> groups, int partCount) {
        this.groups = List.copyOf(groups);
        this.partCount = partCount;
        float[] min = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] max = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        int vertices = 0;
        for (MeshGroup group : this.groups) {
            float[] v = group.verticesUnsafe();
            vertices += group.vertexCount();
            for (int i = 0; i < v.length; i += FloatBuf.FLOATS_PER_VERTEX) {
                for (int axis = 0; axis < 3; axis++) {
                    float value = v[i + axis];
                    if (value < min[axis]) min[axis] = value;
                    if (value > max[axis]) max[axis] = value;
                }
            }
        }
        if (vertices == 0) {
            min = new float[]{0f, 0f, 0f};
            max = new float[]{0f, 0f, 0f};
        }
        this.boundsMin = min;
        this.boundsMax = max;
        this.vertexCount = vertices;
        this.triangleCount = vertices / 3;
    }

    public List<MeshGroup> groups() {
        return groups;
    }

    public MeshGroup group(String material) {
        for (MeshGroup group : groups) if (group.material().equals(material)) return group;
        return null;
    }

    public List<String> materialNames() {
        List<String> names = new ArrayList<>(groups.size());
        for (MeshGroup group : groups) names.add(group.material());
        return names;
    }

    public float[] boundsMin() {
        return boundsMin.clone();
    }

    public float[] boundsMax() {
        return boundsMax.clone();
    }

    public float[] boundsSize() {
        return new float[]{boundsMax[0] - boundsMin[0], boundsMax[1] - boundsMin[1], boundsMax[2] - boundsMin[2]};
    }

    public float[] boundsCenter() {
        return new float[]{(boundsMin[0] + boundsMax[0]) * 0.5f, (boundsMin[1] + boundsMax[1]) * 0.5f,
                (boundsMin[2] + boundsMax[2]) * 0.5f};
    }

    /** Radius of the bounding sphere around {@link #boundsCenter()}. */
    public float boundingRadius() {
        float[] center = boundsCenter();
        float maxSq = 0f;
        for (MeshGroup group : groups) {
            float[] v = group.verticesUnsafe();
            for (int i = 0; i < v.length; i += FloatBuf.FLOATS_PER_VERTEX) {
                float dx = v[i] - center[0];
                float dy = v[i + 1] - center[1];
                float dz = v[i + 2] - center[2];
                float d = dx * dx + dy * dy + dz * dz;
                if (d > maxSq) maxSq = d;
            }
        }
        return (float) Math.sqrt(maxSq);
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int triangleCount() {
        return triangleCount;
    }

    public int partCount() {
        return partCount;
    }

    public int materialCount() {
        return groups.size();
    }
}
