package bd.readreason;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Four tabs: latest news, daily practice, vocabulary and progress. */
public class MainActivity extends Activity {
    private static final String[] TABS = {"📰\nLatest", "🎯\nPractice", "🔤\nMy Words", "📈\nProgress"};
    private static final String[] FILTERS = {"category", "source", "difficulty"};
    private static final String[] LABELS = {"Topic", "Paper", "Level"};

    private final List<JSONObject> index = new ArrayList<JSONObject>();
    private final String[] chosen = {null, null, null};
    private final TextView[] tabs = new TextView[4];
    private PullRefresh content;
    private TextView notice;
    private boolean loading, articleWords;
    private static int offered;   // newest version already offered since the app started
    private int tab;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.DARK);
        if (state != null) tab = state.getInt("tab");

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout header = new LinearLayout(this);
        header.setBackgroundColor(Ui.GREEN);
        header.setGravity(16);
        header.setPadding(dp(16), dp(12), dp(10), dp(12));
        ImageView logo = new ImageView(this);
        logo.setImageResource(getResources().getIdentifier("logo", "drawable", getPackageName()));
        logo.setBackground(Ui.shape(this, Ui.CARD, 14, 0));
        logo.setPadding(dp(3), dp(3), dp(3), dp(3));
        logo.setContentDescription("Read and Reason logo");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(52));
        lp.rightMargin = dp(12);
        header.addView(logo, lp);
        LinearLayout titles = Ui.column(this);
        TextView name = Ui.heading(this, "Read and Reason", 20);
        name.setTextColor(Ui.CARD);
        titles.addView(name);
        titles.addView(Ui.text(this, "Read the news. Sharpen your English.", 13, Ui.SOFT));
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header);

        notice = Ui.text(this, "", 13, Ui.INK);
        notice.setBackgroundColor(0xFFFFF0CC);
        notice.setPadding(dp(16), dp(6), dp(16), dp(6));
        notice.setVisibility(View.GONE);
        root.addView(notice);

        content = new PullRefresh(this, new PullRefresh.Listener() {
            @Override public void onRefresh() { reload(); }
        });
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(dp(4), dp(8), dp(4), dp(8));
        for (int i = 0; i < 4; i++) {
            final int n = i;
            tabs[i] = Ui.text(this, TABS[i], 13, Ui.MUTE);
            tabs[i].setGravity(17);
            tabs[i].setTypeface(Typeface.DEFAULT_BOLD);
            tabs[i].setPadding(0, dp(7), 0, dp(7));
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { tab = n; articleWords = false; show(); }
            });
            nav.addView(tabs[i], new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(nav);
        setContentView(root);

        parse(Data.saved(this, "index.json"));   // saved news appears at once
        show();
        reload();
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private void reload() {
        if (loading) return;
        setLoading(true);
        checkForUpdate();
        Data.load(this, "index.json", new Data.Callback() {
            @Override public void done(String text, boolean offline) {
                setLoading(false);
                parse(text);
                notice.setText(index.isEmpty() ? "No connection. Pull down to try again."
                        : "Offline: showing saved news. Pull down to try again.");
                notice.setVisibility(offline ? View.VISIBLE : View.GONE);
                if (!offline) {
                    for (int i = 0; i < index.size() && i < 30; i++) {
                        Data.keep(MainActivity.this, "articles/" + Ui.str(index.get(i), "id") + ".json");
                    }
                }
                show();
            }
        });
    }

    /** Asks the website which app version is newest, and offers it once if it is newer than this one. */
    private void checkForUpdate() {
        Data.load(this, "version.json", new Data.Callback() {
            @Override public void done(String text, boolean offline) {
                if (offline || text == null || isFinishing() || isDestroyed()) return;
                try {
                    JSONObject v = new JSONObject(text);
                    final int latest = v.getInt("versionCode");
                    // Copies installed by Google Play must update through Google Play.
                    final boolean fromPlay = "com.android.vending".equals(
                            getPackageManager().getInstallerPackageName(getPackageName()));
                    final String url = fromPlay
                            ? "https://play.google.com/store/apps/details?id=" + getPackageName()
                            : Ui.str(v, "url");
                    int installed = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
                    if (latest <= installed || latest <= offered || !url.startsWith("https://")) return;
                    offered = latest;
                    String notes = Ui.str(v, "notes");
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("New version available")
                            .setMessage((notes.length() > 0 ? notes + "\n\n" : "")
                                    + (fromPlay ? "Tap Update to open Google Play."
                                    : "Tap Update, then open the downloaded file and choose Install.")
                                    + " Your scores will be kept.")
                            .setPositiveButton("Update", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int which) {
                                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                                    catch (ActivityNotFoundException e) {
                                        Toast.makeText(MainActivity.this, "No browser found.", Toast.LENGTH_LONG).show();
                                    }
                                }
                            })
                            .setNegativeButton("Later", null)
                            .show();
                } catch (JSONException ignored) {
                } catch (PackageManager.NameNotFoundException ignored) { }
            }
        });
    }

    private void setLoading(boolean on) {
        loading = on;
        content.setRefreshing(on);
    }

    private void parse(String text) {
        if (text == null) return;
        try {
            JSONArray a = new JSONArray(text);
            List<JSONObject> list = new ArrayList<JSONObject>();
            for (int i = 0; i < a.length(); i++) list.add(a.getJSONObject(i));
            Collections.sort(list, new Comparator<JSONObject>() {
                @Override public int compare(JSONObject x, JSONObject y) {
                    return Long.valueOf(Ui.time(Ui.str(y, "published"))).compareTo(Ui.time(Ui.str(x, "published")));
                }
            });
            index.clear();
            index.addAll(list);
        } catch (JSONException ignored) { }   // keep what is already shown
    }

    @Override protected void onResume() {
        super.onResume();
        if (tab != 0) show();   // scores may have changed
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override public void onBackPressed() {
        if (tab == 2 && articleWords) { articleWords = false; show(); }
        else if (tab != 0) { tab = 0; show(); }
        else super.onBackPressed();
    }

    private void show() {
        for (int i = 0; i < 4; i++) {
            tabs[i].setTextColor(i == tab ? Ui.GREEN : Ui.MUTE);
            tabs[i].setBackground(i == tab ? Ui.shape(this, Ui.SOFT, 14, 0) : null);
        }
        if (tab == 0) latest();
        else if (tab == 1) practice();
        else if (tab == 2 && articleWords) words();
        else if (tab == 2) VocabScreen.show(this, content, new Runnable() {
            @Override public void run() { articleWords = true; show(); }
        });
        else progress();
    }

    // ---------- latest ----------
    private void latest() {
        LinearLayout page = Ui.column(this);
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(8), dp(6), dp(8), 0);
        final ListView list = newsList(filtered());
        for (int i = 0; i < 3; i++) {
            final int f = i;
            final List<String> options = new ArrayList<String>();
            TreeSet<String> values = new TreeSet<String>();
            for (JSONObject a : index) values.add(Ui.str(a, FILTERS[i]));
            options.add(LABELS[i] + ": all");
            options.addAll(values);
            Spinner s = new Spinner(this);
            s.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, options));
            s.setSelection(Math.max(0, options.indexOf(chosen[i])));
            s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    String value = pos == 0 ? null : options.get(pos);
                    if (TextUtils.equals(value, chosen[f])) return;
                    chosen[f] = value;
                    ((NewsAdapter) list.getAdapter()).set(filtered());
                }
                @Override public void onNothingSelected(AdapterView<?> p) { }
            });
            bar.addView(s, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        page.addView(bar);
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        content.setContent(page, list);
    }

    private List<JSONObject> filtered() {
        List<JSONObject> out = new ArrayList<JSONObject>();
        for (JSONObject a : index) {
            boolean ok = true;
            for (int i = 0; i < 3; i++) ok &= chosen[i] == null || chosen[i].equals(Ui.str(a, FILTERS[i]));
            if (ok && out.size() < 250) out.add(a);
        }
        return out;
    }

    // ---------- news rows: picture on the left, headline and a short line on the right ----------
    private ListView newsList(List<JSONObject> items) {
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setAdapter(new NewsAdapter(items));
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                open(Ui.str((JSONObject) p.getItemAtPosition(pos), "id"));
            }
        });
        return list;
    }

    private void open(String id) {
        startActivity(new Intent(this, ArticleActivity.class).putExtra("id", id));
    }

    private static final class Row { ImageView image; TextView title, line, meta; }

    private final class NewsAdapter extends BaseAdapter {
        private List<JSONObject> items;
        NewsAdapter(List<JSONObject> items) { this.items = items; }
        void set(List<JSONObject> next) { items = next; notifyDataSetChanged(); }
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View old, ViewGroup parent) {
            Row row;
            if (old == null) {
                MainActivity c = MainActivity.this;
                FrameLayout outer = new FrameLayout(c);
                outer.setPadding(dp(12), dp(5), dp(12), dp(5));
                LinearLayout card = new LinearLayout(c);
                card.setPadding(dp(10), dp(10), dp(10), dp(10));
                card.setBackground(Ui.shape(c, Ui.CARD, 18, Ui.LINE));
                row = new Row();
                FrameLayout thumb = new FrameLayout(c);
                thumb.setBackground(Ui.shape(c, Ui.SOFT, 12, 0));
                thumb.setClipToOutline(true);
                TextView icon = Ui.text(c, "📰", 28, Ui.MUTE);
                icon.setGravity(17);
                thumb.addView(icon, new FrameLayout.LayoutParams(-1, -1));
                row.image = new ImageView(c);
                row.image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.addView(row.image, new FrameLayout.LayoutParams(-1, -1));
                card.addView(thumb, new LinearLayout.LayoutParams(dp(100), dp(100)));
                LinearLayout words = Ui.column(c);
                words.setPadding(dp(12), 0, 0, 0);
                row.title = Ui.heading(c, "", 16);
                row.title.setMaxLines(3);
                row.title.setEllipsize(TextUtils.TruncateAt.END);
                row.line = Ui.text(c, "", 13, Ui.MUTE);
                row.line.setMaxLines(2);
                row.line.setEllipsize(TextUtils.TruncateAt.END);
                row.meta = Ui.text(c, "", 11, Ui.GREEN);
                words.addView(row.title);
                Ui.add(words, row.line, 4);
                Ui.add(words, row.meta, 4);
                card.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
                outer.addView(card);
                outer.setTag(row);
                old = outer;
            } else {
                row = (Row) old.getTag();
            }
            JSONObject a = items.get(i);
            row.title.setText(Ui.str(a, "title"));
            row.line.setText(Ui.str(a, "summary"));
            row.meta.setText(Ui.str(a, "source") + " · " + Ui.str(a, "difficulty"));
            Data.image(MainActivity.this, Ui.str(a, "image"), row.image, dp(100));
            return old;
        }
    }

    // ---------- practice ----------
    private void practice() {
        Set<String> done = new HashSet<String>();
        JSONArray h = Scores.all(this);
        for (int i = 0; i < h.length(); i++) done.add(Ui.str(h.optJSONObject(i), "id"));
        List<JSONObject> next = new ArrayList<JSONObject>();
        for (JSONObject a : index) if (next.size() < 3 && !done.contains(Ui.str(a, "id"))) next.add(a);
        LinearLayout page = Ui.column(this);
        TextView t = Ui.heading(this, "🎯 Three articles you have not tried", 17);
        t.setPadding(dp(16), dp(14), dp(16), dp(8));
        page.addView(t);
        ListView list = newsList(next);
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        content.setContent(page, list);
    }

    private LinearLayout scrolling() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = Ui.column(this);
        page.setPadding(dp(12), dp(4), dp(12), dp(16));
        scroll.addView(page);
        content.setContent(scroll, scroll);
        return page;
    }

    // ---------- words ----------
    private void words() {
        LinearLayout page = scrolling();
        int count = 0;
        for (int i = 0; i < index.size() && i < 8; i++) {
            String text = Data.saved(this, "articles/" + Ui.str(index.get(i), "id") + ".json");
            if (text == null) continue;
            try {
                JSONArray v = new JSONObject(text).optJSONArray("vocabulary");
                for (int j = 0; v != null && j < v.length(); j++, count++) {
                    Ui.add(page, ArticleActivity.wordCard(this, v.getJSONObject(j), new Words.Source(
                            Ui.str(index.get(i), "title"), Ui.str(index.get(i), "source"), v)), 10);
                }
            } catch (JSONException ignored) { }
        }
        if (count == 0) Ui.add(page, Ui.text(this, "No words yet. Refresh while online.", 16, Ui.MUTE), 20);
    }

    // ---------- progress ----------
    private void progress() {
        LinearLayout page = scrolling();
        Ui.add(page, Ui.heading(this, "📈 My progress", 20), 12);
        JSONArray h = Scores.all(this);
        if (h.length() == 0) {
            Ui.add(page, Ui.text(this, "Take a quiz to see your scores here.", 16, Ui.MUTE), 12);
            return;
        }
        Map<String, int[]> sum = new TreeMap<String, int[]>();
        for (int i = 0; i < h.length(); i++) {
            JSONObject types = h.optJSONObject(i).optJSONObject("types");
            if (types == null) continue;
            for (Iterator<String> k = types.keys(); k.hasNext(); ) {
                String key = k.next();
                if (!sum.containsKey(key)) sum.put(key, new int[2]);
                sum.get(key)[0] += types.optJSONArray(key).optInt(0);
                sum.get(key)[1] += types.optJSONArray(key).optInt(1);
            }
        }
        LinearLayout card = Ui.add(page, Ui.card(this), 10);
        for (Map.Entry<String, int[]> e : sum.entrySet()) {
            int right = e.getValue()[0], total = Math.max(1, e.getValue()[1]);
            Ui.add(card, Ui.text(this, e.getKey().replace('_', ' ') + ": " + 100 * right / total + "%  ("
                    + right + "/" + total + ")", 15, Ui.INK), 8);
            ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            b.setMax(total);
            b.setProgress(right);
            Ui.add(card, b, 2);
        }
        for (int i = 0; i < h.length(); i++) {
            final JSONObject s = h.optJSONObject(i);
            LinearLayout row = Ui.add(page, Ui.card(this), 10);
            row.addView(Ui.heading(this, Ui.str(s, "title"), 15));
            Ui.add(row, Ui.text(this, s.optInt("score") + "/" + s.optInt("total") + " · " + Ui.str(s, "at"), 12, Ui.MUTE), 4);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(Ui.str(s, "id")); }
            });
        }
    }
}
