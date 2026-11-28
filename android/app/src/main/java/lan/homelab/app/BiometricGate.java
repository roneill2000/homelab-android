package lan.homelab.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.app.KeyguardManager;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.fragment.app.FragmentActivity;
import org.json.JSONObject;

// Action-level biometric gate (spec v1.11, item 5). The dashboard's destructive actions and the wake-pc shortcut
// prompt once per session: a 5-minute in-memory grace window (SystemClock.elapsedRealtime, never persisted) instead
// of asking on every tap. Modes: off (everything runs), actions (default; the bridge requestAuth path + the wake-pc
// shortcut prompt), app (also locks on resume; kept off by default). Grace is cleared when the device locks or the
// app stays in the background longer than the window. A phone with no screen lock fails open so the app never
// bricks (the page may show a one-time hint). Bridge threads never block: every result is dispatched on the UI thread.
final class BiometricGate {
    static final String PREFS = "homelab";
    static final String KEY_MODE = "biometric_mode";
    static final String MODE_OFF = "off";
    static final String MODE_ACTIONS = "actions";
    static final String MODE_APP = "app";
    static final long GRACE_MS = 5 * 60 * 1000;

    interface Target { void dispatch(String reqId, boolean ok, String reason); }
    interface AuthCallback { void onAuthResult(boolean ok, String reason); }

    private final Activity activity;
    private final Context app;
    private final Target target;  // JS path: MainActivity evaluates window.__homelabAuthResult
    private long lastAuthElapsedMs = 0;
    private long backgroundedAt = 0;
    private Object pendingToken = null;
    private boolean inFlight = false;

    BiometricGate(Activity activity, Context app, Target target) {
        this.activity = activity;
        this.app = app.getApplicationContext();
        this.target = target;
    }

