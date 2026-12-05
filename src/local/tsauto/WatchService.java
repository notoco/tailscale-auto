package local.tsauto;

import android.app.*;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.net.*;
import android.net.wifi.WifiInfo;
import android.os.*;
import android.text.format.DateFormat;
import android.util.Log;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Watches Wi-Fi and tells Tailscale to connect/disconnect when "at home" changes. */
public class WatchService extends Service {
    private static final String TAG = "TsAuto";
    private static final String CHANNEL = "watch";
    private static final long DEBOUNCE_MS = 2000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Network, String> wifi = new HashMap<>();
    private final Runnable evaluate = this::evaluate;
    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback callback;
    private PowerManager.WakeLock wakeLock;
    /** Last state we acted on (kept while the service lives); null = act on next evaluation. Manual toggles are left alone. */
    private Boolean atHome;

    static Set<String> home(Context c) {
        return c.getSharedPreferences("cfg", MODE_PRIVATE).getStringSet("home", Set.of());
    }

    static void remember(Context c, String ssid) {
        SharedPreferences prefs = c.getSharedPreferences("cfg", MODE_PRIVATE);
        Set<String> known = new HashSet<>(prefs.getStringSet("known", Set.of()));
        if (ssid != null && !ssid.isEmpty() && known.add(ssid)) {
            prefs.edit().putStringSet("known", known).apply();
        }
    }

    /** Takes saved network names from sync-wifi.py; only adb may send them (DUMP permission). */
    public static class Import extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (i.getBooleanExtra("clear", false)) {
                c.getSharedPreferences("cfg", MODE_PRIVATE).edit().remove("known").apply();
            }
            remember(c, i.getStringExtra("ssid"));
        }
    }

    /** Restarts the watcher after reboot or app update. */
    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (!home(c).isEmpty()) c.startForegroundService(new Intent(c, WatchService.class));
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Stan", NotificationManager.IMPORTANCE_MIN));
        wakeLock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tsauto:debounce");
        wakeLock.setReferenceCounted(false);
        cm = getSystemService(ConnectivityManager.class);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, notification("Sprawdzam Wi-Fi..."),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        // Re-register so that changed settings/permissions give fresh SSID data.
        unregister();
        callback = new ConnectivityManager.NetworkCallback(
                ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
                String ssid = "";
                if (caps.getTransportInfo() instanceof WifiInfo) {
                    ssid = clean(((WifiInfo) caps.getTransportInfo()).getSSID());
                }
                remember(WatchService.this, ssid);
                if (!ssid.equals(wifi.put(n, ssid))) schedule();
            }
            @Override public void onLost(Network n) {
                wifi.remove(n);
                schedule();
            }
        };
        cm.registerNetworkCallback(new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), callback, handler);
        schedule(); // no callback at all arrives when there is no Wi-Fi
        return START_STICKY;
    }

    static String clean(String ssid) {
        if (ssid == null || ssid.equals("<unknown ssid>")) return "";
        if (ssid.length() > 1 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
            return ssid.substring(1, ssid.length() - 1);
        }
        return ssid;
    }

    private void schedule() {
        wakeLock.acquire(DEBOUNCE_MS + 2000);
        handler.removeCallbacks(evaluate);
        handler.postDelayed(evaluate, DEBOUNCE_MS);
    }

    private void evaluate() {
        Set<String> home = home(this);
        if (home.isEmpty()) {
            stopSelf();
            return;
        }
        long until = getSharedPreferences("cfg", MODE_PRIVATE).getLong("pauseUntil", 0);
        if (until > System.currentTimeMillis()) {
            atHome = null; // act again once the pause is over
            wakeAt(until);
            show("Pauza do " + DateFormat.getTimeFormat(this).format(until));
            return;
        }
        boolean nowHome = false;
        String name = null;
        for (String ssid : wifi.values()) {
            name = ssid;
            if (home.contains(ssid)) { nowHome = true; break; }
        }
        String where = name == null ? "brak Wi-Fi"
                : name.isEmpty() ? "nie mogę odczytać nazwy sieci (włącz lokalizację)" : name;
        if (atHome == null || atHome != nowHome) {
            atHome = nowHome;
            // Unknown network counts as "away": better VPN on than off.
            String action = nowHome ? "DISCONNECT_VPN" : "CONNECT_VPN";
            sendBroadcast(new Intent("com.tailscale.ipn." + action)
                    .setClassName("com.tailscale.ipn", "com.tailscale.ipn.IPNReceiver")
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES));
            Log.i(TAG, action + " (" + where + ")");
        }
        show((nowHome ? "W domu · Tailscale wyłączony" : "Poza domem · Tailscale włączony")
                + "\n" + where);
    }

    private void show(String text) {
        getSharedPreferences("cfg", MODE_PRIVATE).edit().putString("status", text).apply();
        update(text);
    }

    /** An alarm, because Handler delays stand still while the phone sleeps. */
    private void wakeAt(long time) {
        AlarmManager alarms = getSystemService(AlarmManager.class);
        PendingIntent wake = PendingIntent.getForegroundService(this, 0,
                new Intent(this, WatchService.class), PendingIntent.FLAG_IMMUTABLE);
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, wake);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, wake);
        }
    }

    private Notification notification(String text) {
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle("Tailscale Auto")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build();
    }

    private void update(String text) {
        getSystemService(NotificationManager.class).notify(1, notification(text));
    }

    private void unregister() {
        handler.removeCallbacks(evaluate);
        if (callback != null) cm.unregisterNetworkCallback(callback);
        callback = null;
        wifi.clear();
    }

    @Override public void onDestroy() {
        unregister();
        super.onDestroy();
    }
}
