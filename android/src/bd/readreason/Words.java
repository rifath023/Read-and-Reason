package bd.readreason;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.text.Selection;
import android.text.Spannable;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.*;

/** My Vocabulary: storage on the phone, dictionary lookup, and the "Save Word / Meaning" menu. */
final class Words {
    private static final int SAVE = 0x5261, MEAN = 0x5262;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Where a word was found. */
    static final class Source {
        final String title, paper;
        final JSONArray vocabulary;
        Source(String title, String paper, JSONArray vocabulary) {
            this.title = title;
            this.paper = paper;
            this.vocabulary = vocabulary;
        }
    }

    interface Found { void done(JSONObject word); }

    // ---------- storage (call from the main thread) ----------
    static List<JSONObject> all(Context c) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences("words", 0).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (JSONException ignored) { }
        return out;
    }

    static JSONObject find(Context c, String word) {
        for (JSONObject w : all(c)) if (Ui.str(w, "word").equals(word)) return w;
        return null;
    }

    private static void write(Context c, List<JSONObject> list) {
        c.getSharedPreferences("words", 0).edit().putString("list", new JSONArray(list).toString()).apply();
    }

    /** Adds the word at the top, or replaces the entry it already has. */
    static void put(Context c, JSONObject word) {
        List<JSONObject> list = all(c);
        for (int i = 0; i < list.size(); i++) {
            if (Ui.str(list.get(i), "word").equals(Ui.str(word, "word"))) {
                list.set(i, word);
                write(c, list);
                return;
            }
        }
        list.add(0, word);
        write(c, list);
    }

    static void delete(Context c, String word) {
        List<JSONObject> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) if (Ui.str(list.get(i), "word").equals(word)) list.remove(i);
        write(c, list);
    }

    /** A single English word in lower case, or "" if the selection is something else. */
    static String clean(String s) {
        String w = s.trim().replaceAll("^[^A-Za-z]+|[^A-Za-z]+$", "").replace('’', '\'');
        return w.matches("[A-Za-z][A-Za-z'-]{0,39}") ? w.toLowerCase(Locale.US) : "";
    }

    static Pattern whole(String word) {
        return Pattern.compile("\\b" + Pattern.quote(word) + "\\b", Pattern.CASE_INSENSITIVE);
    }

    static String sentence(String paragraph, String word) {
        for (String s : paragraph.split("(?<=[.!?])\\s+")) {
            if (whole(word).matcher(s).find()) return s.length() > 300 ? s.substring(0, 300) : s.trim();
        }
        return "";
    }

    // ---------- saving and looking up ----------
    private static JSONObject entry(String word, String sentence, Source from) throws JSONException {
        return new JSONObject().put("word", word).put("example", sentence).put("title", from.title)
                .put("source", from.paper).put("learned", false)
                .put("saved", new SimpleDateFormat("d MMM yyyy", Locale.UK).format(new Date()));
    }

    static void save(Context c, String word, String sentence, Source from) { save(c, word, sentence, from, null); }

    /** after runs once the details have arrived. */
    static void save(Context c, String word, String sentence, Source from, Runnable after) {
        if (find(c, word) != null) {
            toast(c, "\"" + word + "\" is already in My Vocabulary.");
            return;
        }
        try {
            put(c, entry(word, sentence, from));        // saved at once, details follow
        } catch (JSONException e) {
            return;
        }
        toast(c, "Saved \"" + word + "\".");
        fill(c, word, from, after);
    }

    /** Looks up missing details of a saved word. */
    static void fill(Context context, final String word, final Source from, final Runnable after) {
        final Context c = context.getApplicationContext();
        lookup(word, from, new Found() {
            @Override public void done(JSONObject d) {
                JSONObject now = find(c, word);
                if (now != null) {
                    merge(now, d);
                    put(c, now);
                }
                if (after != null) after.run();
            }
        });
    }

    private static void merge(JSONObject into, JSONObject from) {
        for (String k : new String[]{"meaning", "bengali", "pronunciation", "pos", "example"}) {
            if (Ui.str(into, k).length() == 0 && Ui.str(from, k).length() > 0) {
                try { into.put(k, Ui.str(from, k)); } catch (JSONException ignored) { }
            }
        }
    }

    /** The article's own word list first, then a free dictionary (English) and MyMemory (Bengali). */
    static void lookup(final String word, final Source from, final Found found) {
        POOL.execute(new Runnable() {
            @Override public void run() {
                final JSONObject d = new JSONObject();
                try {
                    d.put("word", word);
                    for (int i = 0; from.vocabulary != null && i < from.vocabulary.length(); i++) {
                        JSONObject v = from.vocabulary.optJSONObject(i);
                        if (v != null && Ui.str(v, "word").equalsIgnoreCase(word)) {
                            merge(d, v);
                            if (Ui.str(d, "example").length() == 0) d.put("example", Ui.str(v, "original"));
                        }
                    }
                    dictionary(word, d);
                    if (Ui.str(d, "bengali").length() == 0) bengali(word, d);
                } catch (JSONException ignored) { }
                MAIN.post(new Runnable() {
                    @Override public void run() { found.done(d); }
                });
            }
        });
    }

    private static void dictionary(String word, JSONObject d) throws JSONException {
        Set<String> stems = new LinkedHashSet<String>(Arrays.asList(word, word.replaceAll("ies$", "y"),
                word.replaceAll("s$", ""), word.replaceAll("ed$", ""), word.replaceAll("d$", ""),
                word.replaceAll("ing$", "")));
        for (String stem : stems) {
            String text = get("https://api.dictionaryapi.dev/api/v2/entries/en/" + encode(stem));
            if (text == null) continue;
            JSONObject e = new JSONArray(text).optJSONObject(0);
            if (e == null) continue;
            JSONArray meanings = e.optJSONArray("meanings");
            String example = "";
            for (int i = 0; meanings != null && i < meanings.length(); i++) {
                JSONObject m = meanings.getJSONObject(i);
                JSONArray defs = m.optJSONArray("definitions");
                for (int j = 0; defs != null && j < defs.length(); j++) {
                    JSONObject def = defs.getJSONObject(j);
                    if (i == 0 && j == 0) {
                        d.put("pos", Ui.str(m, "partOfSpeech"));
                        if (Ui.str(d, "meaning").length() == 0) d.put("meaning", Ui.str(def, "definition"));
                    }
                    if (example.length() == 0) example = Ui.str(def, "example");
                }
            }
            if (Ui.str(d, "example").length() == 0) d.put("example", example);
            String sound = Ui.str(e, "phonetic");
            JSONArray p = e.optJSONArray("phonetics");
            for (int i = 0; sound.length() == 0 && p != null && i < p.length(); i++) sound = Ui.str(p.getJSONObject(i), "text");
            if (Ui.str(d, "pronunciation").length() == 0) d.put("pronunciation", sound);
            return;
        }
    }

    private static void bengali(String word, JSONObject d) throws JSONException {
        String text = get("https://api.mymemory.translated.net/get?langpair=en%7Cbn&q=" + encode(word));
        if (text == null) return;
        JSONObject r = new JSONObject(text);
        JSONObject data = r.optJSONObject("responseData");
        if (r.optInt("responseStatus") != 200 || data == null) return;
        String bn = Ui.str(data, "translatedText");
        for (char ch : bn.toCharArray()) {
            if (ch >= 0x0980 && ch <= 0x09FF) {
                d.put("bengali", bn);
                return;
            }
        }
    }

    private static String encode(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { return ""; }
    }

    private static String get(String url) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(8000);
            try {
                if (h.getResponseCode() != 200) return null;
                BufferedReader in = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"));
                StringBuilder out = new StringBuilder();
                for (String line; (line = in.readLine()) != null && out.length() < 500000; ) out.append(line);
                in.close();
                return out.toString();
            } finally {
                h.disconnect();
            }
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- screens ----------
    static String describe(JSONObject w) {
        StringBuilder s = new StringBuilder();
        String sound = (Ui.str(w, "pronunciation") + "  " + Ui.str(w, "pos")).trim();
        if (sound.length() > 0) s.append(sound).append("\n\n");
        s.append(Ui.str(w, "meaning").length() > 0 ? Ui.str(w, "meaning") : "No English meaning found.");
        if (Ui.str(w, "bengali").length() > 0) s.append("\n").append(Ui.str(w, "bengali"));
        if (Ui.str(w, "example").length() > 0) s.append("\n\nExample: ").append(Ui.str(w, "example"));
        if (Ui.str(w, "title").length() > 0) s.append("\n\nFrom: ").append(Ui.str(w, "title")).append(" — ").append(Ui.str(w, "source"));
        if (Ui.str(w, "saved").length() > 0) s.append("\nSaved ").append(Ui.str(w, "saved"));
        return s.toString();
    }

    static void meaning(final Activity a, final String word, final String sentence, final Source from) {
        final AlertDialog dialog = new AlertDialog.Builder(a).setTitle(word).setMessage("Looking up…")
                .setPositiveButton("Save Word", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { save(a, word, sentence, from); }
                })
                .setNegativeButton("Close", null).show();
        JSONObject saved = find(a, word);
        if (saved != null) {
            dialog.setMessage(describe(saved));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            return;
        }
        lookup(word, from, new Found() {
            @Override public void done(JSONObject d) {
                if (!dialog.isShowing()) return;
                if (sentence.length() > 0) try { d.put("example", sentence); } catch (JSONException ignored) { }
                dialog.setMessage(describe(d));
            }
        });
    }

    static void addMenu(Menu menu) {
        if (menu.findItem(SAVE) != null) return;
        menu.add(Menu.NONE, SAVE, 0, "Save Word").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(Menu.NONE, MEAN, 0, "Meaning").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
    }

    /** True if the item was one of ours. */
    static boolean handle(Activity a, MenuItem item, String selected, String paragraph, Source from) {
        if (item.getItemId() != SAVE && item.getItemId() != MEAN) return false;
        String word = clean(selected);
        if (word.length() == 0) toast(a, "Select one English word.");
        else if (item.getItemId() == SAVE) save(a, word, sentence(paragraph, word), from);
        else meaning(a, word, sentence(paragraph, word), from);
        return true;
    }

    /** Long-press on this text selects a word and offers Save Word and Meaning. */
    static TextView selectable(final Activity a, final TextView t, final Source from) {
        t.setTextIsSelectable(true);
        t.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode m, Menu menu) { addMenu(menu); return true; }
            @Override public boolean onPrepareActionMode(ActionMode m, Menu menu) { addMenu(menu); return true; }
            @Override public boolean onActionItemClicked(ActionMode m, MenuItem item) {
                String all = t.getText().toString();
                int start = Math.max(0, Math.min(t.getSelectionStart(), t.getSelectionEnd()));
                int end = Math.min(all.length(), Math.max(t.getSelectionStart(), t.getSelectionEnd()));
                if (!handle(a, item, all.substring(start, Math.max(start, end)), all, from)) return false;
                if (t.getText() instanceof Spannable) Selection.removeSelection((Spannable) t.getText());
                m.finish();
                return true;
            }
            @Override public void onDestroyActionMode(ActionMode m) { }
        });
        return t;
    }

    static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }
}
