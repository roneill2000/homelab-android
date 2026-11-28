package lan.homelab.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.service.quicksettings.Tile;
import org.json.JSONObject;

// Quick Settings: wake the gaming PC (Wake-on-LAN through the dashboard). Shows the PC's last known state.
public class WakePcTile extends BaseTileService {
    @Override
    public void onClick() { handleClick(); }

    @Override
    void refreshState() { LiveState.fetch(this); }

    @Override
    void onToggle() {
        post("Waking…");
        String msg;
        try {
            String body = Net.postForBody("/api/action/wake-pc", "{}");
            JSONObject r = body == null ? null : new JSONObject(body);
            msg = r == null ? "The dashboard refused the request."
                : !r.optBoolean("already") ? "Wake signal sent. The PC takes about 30 s."
                : r.optBoolean("cancelled_sleep") ? "The PC is on. Its sleep countdown was cancelled." : "The PC is already on.";
        } catch (Exception e) { msg = Net.unreachable(this); }
        toast(msg);
        post(null);
        HealthWidgetProvider.refreshNow(this);
    }

    @Override
    void renderTile(String override) {
        Tile t = getQsTile();
        if (t == null) return;
        String state = pcState(this);
        boolean known = state != null && !"unknown".equals(state) && LiveState.fresh(this);
        boolean on = known && !"off".equals(state);
        t.setLabel("Gaming PC");
        t.setState(!known ? Tile.STATE_INACTIVE : on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        String sub = override != null ? override : !known ? "Tap to wake" : on ? "On" : "Asleep · tap to wake";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) t.setSubtitle(sub);
        else t.setLabel("PC · " + sub);
        t.updateTile();
    }

    static String pcState(Context c) {
        SharedPreferences p = c.getSharedPreferences("homelab_widget", Context.MODE_PRIVATE);
        try { return new JSONObject(p.getString("json", "{}")).optJSONObject("pc").optString("state", null); }
        catch (Exception e) { return null; }
    }
}
