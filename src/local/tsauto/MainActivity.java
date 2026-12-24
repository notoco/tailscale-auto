package local.tsauto;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.Window;
import android.widget.*;
import java.util.*;

/** One screen: tick the Wi-Fi networks on which Tailscale should be off. None ticked = app idle.
 *  Look: see DESIGN.md (green palette, AMOLED black, rounded tiles, Tabler icons). */
public class MainActivity extends Activity {
    private static final String FINE = "android.permission.ACCESS_FINE_LOCATION";
    private static final String BACKGROUND = "android.permission.ACCESS_BACKGROUND_LOCATION";

    private boolean dark;
    private int back, card, ink, soft, line, accent, onAccent, container; // palette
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

        int theme = prefs.getInt("theme", 0); // 0 system, 1 light, 2 dark
        dark = theme == 2 || theme == 0 && (getResources().getConfiguration().uiMode & 0x30) == 0x20;
        back = dark ? 0xFF000000 : 0xFFF2F6F0;
        card = dark ? 0xFF121A14 : 0xFFFFFFFF;
        ink = dark ? 0xFFE9EFE8 : 0xFF18211B;
        soft = dark ? 0xFF9EADA1 : 0xFF58655C;
        line = dark ? 0xFF29332B : 0xFFE1E8DF;
        accent = dark ? 0xFFA4DC9F : 0xFF2F7040;
        onAccent = dark ? 0xFF10240F : 0xFFFFFFFF;
        container = dark ? 0xFF24402C : 0xFFD8ECD6;

        LinearLayout page = column();
        page.setPadding(dp(20), dp(28), dp(20), dp(28));
        TextView name = label(page, "Tailscale Auto", 28, ink);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(dp(4), 0, 0, dp(16));

        hero = column();
        hero.setPadding(dp(24), dp(24), dp(24), dp(24));
        page.addView(hero);
        icon = new ImageView(this);
        icon.setPadding(dp(14), dp(14), dp(14), dp(14));
        hero.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        title = label(hero, "", 28, ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(20), 0, dp(4));
        detail = label(hero, "", 15, soft);
        detail.setLineSpacing(0, 1.5f);
        showStatus();

        boolean paused = prefs.getLong("pauseUntil", 0) > System.currentTimeMillis();
        TextView pause = pill(paused ? "Wznów automatykę" : "Pauza na godzinę", paused ? accent : container,
                paused ? onAccent : accent, 28, 0);
        pause.setTypeface(Typeface.DEFAULT_BOLD);
        pause.setPadding(0, dp(16), 0, dp(16));
        page.addView(pause, margins(12, 0));
        pause.setOnClickListener(v -> {
            prefs.edit().putLong("pauseUntil", paused ? 0 : System.currentTimeMillis() + 3_600_000).apply();
            show();
        });

        label(page, "WI-FI BEZ TAILSCALE", 12, soft).setPadding(dp(4), dp(28), 0, dp(10));
        // Selected networks first; every network is its own tile.
        List<String> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparing(ssid -> !home.contains(ssid)));
        for (String ssid : sorted) {
            LinearLayout tile = new LinearLayout(this);
            tile.setGravity(Gravity.CENTER_VERTICAL);
            tile.setBackground(box(card, 20, line));
            tile.setPadding(dp(16), dp(12), dp(14), dp(12));
            ImageView wifi = glyph(R.drawable.wifi, home.contains(ssid) ? accent : soft);
            tile.addView(wifi, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView text = label(null, ssid, 16, ink);
            text.setPadding(dp(14), 0, dp(8), 0);
            tile.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
            Switch toggle = new Switch(this);
            style(toggle);
            toggle.setChecked(home.contains(ssid));
            toggle.setOnCheckedChangeListener((v, checked) -> {
                if (checked) home.add(ssid); else home.remove(ssid);
                prefs.edit().putStringSet("home", new HashSet<>(home)).apply();
                wifi.setImageTintList(ColorStateList.valueOf(checked ? accent : soft));
                showStatus();
                startForegroundService(new Intent(this, WatchService.class));
            });
            tile.addView(toggle);
            tile.setOnClickListener(v -> toggle.toggle());
            page.addView(tile, margins(0, 8));
        }

        label(page, "MOTYW", 12, soft).setPadding(dp(4), dp(28), 0, dp(10));
        LinearLayout chips = new LinearLayout(this);
        String[] themes = {"System", "Jasny", "Ciemny"};
        for (int i = 0; i < themes.length; i++) {
            int chosen = i;
            TextView chip = i == theme ? pill(themes[i], container, accent, 14, 0) : pill(themes[i], card, soft, 14, line);
            chip.setPadding(0, dp(12), 0, dp(12));
            chip.setOnClickListener(v -> {
                prefs.edit().putInt("theme", chosen).apply();
                show();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(i == 0 ? 0 : dp(4), 0, i == 2 ? 0 : dp(4), 0);
            chips.addView(chip, lp);
        }
        page.addView(chips);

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

    /** Turns the service's status line ("Place · VPN state\nnetwork") into the card. */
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
        // Tailscale on (away) is the strong state, off at home the calm one, paused/idle neutral.
        int fill, fg, sub, disc, glyph;
        if (paused || empty) { fill = card; fg = ink; sub = soft; disc = line; glyph = soft; }
        else if (atHome) { fill = container; fg = ink; sub = soft; disc = accent; glyph = onAccent; }
        else { fill = accent; fg = onAccent; sub = onAccent & 0xFFFFFF | 0xCC000000; disc = onAccent & 0xFFFFFF | 0x33000000; glyph = onAccent; }
        icon.setImageResource(paused ? R.drawable.pause : empty ? R.drawable.wifi : atHome ? R.drawable.home : R.drawable.shield);
        icon.setImageTintList(ColorStateList.valueOf(glyph));
        icon.setBackground(box(disc, 28, 0));
        title.setTextColor(fg);
        detail.setTextColor(sub);
        hero.setBackground(box(fill, 28, fill == card ? line : 0));
    }

    private SharedPreferences prefs() { return getSharedPreferences("cfg", MODE_PRIVATE); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    /** Rounded rectangle; stroke 0 = no outline. */
    private GradientDrawable box(int color, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private LinearLayout.LayoutParams margins(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(top), 0, dp(bottom));
        return lp;
    }

    private TextView label(LinearLayout parent, String s, int size, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        if (parent != null) parent.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    private TextView pill(String s, int fill, int color, int radius, int stroke) {
        TextView v = label(null, s, 15, color);
        v.setGravity(Gravity.CENTER);
        v.setBackground(box(fill, radius, stroke));
        return v;
    }

    private ImageView glyph(int res, int color) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        return v;
    }

    private void style(Switch s) {
        int[][] checked = {{android.R.attr.state_checked}, {}};
        GradientDrawable thumb = box(0, 12, 0);
        thumb.setSize(dp(24), dp(24));
        thumb.setColor(new ColorStateList(checked, new int[]{onAccent, soft}));
        GradientDrawable track = box(0, 15, 0);
        track.setSize(dp(52), dp(30));
        track.setColor(new ColorStateList(checked, new int[]{accent, line}));
        s.setThumbTintList(null);
        s.setTrackTintList(null);
        s.setThumbDrawable(new InsetDrawable(thumb, dp(3)));
        s.setTrackDrawable(track);
        s.setSwitchMinWidth(dp(52));
        s.setBackground(null);
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { show(); }
}
