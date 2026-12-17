package greenmoon.btpriority;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.text.style.SuperscriptSpan;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.install.model.UpdateAvailability;

import rikka.shizuku.Shizuku;

/** BT Priority's screen: On / Off, the phone's paired audio devices with the checked ones in priority order (top first,
 *  arrows to move), and what the watcher (Keep) last did. Everything is kept on this phone, nothing is sent anywhere. */
public class Main extends Activity {
    static final String CHANGED = "greenmoon.btpriority.CHANGED";
    private static final ParcelUuid A2DP_SINK = ParcelUuid.fromString("0000110B-0000-1000-8000-00805F9B34FB");

    private TextView status, said;
    private Button go, fix;
    private LinearLayout list;
    private final Handler tick = new Handler(Looper.getMainLooper());

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("bt", MODE_PRIVATE);
    }

    static boolean on(Context c) {
        return prefs(c).getBoolean("on", false);
    }

    /** The checked speakers' addresses, top first. */
    static List<String> order(Context c) {
        String s = prefs(c).getString("order", "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split(",")));
    }

    private void save(List<String> order) {
        prefs(this).edit().putString("order", String.join(",", order)).apply();
        sendBroadcast(new Intent(CHANGED).setPackage(getPackageName()));
        show();
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 48, 48, 48);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(17, 17, 17));
        scroll.addView(box);

        LinearLayout head = new LinearLayout(this);   // (top bar: the name, then the Update icon)
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(30, Color.WHITE, "BT Priority");
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        head.addView(updateIcon());
        box.addView(head);
        box.addView(text(15, Color.rgb(170, 170, 170),
                "Keeps music on the highest checked Bluetooth speaker in range."));
        status = text(17, Color.WHITE, "");
        box.addView(status, margin(32));
        fix = new Button(this);
        fix.setOnClickListener(v -> fix());
        box.addView(fix, margin(12));
        go = new Button(this);
        go.setTextSize(22);
        go.setOnClickListener(v -> {
            prefs(this).edit().putBoolean("on", !on(this)).apply();
            sendBroadcast(new Intent(CHANGED).setPackage(getPackageName()));
            if (on(this)) {
                new Thread(() -> Shell.start(getApplicationContext())).start();
            }
            show();
        });
        box.addView(go, margin(12));

        box.addView(text(20, Color.WHITE, "Speakers, top first"), margin(40));
        box.addView(text(14, Color.rgb(170, 170, 170), "Unchecked devices (hearing aids, earbuds) are never touched, "
                + "and while one of them plays BT Priority waits. Phone calls are never touched."));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        box.addView(list, margin(12));

        said = text(14, Color.rgb(150, 150, 150), "");
        box.addView(said, margin(32));
        setContentView(scroll);
        if (android.os.Build.VERSION.SDK_INT >= 35) {   // (Android 15 on draws under the bars: the screen kept clear)
            android.util.TypedValue bar = new android.util.TypedValue();
            int top = getTheme().resolveAttribute(android.R.attr.actionBarSize, bar, true)
                    ? android.util.TypedValue.complexToDimensionPixelSize(bar.data, getResources().getDisplayMetrics()) : 0;
            scroll.setOnApplyWindowInsetsListener((v, in) -> {
                android.graphics.Insets b = in.getInsets(android.view.WindowInsets.Type.systemBars());
                v.setPadding(b.left, b.top + top, b.right, b.bottom);
                return android.view.WindowInsets.CONSUMED;
            });
        }
        Shizuku.addRequestPermissionResultListener((code, result) -> runOnUiThread(this::show));
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
        tick.postDelayed(new Runnable() {
            public void run() {
                showStatus();
                tick.postDelayed(this, 3000);
            }
        }, 3000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        tick.removeCallbacksAndMessages(null);
    }

    /** The one step still missing: Bluetooth permission, Shizuku (install, start, allow), or starting the watcher. */
    private String missing() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return "Allow Nearby devices (to see your speakers)";
        }
        String p = Shell.problem(this);
        if (p != null) {
            return p;
        }
        return on(this) && !Keep.running ? "Not watching yet" : null;
    }

    private void fix() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
        } else if (!Shell.installed(this)) {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api")));
        } else if (!Shizuku.pingBinder()) {
            startActivity(getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api"));
        } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(Shell.ASK);
        } else {
            new Thread(() -> Shell.start(getApplicationContext())).start();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        show();
    }

    private void show() {
        showStatus();
        list.removeAllViews();
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        List<String> order = order(this);
        List<BluetoothDevice> audio = new ArrayList<>();
        for (BluetoothDevice d : getSystemService(BluetoothManager.class).getAdapter().getBondedDevices()) {
            if (isAudio(d)) {
                audio.add(d);
            }
        }
        audio.sort((a, b) -> {   // (checked in their order, then the rest by name)
            int ia = order.indexOf(a.getAddress()), ib = order.indexOf(b.getAddress());
            if (ia >= 0 || ib >= 0) {
                return ia < 0 ? 1 : ib < 0 ? -1 : ia - ib;
            }
            return String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName()));
        });
        for (BluetoothDevice d : audio) {
            String addr = d.getAddress();
            int at = order.indexOf(addr);
            LinearLayout row = new LinearLayout(this);
            CheckBox c = new CheckBox(this);
            c.setText((at >= 0 ? (at + 1) + ". " : "") + (d.getName() == null ? addr : d.getName()));
            c.setTextColor(Color.WHITE);
            c.setTextSize(17);
            c.setChecked(at >= 0);
            c.setOnCheckedChangeListener((v, yes) -> {
                List<String> o = order(this);
                o.remove(addr);
                if (yes) {
                    o.add(addr);
                }
                save(o);
            });
            row.addView(c, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            if (at >= 0) {
                row.addView(move("▲", addr, -1));
                row.addView(move("▼", addr, 1));
            }
            list.addView(row);
        }
        if (audio.isEmpty()) {
            list.addView(text(15, Color.rgb(170, 170, 170), "No paired speakers yet: pair them in Bluetooth settings."));
        }
    }

    private Button move(String label, String addr, int by) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(v -> {
            List<String> o = order(this);
            int i = o.indexOf(addr), j = i + by;
            if (i >= 0 && j >= 0 && j < o.size()) {
                o.set(i, o.get(j));
                o.set(j, addr);
                save(o);
            }
        });
        return b;
    }

    private void showStatus() {
        boolean on = on(this);
        String m = missing();
        status.setText(!on ? "Off" : m != null ? m : "On - watching your speakers");
        status.setTextColor(!on ? Color.rgb(170, 170, 170) : m != null ? Color.rgb(255, 180, 60) : Color.rgb(110, 220, 120));
        fix.setText(m == null ? "" : m.startsWith("Allow Nearby") ? "Allow" : m.startsWith("Needs") ? "Get Shizuku"
                : m.startsWith("Shizuku is not") ? "Open Shizuku" : m.startsWith("Allow BT") ? "Allow in Shizuku" : "Start");
        fix.setVisibility(m == null || (!on && m.equals("Not watching yet")) ? Button.GONE : Button.VISIBLE);
        go.setText(on ? "Turn off" : "Turn on");
        String s = prefs(this).getString("said", "");
        long at = prefs(this).getLong("saidAt", 0);
        said.setText(s.isEmpty() ? "" : "Last: " + s + " (" + android.text.format.DateUtils.getRelativeTimeSpanString(at) + ")");
    }

    /** The Update icon ⟳, copied from the Remote app's Play build (Main.kt + play/Flavor.kt): a dot on
     *  it, outlined orange, when Play has a newer BT Priority for this account; a tap opens its Play page (Play installs
     *  it). Only a tap updates. */
    private TextView updateIcon() {
        TextView v = text(20, 0xFF9AA0A6, "⟳");   // (Remote's colours: Ui.DIM, ORANGE)
        int dp = Math.round(getResources().getDisplayMetrics().density);
        v.setGravity(Gravity.CENTER);
        v.setPadding(12 * dp, 4 * dp, 12 * dp, 4 * dp);
        v.setBackground(ring(Color.rgb(53, 59, 72), dp));
        v.setContentDescription("Update BT Priority");
        v.setOnClickListener(x -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=" + getPackageName())));
            }
        });
        AppUpdateManagerFactory.create(this).getAppUpdateInfo().addOnSuccessListener(i -> {
            if (i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {   // (a dot on it, and orange)
                int orange = 0xFFFF9F1C;
                v.setBackground(ring(orange, dp));
                v.setTextColor(orange);
                SpannableString s = new SpannableString("⟳●");
                s.setSpan(new RelativeSizeSpan(0.5f), 1, 2, 0);
                s.setSpan(new SuperscriptSpan(), 1, 2, 0);
                v.setText(s);
                v.setContentDescription("Update BT Priority - a newer version is out");
            }
        });
        return v;
    }

    private static GradientDrawable ring(int color, int dp) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(10 * dp);
        g.setStroke(2 * dp, color);
        return g;
    }

    private static boolean isAudio(BluetoothDevice d) {
        BluetoothClass k = d.getBluetoothClass();
        if (k != null && k.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO) {
            return true;
        }
        ParcelUuid[] u = d.getUuids();
        return u != null && Arrays.asList(u).contains(A2DP_SINK);
    }

    private TextView text(int size, int color, String s) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setText(s);
        return t;
    }

    private static LinearLayout.LayoutParams margin(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = top;
        return p;
    }
}
