package bd.readreason;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
    private boolean loading, articleWords, savedOnly, showFilters;
    private View header;
    private View screen;
    private static final int NIGHT = 0xFF0B120F, MINT = 0xFF6EE7A8, ORANGE = 0xFFE8630A;
    private String currentId;      // the story on screen, so it stays after refresh or return
    private int chipsAt;
    private long latestTapped;
    private static int offered;   // newest version already offered since the app started
    private int tab;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.DARK);
        if (state != null) tab = state.getInt("tab");

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        screen = root;

        LinearLayout header = new LinearLayout(this);
        this.header = header;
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
        nav.setPadding(dp(4), dp(8), dp(4), dp(8));
        for (int i = 0; i < 4; i++) {
            final int n = i;
            tabs[i] = Ui.text(this, TABS[i], 13, Ui.MUTE);
            tabs[i].setGravity(17);
            tabs[i].setTypeface(Typeface.DEFAULT_BOLD);
            tabs[i].setPadding(0, dp(7), 0, dp(7));
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tab = n;
                    articleWords = false;
                    long now = android.os.SystemClock.uptimeMillis();
                    boolean twice = n == 0 && now - latestTapped < 450;   // double tap on Latest
                    latestTapped = n == 0 && !twice ? now : 0;
                    if (twice) currentId = null;                          // back to the newest story
                    show();
                    if (twice) reload();
                }
            });
            nav.addView(tabs[i], new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(nav);
        setContentView(root);

        if (state != null) {
            currentId = state.getString("story");
            savedOnly = state.getBoolean("saved");
            chosen[0] = state.getString("topic");
        }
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
        out.putString("story", currentId);
        out.putBoolean("saved", savedOnly);
        out.putString("topic", chosen[0]);
    }

    @Override public void onBackPressed() {
        if (tab == 2 && articleWords) { articleWords = false; show(); }
        else if (tab != 0) { tab = 0; show(); }
        else super.onBackPressed();
    }

    private void show() {
        // the bottom bar has no background of its own: it takes the colour of the screen behind it
        boolean night = tab == 0 && cardsView();
        screen.setBackgroundColor(night ? NIGHT : Ui.BG);
        for (int i = 0; i < 4; i++) {
            tabs[i].setTextColor(i == tab ? (night ? MINT : Ui.GREEN) : (night ? 0xB0FFFFFF : Ui.MUTE));
        }
        // the full-screen cards have no app header
        header.setVisibility(tab == 0 && cardsView() ? View.GONE : View.VISIBLE);
        if (tab == 0) latest();
        else if (tab == 1) practice();
        else if (tab == 2 && articleWords) words();
        else if (tab == 2) VocabScreen.show(this, content, new Runnable() {
            @Override public void run() { articleWords = true; show(); }
        });
        else progress();
    }

    // ---------- latest: topic buttons, then swipeable cards or the compact list ----------
    private boolean cardsView() { return getSharedPreferences("feed", 0).getBoolean("cards", true); }

    private void latest() {
        final boolean cards = cardsView();
        LinearLayout page = Ui.column(this);      // holds the controls, and the list in list mode

        final HorizontalScrollView chips = new HorizontalScrollView(this);
        chips.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(10), dp(8), dp(10), dp(2));
        if (cards) {
            TextView more = pill("⚙ Filters", showFilters || chosen[1] != null || chosen[2] != null);
            more.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showFilters = !showFilters; show(); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.rightMargin = dp(8);
            row.addView(more, p);
        }
        chip(row, "All", !savedOnly && chosen[0] == null, false, null);
        chip(row, "🔖 Saved", savedOnly, true, null);
        TreeSet<String> topics = new TreeSet<String>();
        for (JSONObject a : index) topics.add(Ui.str(a, FILTERS[0]));
        for (String topic : topics) chip(row, topic, !savedOnly && topic.equals(chosen[0]), false, topic);
        chips.addView(row);
        chips.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int x, int y, int oldX, int oldY) { chipsAt = x; }
        });
        chips.post(new Runnable() {
            @Override public void run() { chips.scrollTo(chipsAt, 0); }
        });
        page.addView(chips);

        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(8), 0, dp(10), 0);
        bar.setGravity(16);
        for (int i = 1; i < 3; i++) {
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
                    currentId = null;
                    show();
                }
                @Override public void onNothingSelected(AdapterView<?> p) { }
            });
            bar.addView(s, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        TextView mode = Ui.text(this, cards ? "☰ List" : "▭ Cards", 13, Ui.INK);
        mode.setTypeface(Typeface.DEFAULT_BOLD);
        mode.setPadding(dp(14), dp(8), dp(14), dp(8));
        mode.setBackground(Ui.shape(this, Ui.CARD, 20, Ui.LINE));
        mode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                getSharedPreferences("feed", 0).edit().putBoolean("cards", !cardsView()).apply();
                show();
            }
        });
        bar.addView(mode);
        if (cards) {
            bar.setBackground(Ui.shape(this, 0xF2FFFFFF, 16, 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.setMargins(dp(10), dp(4), dp(10), 0);
            if (showFilters) page.addView(bar, p);
        } else {
            page.addView(bar);
        }

        List<JSONObject> stories = filtered();
        View area, scrolling;
        if (stories.isEmpty()) {
            TextView none = Ui.text(this, savedOnly ? "No bookmarks here yet.\nTap Save on a story to keep it."
                    : "Nothing here yet.", 16, cards ? Ui.CARD : Ui.MUTE);
            none.setGravity(17);
            area = scrolling = none;
        } else if (cards) {
            area = scrolling = feed(stories);
        } else {
            area = scrolling = newsList(stories);
        }
        if (cards) {
            FrameLayout stage = new FrameLayout(this);
            stage.setBackgroundColor(NIGHT);
            stage.addView(area, new FrameLayout.LayoutParams(-1, -1));
            stage.addView(page, new FrameLayout.LayoutParams(-1, -2));
            content.setContent(stage, scrolling);
        } else {
            page.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
            content.setContent(page, scrolling);
        }
    }

    private TextView pill(String label, boolean on) {
        boolean dark = cardsView();
        TextView t = Ui.text(this, label, 13, dark ? (on ? 0xFF06281B : Ui.CARD) : (on ? Ui.CARD : Ui.INK));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setBackground(Ui.shape(this, dark ? (on ? MINT : 0x99000000) : (on ? Ui.GREEN : Ui.CARD), 20,
                on ? 0 : dark ? 0x40FFFFFF : Ui.LINE));
        return t;
    }

    private void chip(LinearLayout row, String label, boolean on, final boolean saved, final String topic) {
        TextView t = pill(label, on);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                savedOnly = saved;
                if (!saved) chosen[0] = topic;
                currentId = null;
                show();
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = dp(8);
        row.addView(t, p);
    }

    private List<JSONObject> filtered() {
        List<JSONObject> out = new ArrayList<JSONObject>();
        for (JSONObject a : savedOnly ? Bookmarks.all(this) : index) {
            boolean ok = true;
            for (int i = savedOnly ? 1 : 0; i < 3; i++) ok &= chosen[i] == null || chosen[i].equals(Ui.str(a, FILTERS[i]));
            if (ok && out.size() < 250) out.add(a);
        }
        return out;
    }

    private Pager feed(final List<JSONObject> stories) {
        int start = 0;
        for (int i = 0; i < stories.size(); i++) if (Ui.str(stories.get(i), "id").equals(currentId)) start = i;
        final Pager[] pager = new Pager[1];
        pager[0] = new Pager(this, new Pager.Pages() {
            @Override public int count() { return stories.size() + 1; }   // the last page says "all caught up"
            @Override public View create(int i) {
                if (i < stories.size()) return story(stories.get(i), i, stories.size());
                LinearLayout end = Ui.column(MainActivity.this);
                end.setGravity(17);
                end.setPadding(dp(32), dp(16), dp(32), dp(16));
                end.setBackgroundColor(NIGHT);
                TextView done = Ui.heading(MainActivity.this, "You're all caught up 🎉", 22);
                done.setTextColor(Ui.CARD);
                done.setGravity(17);
                Ui.add(end, done, 0);
                TextView note = Ui.text(MainActivity.this, "Summaries and questions are AI-generated and can contain"
                        + " mistakes. Articles belong to their publishers.", 14, 0xB3FFFFFF);
                note.setGravity(17);
                Ui.add(end, note, 10);
                Ui.add(end, Ui.button(MainActivity.this, "Back to the first story", new View.OnClickListener() {
                    @Override public void onClick(View v) { pager[0].first(); }
                }), 18);
                return end;
            }
            @Override public void shown(int i) {
                // the first story is not remembered, so a refresh there shows the newest one
                currentId = i > 0 && i < stories.size() ? Ui.str(stories.get(i), "id") : null;
            }
        }, start);
        return pager[0];
    }

    /** A full-screen story: photo on top fading into dark, words below, actions on the right. */
    private View story(final JSONObject a, int i, int total) {
        boolean small = getResources().getConfiguration().screenHeightDp < 700;
        FrameLayout card = new FrameLayout(this);
        card.setBackgroundColor(NIGHT);

        LinearLayout back = Ui.column(this);
        FrameLayout picture = new FrameLayout(this);
        picture.setBackgroundColor(0xFF14352A);
        TextView icon = Ui.text(this, "📰", 40, Ui.MUTE);
        icon.setGravity(17);
        picture.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.addView(image, new FrameLayout.LayoutParams(-1, -1));
        View fade = new View(this);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x000B120F, 0x000B120F, 0xCC0B120F, NIGHT}));
        picture.addView(fade, new FrameLayout.LayoutParams(-1, -1));
        back.addView(picture, new LinearLayout.LayoutParams(-1, 0, 68));
        back.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 32));
        card.addView(back, new FrameLayout.LayoutParams(-1, -1));
        Data.image(this, Ui.str(a, "image"), image, getResources().getDisplayMetrics().widthPixels);

        // words sit at the bottom on a dark panel, with the actions just above them
        final LinearLayout foot = Ui.column(this);
        foot.setGravity(80);
        final LinearLayout side = Ui.column(this);
        side.setGravity(android.view.Gravity.RIGHT);
        final View fadeIn = new View(this);
        fadeIn.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x000B120F, 0xEE0B120F}));
        LinearLayout panel = Ui.column(this);
        panel.setBackgroundColor(0xEE0B120F);
        panel.setPadding(dp(16), dp(4), dp(16), dp(8));

        LinearLayout words = Ui.column(this);
        LinearLayout tags = new LinearLayout(this);
        tags.setGravity(16);
        TextView tag = Ui.text(this, Ui.str(a, "category") + " · " + Ui.str(a, "difficulty"), 12, 0xFF3D2C00);
        tag.setTypeface(Typeface.DEFAULT_BOLD);
        tag.setSingleLine();
        tag.setPadding(dp(10), dp(3), dp(10), dp(3));
        tag.setBackground(Ui.shape(this, 0xFFFFE9A8, 8, 0));
        tags.addView(tag);
        int length = a.optInt("words");
        TextView place = Ui.text(this, (length > 0 ? Math.max(1, Math.round(length / 200f)) + " min read · " : "")
                + (i + 1) + " of " + total, 12, 0xC0FFFFFF);
        place.setPadding(dp(8), 0, 0, 0);
        tags.addView(place);
        words.addView(tags);
        final TextView title = Ui.text(this, Ui.str(a, "title"), small ? 18 : 21, Ui.CARD);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        Ui.add(words, title, 8);
        Ui.add(words, Ui.text(this, Ui.str(a, "source") + " · " + Ui.date(Ui.str(a, "published")), 12, 0xC0FFFFFF), 4);
        Ui.add(words, Ui.text(this, "✨ AI SUMMARY", 11, MINT), small ? 4 : 8);
        final TextView intro = Ui.text(this, Ui.str(a, "summary"), small ? 13 : 14, 0xE0FFFFFF);
        intro.setLineSpacing(0, 1.12f);
        Ui.add(words, intro, 2);
        words.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { open(Ui.str(a, "id")); }
        });
        panel.addView(words);

        TextView read = Ui.button(this, "Read Full Article  →", new View.OnClickListener() {
            @Override public void onClick(View v) { open(Ui.str(a, "id"), "read"); }
        });
        read.setTextSize(15);
        read.setBackground(Ui.shape(this, ORANGE, 12, 0));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
        rp.topMargin = dp(small ? 8 : 12);
        panel.addView(read, rp);
        final TextView hint;
        if (!small) {
            hint = Ui.text(this, "⌃\nSwipe up for next news", 12, 0xB0FFFFFF);
            hint.setGravity(17);
            hint.setLineSpacing(0, 0.9f);
            Ui.add(panel, hint, 6);
        } else {
            hint = null;
        }

        boolean kept = Bookmarks.has(this, Ui.str(a, "id"));
        final TextView mark = action(side, kept ? "ic_bookmark_on" : "ic_bookmark", kept ? "Saved" : "Save");
        ((View) mark.getParent()).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = Bookmarks.toggle(MainActivity.this, a);
                mark.setText(on ? "Saved" : "Save");
                ((ImageView) ((ViewGroup) v).getChildAt(0)).setImageResource(drawable(on ? "ic_bookmark_on" : "ic_bookmark"));
            }
        });
        ((View) action(side, "ic_quiz", "Quiz").getParent()).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { open(Ui.str(a, "id"), "quiz"); }
        });
        ((View) action(side, "ic_share", "Share").getParent()).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { share(a); }
        });

        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(0, dp(small ? 52 : 58), dp(6), 0);
        foot.addView(side, sp);
        foot.addView(fadeIn, new LinearLayout.LayoutParams(-1, dp(32)));
        foot.addView(panel, new LinearLayout.LayoutParams(-1, -2));

        // Every word of the headline and summary is shown: long stories get smaller text until
        // they fit. With very large system fonts the card scrolls instead.
        ScrollView scroll = new ScrollView(this) {
            private int step;

            @Override protected void onMeasure(int width, int height) {
                super.onMeasure(width, height);
                while (step < 8 && foot.getMeasuredHeight() > getMeasuredHeight()) {
                    step++;
                    float density = getResources().getDisplayMetrics().scaledDensity;
                    title.setTextSize(Math.max(15, title.getTextSize() / density - 1));
                    intro.setTextSize(Math.max(12, intro.getTextSize() / density - 0.5f));
                    if (step == 2 && hint != null) hint.setVisibility(View.GONE);
                    if (step == 4) sideBySide(side);
                    super.onMeasure(width, height);
                }
            }
        };
        scroll.setTag("scroll");
        scroll.setFillViewport(true);
        scroll.addView(foot);
        card.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        return card;
    }

    /** Puts the three action buttons in one row, to leave more room for the words. */
    private void sideBySide(LinearLayout side) {
        side.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < side.getChildCount(); i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(60), -2);
            side.getChildAt(i).setLayoutParams(p);
        }
    }

    private int drawable(String name) { return getResources().getIdentifier(name, "drawable", getPackageName()); }

    /** A round icon button with its name below; returns the name's view. */
    private TextView action(LinearLayout column, String icon, String label) {
        boolean small = getResources().getConfiguration().screenHeightDp < 700;
        LinearLayout item = Ui.column(this);
        item.setGravity(1);
        item.setFocusable(true);
        item.setContentDescription(label);
        ImageView round = new ImageView(this);
        round.setImageResource(drawable(icon));
        round.setPadding(dp(11), dp(11), dp(11), dp(11));
        round.setBackground(Ui.shape(this, 0xB0000000, 24, 0));
        int size = dp(small ? 40 : 46);
        item.addView(round, new LinearLayout.LayoutParams(size, size));
        TextView name = Ui.text(this, label, 11, Ui.CARD);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setGravity(17);
        item.addView(name, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(60), -2);
        p.topMargin = dp(small ? 4 : 10);
        column.addView(item, p);
        return name;
    }

    private void share(JSONObject a) {
        String original = Ui.str(a, "url");
        String text = Ui.str(a, "title") + "\n\nQuiz: https://rifath023.github.io/Read-and-Reason/#/a/" + Ui.str(a, "id")
                + (original.length() > 0 ? "\nOriginal (" + Ui.str(a, "source") + "): " + original : "");
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, Ui.str(a, "title")).putExtra(Intent.EXTRA_TEXT, text), "Share story"));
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

    private void open(String id) { open(id, null); }

    /** start is "read", "quiz" or null for the top of the article screen. */
    private void open(String id, String start) {
        startActivity(new Intent(this, ArticleActivity.class).putExtra("id", id).putExtra("start", start));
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
