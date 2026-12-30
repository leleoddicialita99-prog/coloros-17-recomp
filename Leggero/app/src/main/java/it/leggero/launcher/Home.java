package it.leggero.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Home extends Activity {
    static class App { String id, label; Drawable icon; }

    private final Map<String, App> apps = new LinkedHashMap<>();
    private SharedPreferences p;
    private Board home;
    private GridView all;
    private LinearLayout dock, drawer;
    private EditText search;
    private float downY, downX;
    private int page;
    private View resizing;
    private String resizingKey;
    private TextView handle;
    private boolean loading, dirty;

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) { load(); }
    };

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("prefs", 0);
        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);

        LinearLayout main = column();
        home = new Board(this);
        main.addView(home, new LinearLayout.LayoutParams(-1, 0, 1));
        handle = new TextView(this);
        handle.setTextColor(Color.WHITE);
        handle.setShadowLayer(4, 0, 1, Color.BLACK);
        handle.setGravity(Gravity.CENTER);
        handle.setPadding(0, dp(8), 0, dp(8));
        handle.setOnClickListener(v -> showDrawer(true));
        main.addView(handle);
        dock = new LinearLayout(this);
        dock.setBackground(round(0x99FFFFFF, 30));
        dock.setPadding(dp(8), dp(10), dp(8), dp(10));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
        dl.setMargins(dp(12), 0, dp(12), dp(12));
        main.addView(dock, dl);
        root.addView(main);

        drawer = column();
        drawer.setBackgroundColor(0xF2101012);
        search = new EditText(this);
        search.setHint("Cerca app");
        search.setSingleLine();
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xFF9A9AA0);
        search.setBackground(round(0xFF242428, 24));
        search.setPadding(dp(18), dp(12), dp(18), dp(12));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.setMargins(dp(16), dp(12), dp(16), dp(8));
        drawer.addView(search, sl);
        all = grid();
        drawer.addView(all, new LinearLayout.LayoutParams(-1, -1));
        drawer.setVisibility(View.GONE);
        root.addView(drawer);
        setContentView(root);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) { fillDrawer(); }
            public void afterTextChanged(Editable e) {}
        });

        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        load();
    }

    protected void onDestroy() { unregisterReceiver(packages); super.onDestroy(); }
    protected void onResume() { super.onResume(); render(); }
    protected void onNewIntent(Intent i) { super.onNewIntent(i); showDrawer(false); }
    public void onBackPressed() { showDrawer(false); }

    public boolean dispatchTouchEvent(MotionEvent e) {
        if (resizing != null) { resize(e); return true; }
        if (e.getAction() == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); }
        if (e.getAction() == MotionEvent.ACTION_UP && drawer.getVisibility() != View.VISIBLE) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            boolean side = Math.abs(dx) > dp(70) && Math.abs(dx) > Math.abs(dy) * 1.5f;
            boolean up = -dy > dp(90) && -dy > Math.abs(dx);
            if (side || up) {
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                if (up) showDrawer(true);
                else { page += dx < 0 ? 1 : -1; render(); }
                return true;
            }
        }
        return super.dispatchTouchEvent(e);
    }

    /* Carica le app fuori dal thread grafico; le icone vengono ridotte per risparmiare RAM. */
    private void load() {
        if (loading) { dirty = true; return; }
        loading = true;
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> found = pm.queryIntentActivities(q, 0);
            Collections.sort(found, new ResolveInfo.DisplayNameComparator(pm));
            Map<String, App> result = new LinkedHashMap<>();
            int size = dp(56);
            for (ResolveInfo r : found) {
                App a = new App();
                a.id = new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString();
                a.label = r.loadLabel(pm).toString();
                Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Drawable d = r.loadIcon(pm);
                d.setBounds(0, 0, size, size);
                d.draw(new Canvas(bmp));
                a.icon = new BitmapDrawable(getResources(), bmp);
                result.put(a.id, a);
            }
            runOnUiThread(() -> {
                apps.clear();
                apps.putAll(result);
                loading = false;
                if (!p.contains("dock")) p.edit().putString("dock",
                        new ComponentName(this, Settings.class).flattenToString()).apply();
                render();
                if (dirty) { dirty = false; load(); }
            });
        }).start();
    }

    private List<String> list(String key) {
        List<String> l = new ArrayList<>(Arrays.asList(p.getString(key, "").split("\n")));
        l.remove("");
        return l;
    }

    private void save(String key, List<String> l) {
        p.edit().putString(key, TextUtils.join("\n", l)).apply();
        render();
    }

    private List<App> resolve(String key) {
        List<App> l = new ArrayList<>();
        for (String id : list(key)) {
            if (id.startsWith("F\t")) l.add(folder(id));
            else if (apps.containsKey(id)) l.add(apps.get(id));
        }
        return l;
    }

    private void render() {
        int cols = p.getInt("columns", 4);
        all.setNumColumns(cols);
        List<List<View>> pages = new ArrayList<>();
        boolean[][] used = null;
        for (App a : resolve("home")) {
            int size = p.getInt("size_" + key(a.id), 11);
            int w = Math.min(size / 10, cols), h = size % 10;
            int[] at = used == null ? null : place(used, w, h);
            if (at == null) {
                used = new boolean[5][cols];
                pages.add(new ArrayList<>());
                at = place(used, w, h);
            }
            View v = cell(a, "home", p.getBoolean("labels", true), Color.WHITE);
            if (w > 1 || h > 1) enlarge((TextView) v, a, w, h, cols);
            v.setTag(new int[]{at[0], at[1], w, h});
            pages.get(pages.size() - 1).add(v);
        }
        page = Math.max(0, Math.min(page, pages.size() - 1));
        home.cols = cols;
        home.removeAllViews();
        if (!pages.isEmpty()) for (View v : pages.get(page)) home.addView(v);
        StringBuilder dots = new StringBuilder();
        for (int i = 0; pages.size() > 1 && i < pages.size(); i++) dots.append(i == page ? "● " : "○ ");
        handle.setText(dots + "  ︿  Tutte le app");
        dock.removeAllViews();
        for (App a : resolve("dock"))
            dock.addView(cell(a, "dock", false, Color.BLACK), new LinearLayout.LayoutParams(0, -2, 1));
        dock.setVisibility(dock.getChildCount() == 0 ? View.GONE : View.VISIBLE);
        fillDrawer();
    }

    private void fillDrawer() {
        String q = search.getText().toString().trim().toLowerCase();
        List<App> l = new ArrayList<>();
        for (App a : apps.values()) if (a.label.toLowerCase().contains(q)) l.add(a);
        all.setAdapter(adapter(l, "all"));
    }

    private void showDrawer(boolean show) {
        if (show == (drawer.getVisibility() == View.VISIBLE)) return;
        drawer.setVisibility(show ? View.VISIBLE : View.GONE);
        boolean anim = p.getBoolean("anim", !((ActivityManager) getSystemService(ACTIVITY_SERVICE)).isLowRamDevice());
        if (show && anim) {
            drawer.setTranslationY(dp(120));
            drawer.animate().translationY(0).setDuration(180);
        }
        if (!show) {
            search.setText("");
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(search.getWindowToken(), 0);
        }
    }

    private BaseAdapter adapter(List<App> l, String where) {
        return new BaseAdapter() {
            public int getCount() { return l.size(); }
            public Object getItem(int i) { return l.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                return cell(l.get(i), where, p.getBoolean("labels", true), Color.WHITE);
            }
        };
    }

    private View cell(App a, String where, boolean label, int color) {
        TextView t = new TextView(this);
        int s = dp(p.getInt("icon", 52));
        Drawable icon = a.icon.getConstantState().newDrawable();
        icon.setBounds(0, 0, s, s);
        t.setCompoundDrawables(null, icon, null, null);
        t.setText(label ? a.label : "");
        t.setContentDescription(a.label);
        t.setTextSize(12);
        t.setTextColor(color);
        if (color == Color.WHITE) t.setShadowLayer(4, 0, 1, Color.BLACK);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setOnClickListener(v -> {
            if (a.id.startsWith("F\t")) { openFolder(a); return; }
            launch(a);
        });
        t.setOnLongClickListener(v -> { menu(a, where); return true; });
        return t;
    }

    private void menu(App a, String where) {
        boolean isFolder = a.id.startsWith("F\t");
        List<String> items = new ArrayList<>();
        if (where.equals("all")) Collections.addAll(items, "Aggiungi alla Home", "Aggiungi al Dock");
        else Collections.addAll(items, "Rimuovi", "Sposta indietro");
        if (where.equals("home")) items.add("Ridimensiona");
        if (where.equals("home") && !isFolder) items.add("Metti in una cartella");
        if (!isFolder) items.add("Informazioni app");
        new AlertDialog.Builder(this).setTitle(a.label).setItems(items.toArray(new String[0]), (d, i) -> {
            String choice = items.get(i);
            if (choice.equals("Informazioni app")) {
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + ComponentName.unflattenFromString(a.id).getPackageName())));
            } else if (choice.startsWith("Aggiungi")) {
                String key = choice.endsWith("Dock") ? "dock" : "home";
                List<String> l = list(key);
                if (key.equals("dock") && resolve(key).size() >= 5)
                    Toast.makeText(this, "Il Dock è pieno", Toast.LENGTH_SHORT).show();
                else if (!l.contains(a.id)) { l.add(a.id); save(key, l); }
            } else if (choice.equals("Ridimensiona")) {
                startResize(a);
            } else if (choice.equals("Metti in una cartella")) {
                chooseFolder(a.id);
            } else {
                List<String> l = list(where);
                int at = l.indexOf(a.id);
                if (choice.equals("Rimuovi")) l.remove(at);
                else if (at > 0) Collections.swap(l, at, at - 1);
                save(where, l);
            }
        }).show();
    }

    /* Le cartelle si riconoscono dal nome, così restano grandi anche cambiando contenuto. */
    private String key(String id) {
        return id.startsWith("F\t") ? "F\t" + id.split("\t")[1] : id;
    }

    private int[] place(boolean[][] used, int w, int h) {
        for (int y = 0; y + h <= used.length; y++)
            for (int x = 0; x + w <= used[0].length; x++) {
                boolean free = true;
                for (int j = 0; j < h; j++)
                    for (int i = 0; i < w; i++) free &= !used[y + j][x + i];
                if (!free) continue;
                for (int j = 0; j < h; j++)
                    for (int i = 0; i < w; i++) used[y + j][x + i] = true;
                return new int[]{x, y};
            }
        return null;
    }

    /* Le voci ridimensionate diventano schede che riempiono le celle, con l'icona al centro. */
    private void enlarge(TextView t, App a, int w, int h, int cols) {
        int cw = getResources().getDisplayMetrics().widthPixels / cols;
        int ch = (getResources().getDisplayMetrics().heightPixels - dp(220)) / 5;
        int s = Math.max(dp(40), Math.min(dp(200), Math.min(w * cw, h * ch) - dp(40)));
        Drawable icon;
        if (a.id.startsWith("F\t")) icon = folderIcon(a.id, s, 3);
        else try { icon = getPackageManager().getActivityIcon(ComponentName.unflattenFromString(a.id)); }
        catch (PackageManager.NameNotFoundException e) { return; }
        icon.setBounds(0, 0, s, s);
        t.setCompoundDrawables(null, icon, null, null);
        t.setGravity(Gravity.CENTER);
        t.setBackground(new InsetDrawable(round(0x55FFFFFF, 24), dp(6)));
    }

    private void startResize(App a) {
        for (int i = 0; i < home.getChildCount(); i++) {
            View v = home.getChildAt(i);
            if (v.getContentDescription().toString().equals(a.label)) resizing = v;
        }
        if (resizing == null) return;
        resizingKey = key(a.id);
        GradientDrawable border = round(0x44FFFFFF, 24);
        border.setStroke(dp(3), Color.WHITE);
        resizing.setBackground(border);
        resizing.bringToFront();
        Toast.makeText(this, "Trascina verso destra o in basso, poi rilascia", Toast.LENGTH_LONG).show();
    }

    private void resize(MotionEvent e) {
        int[] tag = (int[]) resizing.getTag(), origin = new int[2];
        resizing.getLocationOnScreen(origin);
        int cw = home.getWidth() / home.cols, ch = home.getHeight() / 5;
        int w = Math.max(1, Math.min(home.cols - tag[0], (int) (e.getRawX() - origin[0]) / cw + 1));
        int h = Math.max(1, Math.min(5 - tag[1], (int) (e.getRawY() - origin[1]) / ch + 1));
        if (w != tag[2] || h != tag[3]) {
            tag[2] = w;
            tag[3] = h;
            home.requestLayout();
        }
        if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
            p.edit().putInt("size_" + resizingKey, w * 10 + h).apply();
            resizing = null;
            render();
        }
    }

    static class Board extends ViewGroup {
        int cols = 4;
        Board(Context c) { super(c); }
        protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w), height = MeasureSpec.getSize(h);
            setMeasuredDimension(width, height);
            for (int i = 0; i < getChildCount(); i++) {
                int[] at = (int[]) getChildAt(i).getTag();
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width / cols * at[2], MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height / 5 * at[3], MeasureSpec.EXACTLY));
            }
        }
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                int[] at = (int[]) v.getTag();
                int x = at[0] * ((r - l) / cols), y = at[1] * ((b - t) / 5);
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
            }
        }
    }

    private App folder(String entry) {
        String[] part = entry.split("\t");
        App f = new App();
        f.id = entry;
        f.label = part[1];
        f.icon = folderIcon(entry, dp(56), 2);
        return f;
    }

    private Drawable folderIcon(String entry, int size, int side) {
        int cell = size / side;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        GradientDrawable back = round(0xCCFFFFFF, 24);
        back.setBounds(0, 0, size, size);
        back.draw(c);
        int n = 0;
        for (App a : members(entry)) {
            if (n == side * side) break;
            Drawable d = a.icon.getConstantState().newDrawable().mutate();
            int x = n % side * cell, y = n / side * cell, m = dp(3);
            d.setBounds(x + m, y + m, x + cell - m, y + cell - m);
            d.draw(c);
            n++;
        }
        return new BitmapDrawable(getResources(), bmp);
    }

    private List<App> members(String entry) {
        String[] part = entry.split("\t");
        List<App> l = new ArrayList<>();
        for (int i = 2; i < part.length; i++) if (apps.containsKey(part[i])) l.add(apps.get(part[i]));
        return l;
    }

    private void openFolder(App f) {
        GridView g = grid();
        g.setNumColumns(3);
        List<App> inside = members(f.id);
        AlertDialog d = new AlertDialog.Builder(this).setTitle(f.label).setView(g).create();
        g.setAdapter(new BaseAdapter() {
            public int getCount() { return inside.size(); }
            public Object getItem(int i) { return inside.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                App a = inside.get(i);
                View v = cell(a, "home", true, Color.WHITE);
                View.OnClickListener open = x -> { d.dismiss(); launch(a); };
                v.setOnClickListener(open);
                v.setOnLongClickListener(x -> { d.dismiss(); takeOut(f.id, a.id); return true; });
                return v;
            }
        });
        d.show();
        Toast.makeText(this, "Tieni premuta un’app per toglierla", Toast.LENGTH_SHORT).show();
    }

    private void takeOut(String entry, String id) {
        List<String> l = list("home");
        int at = l.indexOf(entry);
        if (at < 0) return;
        List<String> part = new ArrayList<>(Arrays.asList(entry.split("\t")));
        part.remove(id);
        if (part.size() > 2) l.set(at, TextUtils.join("\t", part));
        else l.remove(at);
        l.add(id);
        save("home", l);
    }

    private void chooseFolder(String id) {
        List<String> l = list("home");
        List<String> folders = new ArrayList<>(), names = new ArrayList<>();
        for (String e : l) if (e.startsWith("F\t")) { folders.add(e); names.add(e.split("\t")[1]); }
        names.add("Nuova cartella…");
        new AlertDialog.Builder(this).setItems(names.toArray(new String[0]), (d, i) -> {
            if (i < folders.size()) {
                l.remove(id);
                l.set(l.indexOf(folders.get(i)), folders.get(i) + "\t" + id);
                save("home", l);
                return;
            }
            EditText name = new EditText(this);
            name.setSingleLine();
            name.setHint("Nome");
            new AlertDialog.Builder(this).setTitle("Nuova cartella").setView(name)
                    .setPositiveButton("Crea", (x, y) -> {
                        String n = name.getText().toString().replace("\t", " ").trim();
                        int at = l.indexOf(id);
                        l.set(at, "F\t" + (n.isEmpty() ? "Cartella" : n) + "\t" + id);
                        save("home", l);
                    }).show();
        }).show();
    }

    private void launch(App a) {
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName.unflattenFromString(a.id))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            showDrawer(false);
        } catch (Exception e) {
            Toast.makeText(this, "Impossibile aprire l’app", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private GridView grid() {
        GridView g = new GridView(this);
        g.setVerticalSpacing(dp(18));
        g.setPadding(dp(8), dp(16), dp(8), dp(8));
        g.setClipToPadding(false);
        return g;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
}
