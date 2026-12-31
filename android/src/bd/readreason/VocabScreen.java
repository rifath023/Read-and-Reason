package bd.readreason;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;
import org.json.*;

/** The My Vocabulary tab: search, filter, details, learned, delete, practice. */
final class VocabScreen {
    private static String query = "";
    private static int filter;            // 0 all, 1 learning, 2 learned

    private final Activity a;
    private final List<JSONObject> shown = new ArrayList<JSONObject>();
    private BaseAdapter adapter;
    private TextView empty;

    private VocabScreen(Activity a) { this.a = a; }

    static void show(Activity a, PullRefresh into, Runnable articleWords) {
        new VocabScreen(a).build(into, articleWords);
    }

    private int dp(int v) { return Ui.dp(a, v); }

    private void build(PullRefresh into, final Runnable articleWords) {
        LinearLayout page = Ui.column(a);
        page.setPadding(dp(12), dp(8), dp(12), 0);
        LinearLayout buttons = new LinearLayout(a);
        buttons.addView(Ui.button(a, "🎯 Practise", new View.OnClickListener() {
            @Override public void onClick(View v) { a.startActivity(new Intent(a, PracticeActivity.class)); }
        }), new LinearLayout.LayoutParams(0, -2, 1));
        TextView add = Ui.button(a, "＋ Add word", new View.OnClickListener() {
            @Override public void onClick(View v) { addWord(); }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = dp(8);
        add.setBackground(Ui.shape(a, 0xFFF28C18, 14, 0));
        add.setTextColor(Ui.INK);
        buttons.addView(add, p);
        page.addView(buttons);

        final EditText search = new EditText(a);
        search.setHint("Search words");
        search.setSingleLine();
        search.setText(query);
        Ui.add(page, search, 4);

        LinearLayout row = new LinearLayout(a);
        Spinner f = new Spinner(a);
        f.setAdapter(new ArrayAdapter<String>(a, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"All words", "Learning", "Learned"}));
        f.setSelection(filter);
        row.addView(f, new LinearLayout.LayoutParams(0, dp(44), 1));
        TextView other = Ui.text(a, "Article words ›", 14, Ui.GREEN);
        other.setPadding(dp(12), dp(10), dp(4), dp(10));
        other.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { articleWords.run(); }
        });
        row.addView(other);
        page.addView(row);

        empty = Ui.text(a, "", 15, Ui.MUTE);
        page.addView(empty);

        ListView list = new ListView(a);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                JSONObject w = shown.get(i);
                FrameLayout outer = new FrameLayout(a);
                outer.setPadding(0, dp(4), 0, dp(4));
                LinearLayout card = Ui.card(a);
                card.addView(Ui.heading(a, (w.optBoolean("learned") ? "✅ " : "") + Ui.str(w, "word"), 17));
                TextView m = Ui.text(a, Ui.str(w, "meaning"), 13, Ui.MUTE);
                m.setMaxLines(2);
                card.addView(m);
                outer.addView(card);
                return outer;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View v, int pos, long id) { details(shown.get(pos)); }
        });
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int b, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int b, int c, int d) { }
            @Override public void afterTextChanged(Editable s) { query = s.toString(); refill(); }
        });
        f.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) { filter = pos; refill(); }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        refill();
        page.setFocusableInTouchMode(true);   // keeps the keyboard closed until search is tapped
        into.setContent(page, list);
    }

    private void refill() {
        String q = query.trim().toLowerCase(Locale.US);
        List<JSONObject> all = Words.all(a);
        shown.clear();
        for (JSONObject w : all) {
            boolean learned = w.optBoolean("learned");
            if (filter == 1 && learned || filter == 2 && !learned) continue;
            String text = (Ui.str(w, "word") + " " + Ui.str(w, "meaning") + " " + Ui.str(w, "bengali")).toLowerCase(Locale.US);
            if (text.contains(q)) shown.add(w);
        }
        empty.setText(!shown.isEmpty() ? "" : all.isEmpty()
                ? "No saved words yet. Long-press a word while reading." : "No words match.");
        adapter.notifyDataSetChanged();
    }

    private void addWord() {
        final EditText input = new EditText(a);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(a).setTitle("Add an English word").setView(input)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        final String word = Words.clean(input.getText().toString());
                        if (word.length() == 0) { Words.toast(a, "Type one English word."); return; }
                        Words.save(a, word, "", new Words.Source("", "", null), new Runnable() {
                            @Override public void run() { refill(); }
                        });
                        refill();
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void details(final JSONObject w) {
        final String word = Ui.str(w, "word");
        new AlertDialog.Builder(a).setTitle(word).setMessage(Words.describe(w))
                .setPositiveButton(w.optBoolean("learned") ? "Not learned" : "Mark learned", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        try { Words.put(a, w.put("learned", !w.optBoolean("learned"))); } catch (JSONException ignored) { }
                        refill();
                    }
                })
                .setNeutralButton("Edit", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { edit(w); }
                })
                .setNegativeButton("Delete", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        new AlertDialog.Builder(a).setMessage("Delete \"" + word + "\"?")
                                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface x, int y) {
                                        Words.delete(a, word);
                                        refill();
                                    }
                                })
                                .setNegativeButton("Cancel", null).show();
                    }
                }).show();
    }

    private void edit(final JSONObject w) {
        LinearLayout box = Ui.column(a);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final String[] keys = {"meaning", "bengali", "example"};
        final String[] labels = {"English meaning", "Bengali meaning", "Example sentence"};
        final EditText[] fields = new EditText[3];
        for (int i = 0; i < 3; i++) {
            fields[i] = new EditText(a);
            fields[i].setHint(labels[i]);
            fields[i].setText(Ui.str(w, keys[i]));
            box.addView(fields[i]);
        }
        new AlertDialog.Builder(a).setTitle(Ui.str(w, "word")).setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        try {
                            for (int i = 0; i < 3; i++) w.put(keys[i], fields[i].getText().toString().trim());
                        } catch (JSONException ignored) { }
                        Words.put(a, w);
                        refill();
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }
}
