package lan.homelab.app;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;
import org.json.JSONObject;

// Quick Settings: pause the AI services / free the GPU (the dashboard's Pause AI). Reads the GPU session-lease state
// (GET /api/ai/queue: manual_paused, game_paused, holder); a tap posts paused=true to freeze the engines (it unloads
// them) or paused=false to resume. Lit while paused. Unlock first.
public class AiEngineTile extends TileService {
    private volatile boolean pending = false;

    @Override
    public void onStartListening() {
        render(null);
        new Thread(() -> { fetch(this); post(null); }, "tile-ai-state").start();
    }

    @Override
    public void onClick() {
        if (pending) return;
        if (isLocked()) unlockAndRun(this::toggle); else toggle();
    }

    private void toggle() {
        if (pending) return;
        render("Checking…");
        new Thread(() -> {
            JSONObject q = fetch(this);
            if (q == null) { toast(Net.unreachable(this)); post(null); return; }
            boolean manual = q.optBoolean("manual_paused", false);
            boolean game = q.optBoolean("game_paused", false);
            if (game && !manual) { toast("A game is using the GPU right now."); post(null); return; }
            pending = true;
            post(manual ? "Resuming…" : "Pausing AI…");
            String msg;
            try {
                String body = Net.postForBody("/api/action/ai-pause", "{\"paused\":" + !manual + "}");
                JSONObject r = body == null ? null : new JSONObject(body);
                if (r == null) msg = "The dashboard refused the request.";
                else if (!r.optBoolean("ok")) msg = r.optString("error", "The dashboard refused the request.");
                else msg = manual ? "AI is back on." : "AI paused. The GPU is free.";
            } catch (Exception e) { msg = Net.unreachable(this); }
            pending = false;
            toast(msg);
            fetch(this);  // one refresh after the tap: the tile shows the new state immediately
            post(null);
            HealthWidgetProvider.render(this);
        }, "tile-ai").start();
    }

    // GET /api/ai/queue: who holds the GPU and whether AI is paused. Null when the dashboard can't be reached.
    static JSONObject fetch(android.content.Context c) {
        try {
            JSONObject d = new JSONObject(Net.get("/api/ai/queue", 8192));
            if (!d.has("enabled")) return null;
            LiveState.prefs(c).edit().putString("ai_queue", d.toString()).apply();
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    static JSONObject cached(android.content.Context c) {
        try { return new JSONObject(LiveState.prefs(c).getString("ai_queue", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static String model(android.content.Context c) {
        JSONObject pc = LiveState.cached(c).optJSONObject("pc");
        return pc == null || pc.isNull("model") ? null : pc.optString("model", null);
    }

    private void post(String override) { new Handler(Looper.getMainLooper()).post(() -> render(override)); }

    private void toast(String m) { new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }

    private void render(String override) {
        Tile t = getQsTile();
        if (t == null) return;
        JSONObject q = cached(this);
        boolean manual = q.optBoolean("manual_paused", false);
        boolean game = q.optBoolean("game_paused", false);
        boolean known = q.has("enabled");
        // The widget is only part of the picture while the PC answers; off means the AI can't run either.
        JSONObject pc = LiveState.cached(this).optJSONObject("pc");
        boolean pcOff = pc != null && "off".equals(pc.optString("state")) && LiveState.fresh(this);
        String id = model(this);
        String modelLabel = id != null ? ModelNames.label(id) : null;
        t.setLabel("AI engine");
        t.setState(manual ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        String sub;
        if (override != null) sub = override;
        else if (!known) sub = "Unknown";
        else if (manual) sub = "Paused · tap to resume";
        else if (game) sub = "Game paused";
        else if (pcOff) sub = "PC asleep";
        else sub = (modelLabel != null ? modelLabel : "Nothing loaded") + " · tap to free GPU";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) t.setSubtitle(sub);
        else t.setLabel("AI · " + sub);
        t.updateTile();
    }
}
