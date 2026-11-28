package lan.homelab.app;

import java.util.Arrays;
import java.util.Locale;
import org.json.JSONObject;

// Friendly names for the model ids /api/widget reports (the dashboard's PC_MODEL_NAMES), for the widget and the AI
// engine tile. Unknown ids get a plain title-case fallback. The dashboard also sends pc.model_label (one source of
// truth, the same names the page shows); display() prefers it and falls back here.
final class ModelNames {
    private ModelNames() {}

    static String label(String id) {
        if (id == null || id.isEmpty()) return "";
        switch (id) {
            case "qwen3.8-27b": return "Qwen3.8 27B";
            case "qwen3.8-27b-heretic": return "Heretic 27B";
            case "inkling-2-mini": return "Inkling 2 Mini";
            case "gemma-4-26b-a4b": return "Gemma 4 26B";
            default: break;
        }
        String[] parts = id.split("[-_.\\s]+");
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(p.substring(0, 1).toUpperCase(Locale.ROOT)).append(p.substring(1));
        }
        return b.toString();
    }

    // The widget JSON's model: pc.model_label when the dashboard sends it, else the id through label().
    static String display(JSONObject pc) {
        if (pc == null) return null;
        String l = pc.optString("model_label", null);
        if (l != null && !l.isEmpty()) return l;
        String id = pc.isNull("model") ? null : pc.optString("model", null);
        return id == null ? null : label(id);
    }
}
