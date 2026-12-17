package greenmoon.btpriority;

import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.InputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

/** Starts Keep through Shizuku (a free Play app that runs commands with adb's rights, started once after each phone
 *  restart): `am instrument` from the shell is what lets Keep borrow the shell's Bluetooth rights. */
final class Shell {
    static final int ASK = 7;
    private static long lastStart;

    private Shell() {
    }

    /** Where Shizuku stands, in words, or null when Keep can be started. */
    static String problem(Context c) {
        if (!Shizuku.pingBinder()) {
            return installed(c) ? "Shizuku is not running: open Shizuku and start it (needed after each phone restart)"
                    : "Needs the free app Shizuku (Google Play)";
        }
        if (Shizuku.isPreV11()) {
            return "Shizuku is too old: update it";
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return "Allow BT Priority in Shizuku";
        }
        return null;
    }

    static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Starts Keep (this app's process restarts as Keep's, so an open screen closes for a moment). At most once a minute. */
    static synchronized boolean start(Context c) {
        if (Keep.running || problem(c) != null || System.currentTimeMillis() - lastStart < 60_000L) {
            return false;
        }
        lastStart = System.currentTimeMillis();
        String pkg = c.getPackageName();
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"am", "instrument", "--no-hidden-api-checks",
                    pkg + "/" + Keep.class.getName()}, null, null);   // (Play id aitechdad.btpriority, code greenmoon.btpriority)
            Log.i(Keep.TAG, "am instrument: " + read(p.getInputStream()) + read(p.getErrorStream()));
            return true;
        } catch (Throwable e) {
            Log.e(Keep.TAG, "start", e);
            return false;
        }
    }

    private static String read(InputStream in) throws java.io.IOException {
        StringBuilder s = new StringBuilder();
        byte[] b = new byte[4096];
        for (int n; (n = in.read(b)) > 0; ) {
            s.append(new String(b, 0, n));
        }
        return s.toString().trim();
    }
}
