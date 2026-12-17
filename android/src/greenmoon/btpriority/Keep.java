package greenmoon.btpriority;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The watcher: keeps media on the highest checked speaker in range. Android lets only the system (and adb's shell)
 *  connect a speaker or pick where media plays, so Shell starts this as an instrumentation from Shizuku (adb's rights):
 *  it borrows just BLUETOOTH_PRIVILEGED and BLUETOOTH_CONNECT from the shell, and works through the A2DP profile only -
 *  never BluetoothDevice.connect() (that asks for calls too), never call audio (Rules has the rest). It lives in the
 *  app's own process until the phone restarts or the app is updated; Main and App start it again through Shizuku. */
public class Keep extends Instrumentation {
    static final String TAG = "BtPriority";
    static final long TICK = 30_000L;
    /** True in the process Keep runs in (set before the app's own code runs, so App never starts a second one). */
    static volatile boolean running;

    private Context ctx;
    private Handler h;
    private BluetoothAdapter adapter;
    private BluetoothA2dp a2dp;
    private final Map<String, Long> tried = new HashMap<>();
    private final Map<String, Integer> fails = new HashMap<>();

    public Keep() {
        running = true;
    }

    @Override
    public void onCreate(Bundle args) {
        super.onCreate(args);
        start();   // (onStart on its own thread)
    }

    @Override
    public void onStart() {
        ctx = getTargetContext();
        // (not as an accessibility client: the Remote app's accessibility service keeps running)
        UiAutomation ua = getUiAutomation(Build.VERSION.SDK_INT >= 33 ? 2 /* FLAG_DONT_USE_ACCESSIBILITY */
                : UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        ua.adoptShellPermissionIdentity("android.permission.BLUETOOTH_PRIVILEGED", "android.permission.BLUETOOTH_CONNECT");
        Looper.prepare();
        h = new Handler(Looper.myLooper());
        adapter = ctx.getSystemService(BluetoothManager.class).getAdapter();
        say("started");
        adapter.getProfileProxy(ctx, new BluetoothProfile.ServiceListener() {
            public void onServiceConnected(int p, BluetoothProfile proxy) {
                a2dp = (BluetoothA2dp) proxy;
                soon(1000);
            }

            public void onServiceDisconnected(int p) {
                a2dp = null;
            }
        }, BluetoothProfile.A2DP);
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        f.addAction("android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED");
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Main.CHANGED);
        BroadcastReceiver r = new BroadcastReceiver() {
            public void onReceive(Context c, Intent i) {
                soon(2000);
            }
        };
        if (Build.VERSION.SDK_INT >= 33) {
            ctx.registerReceiver(r, f, null, h, Context.RECEIVER_EXPORTED);
        } else {
            ctx.registerReceiver(r, f, null, h);
        }
        h.post(new Runnable() {
            public void run() {
                tick();
                h.postDelayed(this, TICK);
            }
        });
        Looper.loop();
    }

    private final Runnable once = this::tick;

    /** A check in ms (a Bluetooth change, the list changed): several changes in a row give one check. */
    private void soon(long ms) {
        h.removeCallbacks(once);
        h.postDelayed(once, ms);
    }

    private void tick() {
        try {
            if (a2dp == null || !adapter.isEnabled() || !Main.on(ctx)) {
                return;
            }
            List<String> order = Main.order(ctx);
            Map<String, Integer> state = new HashMap<>();
            Map<String, BluetoothDevice> byAddr = new HashMap<>();
            for (BluetoothDevice d : adapter.getBondedDevices()) {
                state.put(d.getAddress(), a2dp.getConnectionState(d));
                byAddr.put(d.getAddress(), d);
            }
            for (String a : order) {
                if (state.getOrDefault(a, 0) == Rules.CONNECTED) {
                    fails.remove(a);
                }
            }
            BluetoothDevice act = active();
            String what = Rules.next(order, state, act == null ? null : act.getAddress(), tried, fails,
                    System.currentTimeMillis());
            if (what == null) {
                return;
            }
            BluetoothDevice d = byAddr.get(what.substring(what.indexOf(' ') + 1));
            if (d == null) {
                return;
            }
            if (what.startsWith("activate")) {
                boolean ok = (Boolean) hidden("setActiveDevice", d);
                say((ok ? "Media moved to " : "Could not move media to ") + name(d));
            } else {
                tried.put(d.getAddress(), System.currentTimeMillis());
                fails.merge(d.getAddress(), 1, Integer::sum);
                boolean ok = (Boolean) hidden("connect", d);
                say((ok ? "Looking for " : "Could not look for ") + name(d));
            }
        } catch (Throwable e) {
            say("error: " + e);
        }
    }

    private BluetoothDevice active() {
        try {
            return (BluetoothDevice) hidden("getActiveDevice");
        } catch (Throwable e) {
            try {   // (Android 13 on: the adapter's own list)
                Method m = BluetoothAdapter.class.getMethod("getActiveDevices", int.class);
                @SuppressWarnings("unchecked") List<BluetoothDevice> l = (List<BluetoothDevice>) m.invoke(adapter,
                        BluetoothProfile.A2DP);
                return l == null || l.isEmpty() ? null : l.get(0);
            } catch (Throwable e2) {
                return null;
            }
        }
    }

    /** One of BluetoothA2dp's system calls (am instrument --no-hidden-api-checks lets Keep see them). */
    private Object hidden(String name, Object... args) throws Exception {
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = BluetoothDevice.class;
        }
        return BluetoothA2dp.class.getMethod(name, types).invoke(a2dp, args);
    }

    private String name(BluetoothDevice d) {
        String n = d.getName();
        return n == null ? d.getAddress() : n;
    }

    private void say(String s) {
        Log.i(TAG, s);
        Main.prefs(ctx).edit().putString("said", s).putLong("saidAt", System.currentTimeMillis()).apply();
    }
}
