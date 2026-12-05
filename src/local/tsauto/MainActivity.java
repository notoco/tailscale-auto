package local.tsauto;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.Window;
import android.provider.Settings;
import android.widget.*;
import java.util.*;

/** One screen: tick the Wi-Fi networks on which Tailscale should be off. None ticked = app idle. */
public class MainActivity extends Activity {
    private static final String FINE = "android.permission.ACCESS_FINE_LOCATION";
    private static final String BACKGROUND = "android.permission.ACCESS_BACKGROUND_LOCATION";

    private LinearLayout hero;
    private ImageView icon;
    private TextView title, detail;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (p, key) -> {
        if ("status".equals(key)) showStatus();
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        // Android insists on asking for background location separately, after the foreground one.
        if (checkSelfPermission(FINE) != 0) {
            requestPermissions(new String[]{FINE, "android.permission.ACCESS_COARSE_LOCATION",
                    "android.permission.POST_NOTIFICATIONS"}, 1);
        } else if (checkSelfPermission(BACKGROUND) != 0) {
            requestPermissions(new String[]{BACKGROUND}, 2);
        }
        show();
        prefs().registerOnSharedPreferenceChangeListener(listener);
    }

    @Override protected void onPause() {
        super.onPause();
        prefs().unregisterOnSharedPreferenceChangeListener(listener);
    }

    private void show() {
        SharedPreferences prefs = prefs();
        Set<String> home = new HashSet<>(prefs.getStringSet("home", Set.of()));
        // Remembered networks only (Android does not let apps read the saved list itself).
        Set<String> all = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        all.addAll(prefs.getStringSet("known", Set.of()));
        all.addAll(home);
        boolean dark = (getResources().getConfiguration().uiMode & 0x30) == 0x20;
        int back = dark ? 0xFF0E1116 : 0xFFF3F5F9;
        int card = dark ? 0xFF1A1F27 : 0xFFFFFFFF;
        int text = dark ? 0xFFECEFF4 : 0xFF161A20;
        int muted = dark ? 0xFF8B94A3 : 0xFF697282;

        LinearLayout page = column();
        page.setPadding(dp(20), dp(28), dp(20), dp(28));
        label(page, "Tailscale Auto", 15, muted).setPadding(dp(4), 0, 0, dp(14));

        hero = column();
        hero.setPadding(dp(24), dp(24), dp(24), dp(24));
        page.addView(hero);
        icon = new ImageView(this);
        icon.setPadding(dp(14), dp(14), dp(14), dp(14));
        icon.setBackground(box(0x33FFFFFF, 32));
        hero.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        title = label(hero, "", 30, Color.WHITE);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(0, dp(20), 0, dp(4));
        detail = label(hero, "", 15, 0xDDFFFFFF);
        showStatus();

        boolean paused = prefs.getLong("pauseUntil", 0) > System.currentTimeMillis();
        TextView pause = label(page, paused ? "Wznów automatykę" : "Pauza na godzinę", 16, text);
        pause.setGravity(Gravity.CENTER);
        pause.setPadding(0, dp(16), 0, dp(16));
        pause.setBackground(box(card, 28));
        ((LinearLayout.LayoutParams) pause.getLayoutParams()).topMargin = dp(12);
        pause.setOnClickListener(v -> {
            prefs.edit().putLong("pauseUntil", paused ? 0 : System.currentTimeMillis() + 3_600_000).apply();
            show();
        });

        label(page, "WI-FI BEZ TAILSCALE", 12, muted).setPadding(dp(4), dp(28), 0, dp(10));
        LinearLayout group = column();
        group.setBackground(box(card, 24));
        group.setPadding(dp(20), dp(6), dp(16), dp(6));
        page.addView(group);
        // Selected networks first.
        List<String> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparing(ssid -> !home.contains(ssid)));
        for (String ssid : sorted) {
            Switch row = new Switch(this);
            row.setText(ssid);
            row.setTextSize(16);
            row.setTextColor(text);
            row.setMinHeight(dp(60));
            row.setThumbTintList(null);
            row.setTrackTintList(null);
            GradientDrawable thumb = box(Color.WHITE, 12);
            thumb.setSize(dp(24), dp(24));
            row.setThumbDrawable(new InsetDrawable(thumb, dp(3)));
            GradientDrawable track = box(0, 15);
            track.setSize(dp(52), dp(30));
            track.setColor(new ColorStateList(
                    new int[][]{{android.R.attr.state_checked}, {}},
                    new int[]{0xFF3B6EF5, dark ? 0xFF3A424F : 0xFFCBD1DC}));
            row.setTrackDrawable(track);
            row.setSwitchMinWidth(dp(52));
            row.setBackground(null);
            row.setChecked(home.contains(ssid));
            row.setOnCheckedChangeListener((v, checked) -> {
                if (checked) home.add(ssid); else home.remove(ssid);
                prefs.edit().putStringSet("home", new HashSet<>(home)).apply();
                showStatus();
                startForegroundService(new Intent(this, WatchService.class));
            });
            group.addView(row);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(back);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        setContentView(scroll);
        getWindow().getDecorView().setBackgroundColor(back);
        getWindow().setNavigationBarContrastEnforced(false); // no grey strip under the buttons
        getWindow().setNavigationBarColor(back);
        getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : 24, 24);
        if (!home.isEmpty()) startForegroundService(new Intent(this, WatchService.class));
    }

    /** Turns the service's status line ("Place · VPN state\nnetwork") into the coloured card. */
    private void showStatus() {
        boolean empty = prefs().getStringSet("home", Set.of()).isEmpty();
        String s = empty ? "Wybierz sieć\nZaznacz domowe Wi-Fi poniżej"
                : prefs().getString("status", "Sprawdzam...");
        String[] lines = s.split("\n", 2);
        String[] head = lines[0].split(" · ", 2);
        title.setText(head[0]);
        detail.setText(head.length > 1 ? head[1] + (lines.length > 1 ? "  ·  " + lines[1] : "")
                : lines.length > 1 ? lines[1] : "Tailscale bez zmian");
        boolean paused = s.startsWith("Pauza"), atHome = s.startsWith("W domu");
        icon.setImageResource(paused ? R.drawable.pause : atHome ? R.drawable.home : R.drawable.shield);
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                paused || empty ? new int[]{0xFF6B7280, 0xFF414855}
                        : atHome ? new int[]{0xFF12A878, 0xFF0B6E73}
                        : new int[]{0xFF4F7CFF, 0xFF6A3FD0});
        shape.setCornerRadius(dp(32));
        hero.setBackground(shape);
    }

    private SharedPreferences prefs() { return getSharedPreferences("cfg", MODE_PRIVATE); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView label(LinearLayout parent, String s, int size, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        parent.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { show(); }
}
