package local.tsauto;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Main screen: tick the Wi-Fi networks on which Tailscale should be off. None ticked = app idle.
 *  Look and settings layout follow DESIGN.md (shared style guide, version 2.3). */
public class MainActivity extends Activity {
    private static final String FINE = "android.permission.ACCESS_FINE_LOCATION";
    private static final String BACKGROUND = "android.permission.ACCESS_BACKGROUND_LOCATION";
    private static final int SAVE = 10, RESTORE = 11;
    private static final float[] SCALES = {0.9f, 1f, 1.15f, 1.3f};
    /** key|name|light accent|light soft|dark accent|dark soft|dark on-accent (DESIGN.md, chapter 2). */
    private static final String[] ACCENTS = {
        "green|Zielony|2F7040|D8ECD6|A4DC9F|24402C|10240F", "emerald|Szmaragdowy|00743C|C6EFD0|00FC89|044A25|011C0A",
        "teal|Morski|037266|B7F1E6|07FAE1|014840|001B17", "cyan|Turkusowy|02707E|B5EFF9|0FE3FE|01464F|001A1E",
        "azure|Błękitny|056B9F|CAE8FE|29B2FF|014263|001829", "blue|Niebieski|0056EF|D5E4FE|77A6FE|223B6C|09152C",
        "indigo|Indygo|520BFF|DDE1FE|959DFE|34366B|12132C", "violet|Fioletowy|8500FD|E5DDFF|B393FE|423166|18102A",
        "purple|Purpurowy|A303D6|F1D8FF|D680FF|4E2D5E|1E0E26", "magenta|Fuksja|B300A4|FCD5F4|FF69EB|582951|230C20",
        "pink|Różowy|C10174|FED6E5|FF73B3|602640|270B18", "crimson|Malinowy|C7054A|FFD8DB|FF778D|632530|280B10",
        "red|Czerwony|CB0015|FED9D4|FF7C70|642722|290B09", "orange|Pomarańczowy|A64701|FEDAC9|FF8139|622B0A|280D02",
        "amber|Bursztynowy|8C5A03|FCDDB8|FEA702|553502|221200", "yellow|Żółty|716400|ECE5B7|F6DA00|463D01|1B1600",
        "lime|Limonkowy|4F7002|D8EBC0|B0F302|304503|101A01", "graphite|Grafitowy|4A4F55|DFE2E6|D3D8DE|3A3F45|15181B"};

