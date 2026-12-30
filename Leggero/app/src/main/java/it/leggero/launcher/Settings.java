package it.leggero.launcher;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/* App Impostazioni: titolo grande, ricerca, gruppi a schede, stile ispirato a ColorOS. */
public class Settings extends Activity {
    private SharedPreferences p;
    private LinearLayout content, card;
    private String query = "";
    private boolean dark;

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("prefs", 0);
        build();
    }

    private void build() {
        int mode = p.getInt("theme", 0);
        dark = mode == 2 || mode == 0 && (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int bg = dark ? Color.BLACK : 0xFFF0F1F4;
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14), dp(36), dp(14), dp(24));
        TextView title = text("Impostazioni", 32, fg());
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(8), 0, 0, dp(16));
        page.addView(title);

        EditText search = new EditText(this);
        search.setHint("Cerca");
        search.setSingleLine();
        search.setTextColor(fg());
        search.setHintTextColor(0xFF8E8E93);
        search.setBackground(round(cardColor(), 24));
        search.setPadding(dp(18), dp(12), dp(18), dp(12));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {
                query = s.toString().trim().toLowerCase();
                rows();
            }
            public void afterTextChanged(Editable e) {}
        });
        page.addView(search);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        page.addView(content);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        setContentView(scroll);
        query = "";
        rows();
    }

    private void rows() {
        content.removeAllViews();
        group();
        system("Wi-Fi", 0xFF0A84FF, android.provider.Settings.ACTION_WIFI_SETTINGS);
        system("Bluetooth", 0xFF0A84FF, android.provider.Settings.ACTION_BLUETOOTH_SETTINGS);
        system("Rete mobile", 0xFF30B858, android.provider.Settings.ACTION_WIRELESS_SETTINGS);
        group();
        choice("Tema delle Impostazioni", 0xFF5E5CE6, "theme", 0,
                new String[]{"Sistema", "Chiaro", "Scuro"}, new int[]{0, 1, 2});
        choice("Colonne della Home", 0xFFFF9F0A, "columns", 4,
                new String[]{"3", "4", "5"}, new int[]{3, 4, 5});
        choice("Dimensione icone", 0xFFFF9F0A, "icon", 52,
                new String[]{"Piccole", "Medie", "Grandi"}, new int[]{44, 52, 56});
        toggle("Nomi delle app", 0xFFFF9F0A, "labels", true);
        toggle("Animazioni", 0xFF30B858, "anim",
                !((ActivityManager) getSystemService(ACTIVITY_SERVICE)).isLowRamDevice());
        row("Launcher predefinito", "", 0xFF5E5CE6,
                () -> open(android.provider.Settings.ACTION_HOME_SETTINGS));
        group();
        system("Schermo e luminosità", 0xFFFF9F0A, android.provider.Settings.ACTION_DISPLAY_SETTINGS);
        system("Suoni e vibrazione", 0xFFFF375F, android.provider.Settings.ACTION_SOUND_SETTINGS);
        system("Batteria", 0xFF30B858, android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS);
        system("Archiviazione", 0xFF8E8E93, android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
        system("App", 0xFF0A84FF, android.provider.Settings.ACTION_APPLICATION_SETTINGS);
        system("Sicurezza", 0xFF30B858, android.provider.Settings.ACTION_SECURITY_SETTINGS);
        system("Informazioni sul dispositivo", 0xFF8E8E93, android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS);
    }

    private void group() { card = null; }

    private void system(String name, int color, String action) { row(name, "", color, () -> open(action)); }

    private void open(String action) {
        try { startActivity(new Intent(action)); }
        catch (Exception e) { Toast.makeText(this, "Non disponibile su questo telefono", Toast.LENGTH_SHORT).show(); }
    }

    private void toggle(String name, int color, String key, boolean def) {
        boolean on = p.getBoolean(key, def);
        row(name, on ? "Sì" : "No", color, () -> { p.edit().putBoolean(key, !on).apply(); rows(); });
    }

    private void choice(String name, int color, String key, int def, String[] labels, int[] values) {
        int now = 0, v = p.getInt(key, def);
        for (int i = 0; i < values.length; i++) if (values[i] == v) now = i;
        int selected = now;
        row(name, labels[now], color, () -> new AlertDialog.Builder(this).setTitle(name)
                .setSingleChoiceItems(labels, selected, (d, i) -> {
                    p.edit().putInt(key, values[i]).apply();
                    d.dismiss();
                    if (key.equals("theme")) build(); else rows();
                }).show());
    }

    private void row(String name, String value, int color, Runnable action) {
        if (!name.toLowerCase().contains(query)) return;
        if (card == null) {
            card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(round(cardColor(), 22));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
            l.topMargin = dp(12);
            content.addView(card, l);
        }
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(56));
        r.setPadding(dp(16), dp(8), dp(16), dp(8));
        View dot = new View(this);
        dot.setBackground(round(color, 14));
        r.addView(dot, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView n = text(name, 16, fg());
        n.setPadding(dp(14), 0, dp(8), 0);
        r.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(text(value + "  ›", 14, 0xFF8E8E93));
        r.setOnClickListener(v -> action.run());
        card.addView(r);
    }

    private int fg() { return dark ? Color.WHITE : 0xFF111113; }
    private int cardColor() { return dark ? 0xFF1C1C1E : Color.WHITE; }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
}
