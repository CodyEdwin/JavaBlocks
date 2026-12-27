package com.javablocks.modelcreator.mesh;

import java.util.List;
import java.util.Locale;

/** Heuristic quality report for a generated model. Scores detail, variety, materials and grounding. */
public record QualityReport(
        int score,
        String grade,
        boolean aaaReady,
        int parts,
        int materials,
        int triangles,
        int distinctShapes,
        List<String> strengths,
        List<String> warnings
) {
    public QualityReport {
        strengths = List.copyOf(strengths);
        warnings = List.copyOf(warnings);
    }

    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "Quality score: %d/100 (grade %s%s)", score, grade, aaaReady ? ", AAA-ready" : ""));
        sb.append(" | parts=").append(parts).append(", materials=").append(materials)
                .append(", shapes=").append(distinctShapes).append(", triangles=").append(triangles);
        return sb.toString();
    }

    public String detailedText() {
        StringBuilder sb = new StringBuilder(summary());
        if (!strengths.isEmpty()) {
            sb.append("\nStrengths:");
            for (String s : strengths) sb.append("\n- ").append(s);
        }
        if (!warnings.isEmpty()) {
            sb.append("\nWarnings / improvements:");
            for (String w : warnings) sb.append("\n- ").append(w);
        }
        return sb.toString();
    }
}
