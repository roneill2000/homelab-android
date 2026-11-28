package lan.homelab.app;

import android.content.Context;
import android.os.Build;
import android.service.quicksettings.Tile;
import org.json.JSONObject;

// Quick Settings: pause the AI services / free the GPU (the dashboard's Pause AI). Reads the GPU session-lease state
// (GET /api/ai/queue: manual_paused, game_paused, holder); a tap posts paused=true to freeze the engines (it unloads
// them) or paused=false to resume. Lit while paused. Unlock first.
public class AiEngineTile extends BaseTileService {
    @Override
    public void onClick() { handleClick(); }

    @Override
    void refreshState() { fetch(this); }

    @Override
    void onToggle() {
        post("Checking…");
        JSONObject q = fetch(this);
        if (q == null) { toast(Net.unreachable(this)); return; }
        boolean manual = q.optBoolean("manual_paused", false);
        boolean game = q.optBoolean("game_paused", false);
        if (game && !manual) { toast("A game is using the GPU right now."); return; }
        post(manual ? "Resuming…" : "Pausing AI…");
        String msg;
        try {
            String body = Net.postForBody("/api/action/ai-pause", "{\"paused\":" + !manual + "}");
            JSONObject r = body == null ? null : new JSONObject(body);
            if (r == null) msg = "The dashboard refused the request.";
            else if (!r.optBoolean("ok")) msg = r.optString("error", "The dashboard refused the request.");
            else msg = manual ? "AI is back on." : "AI paused. The GPU is free.";
        } catch (Exception e) { msg = Net.unreachable(this); }
        toast(msg);
        fetch(this);  // one refresh after the tap: the tile shows the new state immediately
        post(null);
        HealthWidgetProvider.render(this);
    }

    // GET /api/ai/queue: who holds the GPU and whether AI is paused. Null when the dashboard can't be reached.
    static JSONObject fetch(Context c) {
        try {
            JSONObject d = new JSONObject(Net.get("/api/ai/queue", 8192));
            if (!d.has("enabled")) return null;
            LiveState.prefs(c).edit().putString("ai_queue", d.toString()).apply();
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    static JSONObject cached(Context c) {
        try { return new JSONObject(LiveState.prefs(c).getString("ai_queue", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    @Override
    void renderTile(String override) {
        Tile t = getQsTile();
        if (t == null) return;
        JSONObject q = cached(this);
        boolean manual = q.optBoolean("manual_paused", false);
        boolean game = q.optBoolean("game_paused", false);
        boolean known = q.has("enabled");
        // The widget is part of the picture only while the PC answers; off means the AI can't run either.
        JSONObject pc = LiveState.cached(this).optJSONObject("pc");
        boolean pcOff = pc != null && "off".equals(pc.optString("state")) && LiveState.fresh(this);
        String modelLabel = pc == null ? null : ModelNames.display(pc);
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