    private boolean dark, settings;
    private float scale = 1;
    private int back, card, ink, soft, line, tip, accent, wash, onAccent; // palette: ground, tile, text, secondary text, line, field, accent, accent soft, on accent
    private FrameLayout root;
    private ScrollView scroll;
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
        render(false);
        prefs().registerOnSharedPreferenceChangeListener(listener);
    }

    @Override protected void onPause() {
        super.onPause();
        prefs().unregisterOnSharedPreferenceChangeListener(listener);
    }

    @Override public void onBackPressed() {
        if (settings) { settings = false; render(false); } else super.onBackPressed();
    }

    // ---- palette ----

    private static int argb(String hex) { return (int) (0xFF000000L | Long.parseLong(hex, 16)); }

    private String[] accentRow(String key) {
        for (String row : ACCENTS) if (row.startsWith(key + "|")) return row.split("\\|");
        return ACCENTS[0].split("\\|"); // unknown key = green
    }

    private void theme() {
        SharedPreferences p = prefs();
        int theme = p.getInt("theme", 0); // 0 as phone, 1 light, 2 dark
        dark = theme == 2 || theme == 0 && (getResources().getConfiguration().uiMode & 0x30) == 0x20;
        back = dark ? 0xFF000000 : 0xFFF2F6F0;
        card = dark ? 0xFF121A14 : 0xFFFFFFFF;
        ink = dark ? 0xFFE9EFE8 : 0xFF18211B;
        soft = dark ? 0xFF9EADA1 : 0xFF58655C;
        line = dark ? 0xFF29332B : 0xFFE1E8DF;
        tip = dark ? 0xFF1B241D : 0xFFEBEEE4;
        String[] a = accentRow(p.getString("accent", "green"));
        accent = argb(a[dark ? 4 : 2]);
        wash = argb(a[dark ? 5 : 3]);
        onAccent = dark ? argb(a[6]) : 0xFFFFFFFF;
        scale = SCALES[p.getInt("textScale", 1)];
    }

    // ---- screens ----

    /** Builds the current screen; [keep] = same screen as before, so the scroll position stays. */
    private void render(boolean keep) {
        theme();
        int y = keep && scroll != null ? scroll.getScrollY() : 0;
        LinearLayout page = column();
        page.setPadding(dp(16), dp(8), dp(16), dp(24));
        hero = null;
        if (settings) settingsPage(page); else mainPage(page);
        scroll = new ScrollView(this);
        scroll.addView(page);
        root = new FrameLayout(this);
        root.setBackgroundColor(back);
        root.setFitsSystemWindows(true);
        root.addView(scroll);
        setContentView(root);
        scroll.post(() -> scroll.scrollTo(0, y));
        getWindow().getDecorView().setBackgroundColor(back);
        getWindow().setNavigationBarContrastEnforced(false); // no grey strip under the buttons
        getWindow().setNavigationBarColor(back);
        getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : 24, 24);
        if (!prefs().getStringSet("home", Set.of()).isEmpty()) startForegroundService(new Intent(this, WatchService.class));
    }

    private void mainPage(LinearLayout page) {
        SharedPreferences prefs = prefs();
        bar(page, "Tailscale Auto", false);

        hero = column();
        hero.setPadding(dp(16), dp(16), dp(16), dp(16));
        hero.setBackground(box(card, 20, 0));
        page.addView(hero, margins(8, 0));
        icon = new ImageView(this);
        icon.setPadding(dp(14), dp(14), dp(14), dp(14));
        hero.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        title = text(hero, "", 20, 600, ink);
        title.setPadding(0, dp(16), 0, 0);
        detail = text(hero, "", 14, 400, soft);
        showStatus();

        boolean paused = prefs.getLong("pauseUntil", 0) > System.currentTimeMillis();
        TextView pause = button(paused ? "Wznów automatykę" : "Pauza na godzinę", paused);
        page.addView(pause, margins(8, 0));
        pause.setOnClickListener(v -> {
            prefs.edit().putLong("pauseUntil", paused ? 0 : System.currentTimeMillis() + 3_600_000).apply();
            render(true);
        });

        section(page, "Wi-Fi bez Tailscale");
        Set<String> home = new HashSet<>(prefs.getStringSet("home", Set.of()));
        List<String> all = networks(home);
        if (all.isEmpty()) {
            LinearLayout empty = column();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, dp(24), 0, 0);
            empty.addView(glyph(R.drawable.wifi, accent), new LinearLayout.LayoutParams(dp(56), dp(56)));
            TextView hint = text(empty, "Połącz się z Wi-Fi, a sieć pojawi się tutaj", 16, 400, soft);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, dp(8), 0, 0);
            page.addView(empty);
        } else if (all.size() <= 6) {
            for (String ssid : all) page.addView(networkTile(ssid, home), margins(0, 8));
        } else { // more than six tiles: the list goes behind one tile
            LinearLayout list = tile("Sieci bez Tailscale", home.size() + " z " + all.size(), R.drawable.next);
            list.setOnClickListener(v -> networkSheet(home));
            page.addView(list, margins(0, 8));
        }
    }

    private void settingsPage(LinearLayout page) {
        SharedPreferences p = prefs();
        bar(page, "Ustawienia", true);

        section(page, "Wygląd");
        String[] names = {"Jak w telefonie", "Jasny", "Ciemny"};
        int[] icons = {R.drawable.phone, R.drawable.sun, R.drawable.moon};
        LinearLayout themes = row(page);
        for (int i = 0; i < 3; i++) {
            int chosen = i;
            chip(themes, i, 3, null, icons[i], names[i], i == p.getInt("theme", 0),
                    () -> { p.edit().putInt("theme", chosen).apply(); render(true); });
        }

        section(page, "Kolor akcentu");
        String current = accentRow(p.getString("accent", "green"))[0];
        for (int i = 0; i < ACCENTS.length; i += 6) {
            LinearLayout swatches = row(page);
            for (int j = i; j < i + 6; j++) swatches.addView(swatch(ACCENTS[j].split("\\|"), current), new LinearLayout.LayoutParams(0, dp(52), 1));
        }

        section(page, "Wielkość tekstu");
        String[] sizes = {"Mała", "Zwykła", "Duża", "Bardzo duża"};
        LinearLayout scales = row(page);
        for (int i = 0; i < 4; i++) {
            int chosen = i;
            chip(scales, i, 4, "A", 0, sizes[i], i == p.getInt("textScale", 1), 13 + 2 * i,
                    () -> { p.edit().putInt("textScale", chosen).apply(); render(true); });
        }

        section(page, "Kopia zapasowa");
        TextView about = text(page, "W kopii są sieci bez Tailscale, motyw, kolor akcentu i wielkość tekstu. Plik zapisujesz tam, gdzie wskażesz.", 14, 400, soft);
        about.setPadding(0, 0, 0, dp(8));
        LinearLayout backup = row(page);
        chip(backup, 0, 2, "Zapisz", R.drawable.save, "Zapisz", false, 15, () -> startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, "tailscale-auto.json"), SAVE));
        chip(backup, 1, 2, "Wczytaj", R.drawable.restore, "Wczytaj", false, 15, () -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), RESTORE));

        section(page, "O aplikacji");
        String version;
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { version = ""; }
        LinearLayout info = tile("Tailscale Auto " + version, "Otwarte źródła (MIT), ikony Tabler Icons. Dotknij, by otworzyć stronę.", 0);
        info.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/notoco/tailscale-auto"))));
        page.addView(info, margins(0, 0));
    }

    /** Title row; the main screen has the gear on the far right, a sub-screen the back arrow on the left. */
    private void bar(LinearLayout page, String name, boolean sub) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        if (sub) bar.addView(barIcon(R.drawable.back, "Wstecz", () -> { settings = false; render(false); }));
        TextView t = text(null, name, 28, 700, ink);
        t.setPadding(sub ? 0 : dp(4), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (!sub) bar.addView(barIcon(R.drawable.gear, "Ustawienia", () -> { settings = true; render(false); }));
        page.addView(bar, new LinearLayout.LayoutParams(-1, dp(56)));
    }

    private ImageView barIcon(int res, String description, Runnable click) {
        ImageView v = glyph(res, ink);
        v.setPadding(dp(12), dp(12), dp(12), dp(12));
        v.setContentDescription(description);
        v.setOnClickListener(x -> click.run());
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return v;
    }

    private void section(LinearLayout page, String name) {
        TextView t = text(page, name, 18, 600, ink);
        t.setPadding(dp(4), dp(28), 0, dp(8));
    }

    // ---- networks ----

    /** Remembered networks only (Android does not let apps read the saved list itself); ticked first. */
    private List<String> networks(Set<String> home) {
        Set<String> all = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        all.addAll(prefs().getStringSet("known", Set.of()));
        all.addAll(home);
        List<String> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparing(ssid -> !home.contains(ssid)));
        return sorted;
    }

    private LinearLayout networkTile(String ssid, Set<String> home) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setMinimumHeight(dp(56));
        tile.setBackground(box(card, 20, 0));
        tile.setPadding(dp(16), dp(10), dp(16), dp(10));
        ImageView check = new ImageView(this);
        tick(check, home.contains(ssid));
        tile.addView(check, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView name = text(null, ssid, 16, 400, ink);
        name.setPadding(dp(14), 0, 0, 0);
        tile.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        tile.setOnClickListener(v -> {
            boolean on = home.add(ssid);
            if (!on) home.remove(ssid);
            prefs().edit().putStringSet("home", new HashSet<>(home)).apply();
            tick(check, on);
            showStatus();
            startForegroundService(new Intent(this, WatchService.class));
        });
        return tile;
    }

    /** Bottom sheet with every network, for the case of more than six. */
    private void networkSheet(Set<String> home) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body = column();
        body.setPadding(dp(16), dp(24), dp(16), dp(24));
        GradientDrawable top = box(back, 0, 0);
        top.setCornerRadii(new float[]{dp(28), dp(28), dp(28), dp(28), 0, 0, 0, 0});
        body.setBackground(top);
        TextView t = text(body, "Sieci bez Tailscale", 20, 600, ink);
        t.setPadding(dp(4), 0, 0, dp(12));
        for (String ssid : networks(home)) body.addView(networkTile(ssid, home), margins(0, 8));
        ScrollView sheet = new ScrollView(this);
        sheet.addView(body);
        d.setContentView(sheet);
        Window w = d.getWindow();
        w.setLayout(-1, -2);
        w.setGravity(Gravity.BOTTOM);
        w.setBackgroundDrawable(new ColorDrawable(0));
        d.setOnDismissListener(x -> render(true));
        d.show();
    }

    /** Turns the service's status line ("Place · VPN state\nnetwork") into the card. */
    private void showStatus() {
        if (hero == null) return;
        boolean empty = prefs().getStringSet("home", Set.of()).isEmpty();
        String s = empty ? "Wybierz sieć\nZaznacz domowe Wi-Fi poniżej"
                : prefs().getString("status", "Sprawdzam...");
        String[] lines = s.split("\n", 2);
        String[] head = lines[0].split(" · ", 2);
        title.setText(head[0]);
        detail.setText(head.length > 1 ? head[1] + (lines.length > 1 ? "  ·  " + lines[1] : "")
                : lines.length > 1 ? lines[1] : "Tailscale bez zmian");
        boolean paused = s.startsWith("Pauza"), atHome = s.startsWith("W domu");
        // The accent goes to the icon: Tailscale on (away) is the strong disc, off at home the calm one.
        int disc, glyph;
        if (paused || empty) { disc = tip; glyph = soft; }
        else if (atHome) { disc = wash; glyph = accent; }
        else { disc = accent; glyph = onAccent; }
        icon.setImageResource(paused ? R.drawable.pause : empty ? R.drawable.wifi : atHome ? R.drawable.home : R.drawable.shield);
        icon.setImageTintList(ColorStateList.valueOf(glyph));
        icon.setBackground(box(disc, 28, 0));
    }

    // ---- backup ----

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        SharedPreferences p = prefs();
        try {
            if (code == SAVE) {
                JSONObject o = new JSONObject();
                o.put("theme", p.getInt("theme", 0)).put("accent", p.getString("accent", "green"))
                        .put("textScale", p.getInt("textScale", 1))
                        .put("home", new JSONArray(p.getStringSet("home", Set.of())))
                        .put("known", new JSONArray(p.getStringSet("known", Set.of())));
                try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    out.write(o.toString().getBytes("UTF-8"));
                }
                snack("Zapisano");
            } else if (code == RESTORE) {
                JSONObject o;
                try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
                    o = new JSONObject(new String(in.readAllBytes(), "UTF-8"));
                }
                SharedPreferences.Editor e = p.edit(); // fields missing in an old file stay as they are
                if (o.has("theme")) e.putInt("theme", Math.max(0, Math.min(2, o.getInt("theme"))));
                if (o.has("accent")) e.putString("accent", o.getString("accent"));
                if (o.has("textScale")) e.putInt("textScale", Math.max(0, Math.min(3, o.getInt("textScale"))));
                if (o.has("home")) e.putStringSet("home", strings(o.getJSONArray("home")));
                if (o.has("known")) e.putStringSet("known", strings(o.getJSONArray("known")));
                e.apply();
                render(true);
                snack("Wczytano");
            }
        } catch (Exception e) {
            snack("Nie udało się odczytać pliku");
        }
    }

    private Set<String> strings(JSONArray a) throws Exception {
        Set<String> set = new HashSet<>();
        for (int i = 0; i < a.length(); i++) set.add(a.getString(i));
        return set;
    }

    /** Pill at the bottom with inverted colours (DESIGN.md: not a system Toast). */
    private void snack(String s) {
        TextView v = text(null, s, 16, 400, back);
        v.setBackground(box(ink, 28, 0));
        v.setPadding(dp(20), dp(12), dp(20), dp(12));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(24);
        root.addView(v, lp);
        v.postDelayed(() -> root.removeView(v), 2500);
    }

    // ---- building blocks ----

    private SharedPreferences prefs() { return getSharedPreferences("cfg", MODE_PRIVATE); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private LinearLayout row(LinearLayout page) {
        LinearLayout v = new LinearLayout(this);
        page.addView(v, new LinearLayout.LayoutParams(-1, -2));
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

    /** Text in the sizes of the style guide; [sp] and [weight] come from its table, scaled by the text-size setting. */
    private TextView text(LinearLayout parent, String s, int sp, int weight, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale);
        v.setTextColor(color);
        v.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        v.setLineSpacing(0, sp >= 18 ? 1.25f : 1.5f);
        if (parent != null) parent.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    /** Main button: filled with the accent; secondary: soft background with accent text. Always a pill, 48 dp. */
    private TextView button(String s, boolean primary) {
        TextView v = text(null, s, 16, 500, primary ? onAccent : accent);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48));
        v.setBackground(box(primary ? accent : wash, 28, 0));
        return v;
    }

    /** Tile with a title, a second line and an optional icon on the right. */
    private LinearLayout tile(String name, String value, int rightIcon) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setMinimumHeight(dp(56));
        tile.setBackground(box(card, 20, 0));
        tile.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout words = column();
        text(words, name, 16, 400, ink);
        text(words, value, 14, 400, soft);
        tile.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        if (rightIcon != 0) tile.addView(glyph(rightIcon, soft), new LinearLayout.LayoutParams(dp(24), dp(24)));
        return tile;
    }

    /** Chip in a row of [count]; [label] and [icon] are both optional, [description] is for the screen reader. */
    private void chip(LinearLayout row, int index, int count, String label, int icon, String description,
                      boolean on, Runnable click) {
        chip(row, index, count, label, icon, description, on, 15, click);
    }

    private void chip(LinearLayout row, int index, int count, String label, int icon, String description,
                      boolean on, int sp, Runnable click) {
        LinearLayout chip = new LinearLayout(this);
        chip.setGravity(Gravity.CENTER);
        chip.setMinimumHeight(dp(38));
        chip.setBackground(box(on ? wash : card, 14, 0));
        chip.setContentDescription(description);
        int color = on ? accent : ink;
        if (icon != 0) chip.addView(glyph(icon, color), new LinearLayout.LayoutParams(dp(20), dp(20)));
        if (label != null) {
            TextView t = text(null, label, sp, on ? 500 : 400, color);
            t.setPadding(icon != 0 ? dp(8) : 0, 0, 0, 0);
            chip.addView(t, new LinearLayout.LayoutParams(-2, -2));
        }
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));
        chip.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(index == 0 ? 0 : dp(7) / 2, dp(5), index == count - 1 ? 0 : dp(7) / 2, dp(5));
        row.addView(chip, lp);
    }

    /** Accent circle: 38 dp in a 52 dp touch area; the chosen one has a tick and a ring. */
    private FrameLayout swatch(String[] a, String current) {
        boolean on = a[0].equals(current);
        FrameLayout cell = new FrameLayout(this);
        cell.setContentDescription(a[1]);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(argb(a[dark ? 4 : 2]));
        View circle = new View(this);
        circle.setBackground(dot);
        cell.addView(circle, new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER));
        if (on) {
            GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ring.setStroke(dp(2), argb(a[dark ? 4 : 2]));
            View outline = new View(this);
            outline.setBackground(ring);
            cell.addView(outline, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER));
            cell.addView(glyph(R.drawable.check, dark ? argb(a[6]) : 0xFFFFFFFF), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        }
        cell.setOnClickListener(v -> { prefs().edit().putString("accent", a[0]).apply(); render(true); });
        return cell;
    }

    /** Check box: 22 dp square, radius 6; ticked = accent with a tick in the "on accent" colour. */
    private void tick(ImageView v, boolean on) {
        GradientDrawable shape = box(on ? accent : 0, 6, 0);
        if (!on) shape.setStroke(dp(2), soft);
        v.setBackground(shape);
        v.setPadding(dp(2), dp(2), dp(2), dp(2));
        v.setImageTintList(ColorStateList.valueOf(onAccent));
        v.setImageResource(on ? R.drawable.check : 0);
    }

    private ImageView glyph(int res, int color) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        return v;
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { render(true); }
}
