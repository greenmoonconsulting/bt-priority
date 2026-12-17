package greenmoon.btpriority;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import rikka.shizuku.Shizuku;

/** Starts Keep again by itself when Shizuku comes up (after a phone restart Shizuku hands this app its connection) or
 *  after an app update (Boot), as long as BT Priority is switched on. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Shizuku.addBinderReceivedListenerSticky(() -> {
            if (!Keep.running && Main.on(this)) {
                new Thread(() -> Shell.start(this)).start();
            }
        });
    }

    /** Phone started or app updated: only wakes the app, so Shizuku's connection (above) arrives. */
    public static class Boot extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
        }
    }
}
