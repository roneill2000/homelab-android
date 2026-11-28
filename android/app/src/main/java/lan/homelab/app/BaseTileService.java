package lan.homelab.app;

import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.TileService;
import android.widget.Toast;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

// Shared wiring for the Quick Settings tiles: one background executor and Handler per tile, a tap-in-flight guard
// (so rapid double-taps can't send two POSTs) and cancellation of in-flight work when the shade closes.
// Subclasses implement refreshState(), onToggle() and renderTile(override).
abstract class BaseTileService extends TileService {
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "qs-tile");
        t.setDaemon(true);
        return t;
    });
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean listenersDown = false;
    private final AtomicBoolean tapInFlight = new AtomicBoolean(false);
    private volatile Future<?> pending = null;

    // Fetch and cache the state (LiveState, /api/maintenance, /api/ai/queue…). Never throws.
    abstract void refreshState();

    // Run one toggle action (the slow, network-bound work). Never throws.
    abstract void onToggle();

    // Render the tile from its current cached state; override replaces the subtitle mid-action.
    abstract void renderTile(String override);

    @Override
    public void onStartListening() {
        super.onStartListening();
        listenersDown = false;
        renderTile(null);
        pending = run(() -> {
            try { refreshState(); } catch (Exception ignored) { }
            if (!listenersDown) post(null);
        });
    }

    @Override
    public void onStopListening() {
        super.onStopListening();
        listenersDown = true;
        if (pending != null) pending.cancel(false);
        pending = null;
    }

    // One tap at a time: the second tap is a no-op while the first is in flight.
    protected final void handleClick() {
        if (!tapInFlight.compareAndSet(false, true)) return;
        if (isLocked()) unlockAndRun(this::runTap);
        else runTap();
    }

    private void runTap() {
        if (listenersDown) { tapInFlight.set(false); return; }
        pending = run(() -> {
            try { onToggle(); } finally { tapInFlight.set(false); }
        });
    }

    protected void post(String override) {
        if (listenersDown) return;
        main.post(() -> renderTile(override));
    }

    protected void toast(String message) {
        if (listenersDown) return;
        main.post(() -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show());
    }

    private Future<?> run(Runnable r) {
        try { return executor.submit(r); } catch (Exception e) { return null; }
    }
}