    static String mode(Context c) {
        String m = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, MODE_ACTIONS);
        return (MODE_OFF.equals(m) || MODE_ACTIONS.equals(m) || MODE_APP.equals(m)) ? m : MODE_ACTIONS;
    }

    static void setMode(Context c, String m) {
        if (MODE_OFF.equals(m) || MODE_ACTIONS.equals(m) || MODE_APP.equals(m))
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, m).apply();
    }

    boolean isEnabled() { return !MODE_OFF.equals(mode(app)); }

    boolean appMode() { return MODE_APP.equals(mode(app)); }

    long lastAuthElapsedMs() { return lastAuthElapsedMs; }

    boolean graceValid() { return lastAuthElapsedMs > 0 && SystemClock.elapsedRealtime() - lastAuthElapsedMs < GRACE_MS; }

    void clearGrace() { lastAuthElapsedMs = 0; }

    void onBackgrounded() {
        if (backgroundedAt == 0) backgroundedAt = SystemClock.elapsedRealtime();
    }

    void onResumed() {
        KeyguardManager km = (KeyguardManager) app.getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null && km.isDeviceLocked()) clearGrace();
        if (backgroundedAt > 0 && SystemClock.elapsedRealtime() - backgroundedAt > GRACE_MS) clearGrace();
        backgroundedAt = 0;
    }

    static boolean deviceSecure(Context c) {
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure();
    }

    // BIOMETRIC_STRONG | DEVICE_CREDENTIAL on API 30+ (strong biometric or PIN/pattern/password; weak 2D-camera
    // unlock is excluded). On 26-29 the combined flag throws IllegalArgumentException, so check STRONG alone there.
    static int canAuthenticate(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                return BiometricManager.from(c).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            }
            return BiometricManager.from(c).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        } catch (Exception e) {
            return BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED;
        }
    }

    static boolean validId(String id) { return id != null && id.matches("[A-Za-z0-9_-]{1,64}"); }

    static String clamp(String s, int max) { return s == null ? "" : (s.length() <= max ? s : s.substring(0, max)); }

    String biometricStatus() {
        try {
            JSONObject o = new JSONObject();
            o.put("available", canAuthenticate(app) == BiometricManager.BIOMETRIC_SUCCESS);
            o.put("deviceSecure", deviceSecure(app));
            o.put("mode", mode(app));
            o.put("graceSec", GRACE_MS / 1000);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    // JS path (dashboard bridge): dispatch {ok, reason} via the target on the UI thread. Never blocks.
    void requestAuth(String reqId, String title, String subtitle, int maxAgeSec) {
        if (!validId(reqId)) { immediate(reqId, false, "error"); return; }
        if (!isEnabled()) { immediate(reqId, true, "disabled"); return; }
        if (maxAgeSec > 0 && graceValid()) { immediate(reqId, true, "cached"); return; }
        if (inFlight) { immediate(reqId, false, "busy"); return; }
        if (!deviceSecure(app)) { immediate(reqId, true, "no_device_lock"); return; }
        if (canAuthenticate(app) != BiometricManager.BIOMETRIC_SUCCESS) { immediate(reqId, false, "unavailable"); return; }
        begin(reqId, clamp(title, 60), clamp(subtitle, 120), target);
    }

    // Native path (wake-pc shortcut): fires a one-shot callback on the UI thread.
    void requestAuthNative(String title, String subtitle, int maxAgeSec, AuthCallback cb) {
        if (!isEnabled()) { postToUi(() -> cb.onAuthResult(true, "disabled")); return; }
        if (maxAgeSec > 0 && graceValid()) { postToUi(() -> cb.onAuthResult(true, "cached")); return; }
        if (inFlight) { postToUi(() -> cb.onAuthResult(false, "busy")); return; }
        if (!deviceSecure(app)) { postToUi(() -> cb.onAuthResult(true, "no_device_lock")); return; }
        if (canAuthenticate(app) != BiometricManager.BIOMETRIC_SUCCESS) { postToUi(() -> cb.onAuthResult(false, "unavailable")); return; }
        begin(null, clamp(title, 60), clamp(subtitle, 120), new Target() {
            @Override public void dispatch(String reqId, boolean ok, String reason) {
                postToUi(() -> cb.onAuthResult(ok, reason));
            }
        });
    }

    private void immediate(String reqId, boolean ok, String reason) {
        postToUi(() -> target.dispatch(reqId, ok, reason));
    }

    private void begin(final String reqId, final String title, final String subtitle, final Target target2) {
        pendingToken = new Object();
        Object token = pendingToken;
        inFlight = true;
        postToUi(() -> showPrompt(reqId, title, subtitle, token, target2));
    }

    private void showPrompt(final String reqId, String title, String subtitle, final Object token, final Target target2) {
        try {
            BiometricPrompt prompt = new BiometricPrompt((FragmentActivity) activity, new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                    finish(token, target2, reqId, true, "biometric");
                }
                @Override public void onAuthenticationFailed() { /* keep the prompt open */ }
                @Override public void onAuthenticationError(int code, CharSequence message) {
                    finish(token, target2, reqId, false, code == BiometricPrompt.ERROR_CANCELED ? "cancelled" : "error");
                }
            });
            BiometricPrompt.PromptInfo.Builder pb = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setConfirmationRequired(false);
            if (!subtitle.isEmpty()) pb.setSubtitle(subtitle);
            // No negative button (it throws with DEVICE_CREDENTIAL); no CryptoObject (no per-device signed token yet).
            if (Build.VERSION.SDK_INT >= 30) {
                pb.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            } else {
                // Without DEVICE_CREDENTIAL (API 26-29) the library requires a negative button, or build() throws.
                pb.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Cancel");
            }
            prompt.authenticate(pb.build());
        } catch (Exception e) {
            finish(token, target2, reqId, false, "error");
        }
    }

    // Exactly-once per prompt: the token guard kills late/duplicate callbacks after cancel().
    private void finish(Object token, Target target2, String reqId, boolean ok, String reason) {
        if (pendingToken != token) return;
        pendingToken = null;
        inFlight = false;
        if (ok) lastAuthElapsedMs = SystemClock.elapsedRealtime();
        postToUi(() -> target2.dispatch(reqId, ok, reason));
    }

    void cancel() {
        pendingToken = null;
        inFlight = false;
    }

    private void postToUi(Runnable r) {
        try {
            if (activity != null && !activity.isDestroyed() && !activity.isFinishing()) activity.runOnUiThread(r);
            else new Thread(r).start();
        } catch (Exception e) {
            new Thread(r).start();
        }
    }
}
