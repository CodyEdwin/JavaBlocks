package com.javablocks.modelcreator.mesh;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.RecipeValidator;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.Vec3;

/** Compiles a validated {@link ModelRecipe} into a material-grouped {@link ModelMesh}. */
public final class MeshBuilder {
    private static final int FLOATS_PER_VERTEX = FloatBuf.FLOATS_PER_VERTEX;
    private static final int FLOATS_PER_TRIANGLE = FLOATS_PER_VERTEX * 3;

    public ModelMesh build(ModelRecipe recipe) {
        RecipeValidator.requireValid(recipe);
        Map<String, FloatBuf> groups = new LinkedHashMap<>();
        for (Part part : recipe.parts()) {
            Shape shape = part.shape();
            FloatBuf rawBuf = ShapeGenerators.generate(shape, part.smooth());
            float[] local = rawBuf.toArray();
            float[] transformed = transform(local, part);
            FloatBuf target = groups.computeIfAbsent(part.material(), key -> new FloatBuf());
            target.append(transformed);
        }
        List<MeshGroup> meshGroups = new ArrayList<>(groups.size());
        for (Map.Entry<String, FloatBuf> entry : groups.entrySet()) {
            meshGroups.add(new MeshGroup(entry.getKey(), entry.getValue().toArray()));
        }
        return new ModelMesh(meshGroups, recipe.parts().size());
    }

    /** Concatenates all groups' vertices in group order (useful for validation/export tests). */
    public static float[] allVertices(ModelMesh mesh) {
        int total = 0;
        for (MeshGroup group : mesh.groups()) total += group.verticesUnsafe().length;
        float[] all = new float[total];
        int offset = 0;
        for (MeshGroup group : mesh.groups()) {
            float[] v = group.verticesUnsafe();
            System.arraycopy(v, 0, all, offset, v.length);
            offset += v.length;
        }
        return all;
    }

    private static float[] transform(float[] local, Part part) {
        Vec3 pos = part.position();
        Vec3 rot = part.rotation();
        Vec3 scale = part.scale();
        double rx = Math.toRadians(rot.x());
        double ry = Math.toRadians(rot.y());
        double rz = Math.toRadians(rot.z());
        double cx = Math.cos(rx), sx = Math.sin(rx);
        double cy = Math.cos(ry), sy = Math.sin(ry);
        double cz = Math.cos(rz), sz = Math.sin(rz);
        // R = Rz * Ry * Rx (Euler XYZ: X first, then Y, then Z).
        float r00 = (float) (cz * cy);
        float r01 = (float) (cz * sy * sx - sz * cx);
        float r02 = (float) (cz * sy * cx + sz * sx);
        float r10 = (float) (sz * cy);
        float r11 = (float) (sz * sy * sx + cz * cx);
        float r12 = (float) (sz * sy * cx - cz * sx);
        float r20 = (float) (-sy);
        float r21 = (float) (cy * sx);
        float r22 = (float) (cy * cx);
        float isx = 1f / scale.x(), isy = 1f / scale.y(), isz = 1f / scale.z();
        float[] out = new float[local.length];
        for (int i = 0; i < local.length; i += FLOATS_PER_VERTEX) {
            float x = local[i] * scale.x();
            float y = local[i + 1] * scale.y();
            float z = local[i + 2] * scale.z();
            out[i] = r00 * x + r01 * y + r02 * z + pos.x();
            out[i + 1] = r10 * x + r11 * y + r12 * z + pos.y();
            out[i + 2] = r20 * x + r21 * y + r22 * z + pos.z();
            float nx = local[i + 3] * isx;
            float ny = local[i + 4] * isy;
            float nz = local[i + 5] * isz;
            float tnx = r00 * nx + r01 * ny + r02 * nz;
            float tny = r10 * nx + r11 * ny + r12 * nz;
            float tnz = r20 * nx + r21 * ny + r22 * nz;
            float len = (float) Math.sqrt(tnx * tnx + tny * tny + tnz * tnz);
            if (len > 1.0e-9f && Float.isFinite(len)) {
                tnx /= len;
                tny /= len;
                tnz /= len;
            } else {
                tnx = 0f;
                tny = 1f;
                tnz = 0f;
            }
            out[i + 3] = tnx;
            out[i + 4] = tny;
            out[i + 5] = tnz;
            out[i + 6] = local[i + 6];
            out[i + 7] = local[i + 7];
        }
        if (scale.x() * scale.y() * scale.z() < 0f) {
            // Reflection flips triangle orientation; swap vertices 1 and 2 of every triangle.
            float[] flip = new float[out.length];
            for (int i = 0; i < out.length; i += FLOATS_PER_TRIANGLE) {
                System.arraycopy(out, i, flip, i, FLOATS_PER_VERTEX);
                System.arraycopy(out, i + 2 * FLOATS_PER_VERTEX, flip, i + FLOATS_PER_VERTEX, FLOATS_PER_VERTEX);
                System.arraycopy(out, i + FLOATS_PER_VERTEX, flip, i + 2 * FLOATS_PER_VERTEX, FLOATS_PER_VERTEX);
            }
            return flip;
        }
        return out;
    }
}
