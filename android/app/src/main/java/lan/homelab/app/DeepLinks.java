package lan.homelab.app;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

// Deep-link parsing for homelab://view/<page>[/<tab>]. The allowlist is exactly the dashboard's ANDROID_ALLOWED set
// (src/app.jsx): flat views, legacy redirect slugs (infra, updates, hosts) and two-segment tabs (ops/*, fleet/*,
// ai/*). Pure Java so it is unit-testable without Android.
final class DeepLinks {
    static final Set<String> PAGES = new HashSet<>(Arrays.asList(
        "overview", "services", "ai", "media", "network", "fleet", "storage", "ops",
        "infra", "updates", "hosts",
        "ops/backups", "ops/energy", "ops/logs", "ops/timeline",
        "fleet/hosts", "fleet/updates",
        "ai/live", "ai/gpus", "ai/history", "ai/chat", "ai/monitor"));

    private DeepLinks() {}

    // "/ops/backups/" -> "ops/backups"; null/empty -> null.
    static String normalizePath(String raw) {
        if (raw == null) return null;
        String p = raw.trim();
        while (p.startsWith("/")) p = p.substring(1);
        while (p.endsWith("/") && !p.isEmpty()) p = p.substring(0, p.length() - 1);
        return p.isEmpty() ? null : p;
    }

    static boolean isAllowed(String path) { return path != null && PAGES.contains(path); }
}
