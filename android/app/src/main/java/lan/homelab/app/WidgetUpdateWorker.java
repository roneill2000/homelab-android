package lan.homelab.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.NetworkType;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import org.json.JSONObject;

// Fetches /api/widget through LiveState (Net: the one cleartext address, short timeouts). A failure
// (away from home, server down) keeps the last good values and marks the widget "Away"; it never writes zeros.
public class WidgetUpdateWorker extends Worker {
    public WidgetUpdateWorker(@NonNull Context context, @NonNull WorkerParameters params) { super(context, params); }

    static Constraints constraints() {
        return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        // Off the LAN (cellular/metered with no VPN) there is nothing to read: the widget keeps its last values.
        if (!hasLanNetwork(c)) { HealthWidgetProvider.render(c); return Result.success(); }
        SharedPreferences p = LiveState.prefs(c);
        JSONObject d = LiveState.fetch(c);  // caches it and clears "away" on success
        if (d == null) p.edit().putBoolean("away", true).apply();
        // Problem alerts come from ntfy (instant, works away from home); the app's own 15-minute check is off unless
        // the "app_alerts" preference is set (v1.6, 30 Oct 2026).
        else if (p.getBoolean("app_alerts", false)) Alerts.process(c, d);
        HealthWidgetProvider.render(c);
        return Result.success();
    }

    // The dashboard lives on the LAN: only Wi-Fi or a VPN carries the app to it. A metered/cellular-only network
    // must not wake the radio to time out against 192.168.0.2 every 15 minutes.
    static boolean hasLanNetwork(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
        } catch (Exception e) {
            return false;
        }
    }
}
