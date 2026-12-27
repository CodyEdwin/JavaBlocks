package com.javablocks.modelcreator.javablocks;

import java.util.Locale;

import com.javablocks.modelcreator.format.MaterialPresets;
import com.javablocks.modelcreator.format.MaterialSpec;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Rgb;
import com.javablocks.modelcreator.mesh.MeshGroup;
import com.javablocks.modelcreator.mesh.ModelMesh;

/**
 * Wavefront OBJ + MTL output. Geometry is emitted with v/vt/vn and triangle faces in the exact
 * subset supported by JavaBlocks {@code ObjImporter} (positions, normals, UVs, usemtl).
 */
public final class ObjExporter {
    private ObjExporter() {
    }

    public static String obj(ModelRecipe recipe, ModelMesh mesh, String baseName) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ModelCreator OBJ export for JavaBlocks\n");
        sb.append("# model: ").append(recipe.name().replace('\n', ' ')).append('\n');
        sb.append("mtllib ").append(baseName).append(".mtl\n");
        sb.append("o ").append(baseName).append('\n');
        int vertexOffset = 0;
        for (MeshGroup group : mesh.groups()) {
            float[] v = group.verticesUnsafe();
            int count = group.vertexCount();
            sb.append("g ").append(baseName).append('_').append(group.material()).append('\n');
            sb.append("usemtl ").append(group.material()).append('\n');
            for (int i = 0; i < v.length; i += 8) {
                sb.append("v ").append(fmt(v[i])).append(' ').append(fmt(v[i + 1])).append(' ').append(fmt(v[i + 2])).append('\n');
            }
            for (int i = 0; i < v.length; i += 8) {
                sb.append("vt ").append(fmt(v[i + 6])).append(' ').append(fmt(v[i + 7])).append('\n');
            }
            for (int i = 0; i < v.length; i += 8) {
                sb.append("vn ").append(fmt(v[i + 3])).append(' ').append(fmt(v[i + 4])).append(' ').append(fmt(v[i + 5])).append('\n');
            }
            for (int tri = 0; tri < count / 3; tri++) {
                int a = vertexOffset + tri * 3 + 1;
                int b = a + 1;
                int c = a + 2;
                sb.append("f ").append(a).append('/').append(a).append('/').append(a)
                        .append(' ').append(b).append('/').append(b).append('/').append(b)
                        .append(' ').append(c).append('/').append(c).append('/').append(c).append('\n');
            }
            vertexOffset += count;
        }
        return sb.toString();
    }

    public static String mtl(ModelRecipe recipe, ModelMesh mesh) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ModelCreator MTL export for JavaBlocks\n");
        for (MeshGroup group : mesh.groups()) {
            String name = group.material();
            MaterialSpec m;
            try {
                m = MaterialPresets.resolve(name, recipe.materials());
            } catch (IllegalArgumentException e) {
                m = MaterialSpec.DEFAULT;
            }
            Rgb base = m.baseColor();
            Rgb emissive = m.emissive();
            float spec = Math.max(m.metallic(), 0.04f);
            sb.append("newmtl ").append(name).append('\n');
            sb.append("Ka 0.000000 0.000000 0.000000\n");
            sb.append("Kd ").append(fmt(base.r())).append(' ').append(fmt(base.g())).append(' ').append(fmt(base.b())).append('\n');
            sb.append("Ks ").append(fmt(spec)).append(' ').append(fmt(spec)).append(' ').append(fmt(spec)).append('\n');
            sb.append("Ke ").append(fmt(emissive.r())).append(' ').append(fmt(emissive.g())).append(' ').append(fmt(emissive.b())).append('\n');
            sb.append("Ns ").append(fmt(Math.max(1f, (1f - m.roughness()) * 250f))).append('\n');
            sb.append("d ").append(fmt(m.opacity())).append('\n');
            sb.append("illum 2\n");
            sb.append("Pr ").append(fmt(m.roughness())).append('\n');
            sb.append("Pm ").append(fmt(m.metallic())).append('\n');
        }
        return sb.toString();
    }

    private static String fmt(float value) {
        String s = String.format(Locale.ROOT, "%.6f", value);
        if (s.equals("-0.000000")) return "0.000000";
        return s;
    }
}
