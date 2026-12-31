package bd.readreason;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.util.*;
import org.json.JSONObject;

/** Quizzes made from saved words: multiple choice, meaning matching, fill in the blanks. */
public class PracticeActivity extends Activity {
    private LinearLayout page;
    private ScrollView scroll;
    private boolean inQuiz;

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.DARK);
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        TextView back = Ui.text(this, "←  Practise my words", 17, Ui.CARD);
        back.setBackgroundColor(Ui.GREEN);
        back.setPadding(dp(16), dp(14), dp(16), dp(14));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onBackPressed(); }
        });
        root.addView(back);
        scroll = new ScrollView(this);
        page = Ui.column(this);
        page.setPadding(dp(12), dp(8), dp(12), dp(24));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        menu();
    }

    @Override public void onBackPressed() {
        if (inQuiz) menu(); else super.onBackPressed();
    }

    private void menu() {
        inQuiz = false;
        page.removeAllViews();
        Set<String> meanings = new HashSet<String>();
        int blanks = 0;
        List<JSONObject> words = Words.all(this);
        for (JSONObject w : words) {
            if (Ui.str(w, "meaning").length() > 0) meanings.add(Ui.str(w, "meaning"));
            if (hasBlank(w)) blanks++;
        }
        String[] names = {"Multiple choice", "Meaning matching", "Fill in the blanks"};
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            boolean ready = i < 2 ? meanings.size() >= 4 : words.size() >= 4 && blanks > 0;
            TextView b = Ui.add(page, Ui.button(this, names[i], new View.OnClickListener() {
                @Override public void onClick(View v) { quiz(mode); }
            }), 14);
            b.setEnabled(ready);
            b.setAlpha(ready ? 1f : 0.4f);
        }
        Ui.add(page, Ui.text(this, "Multiple choice and matching need 4 saved words with meanings. "
                + "Fill in the blanks needs 4 words, and uses those with an example sentence.", 14, Ui.MUTE), 14);
    }

    private boolean hasBlank(JSONObject w) {
        return Words.whole(Ui.str(w, "word")).matcher(Ui.str(w, "example")).find();
    }

    /** mode 0: pick the meaning. 1: match five words with meanings. 2: pick the missing word. */
    private void quiz(final int mode) {
        inQuiz = true;
        page.removeAllViews();
        scroll.scrollTo(0, 0);
        final String answerKey = mode == 2 ? "word" : "meaning";
        List<JSONObject> words = Words.all(this);
        Collections.shuffle(words);
        final List<JSONObject> items = new ArrayList<JSONObject>();
        Set<String> used = new HashSet<String>();
        for (JSONObject w : words) {
            boolean ok = mode == 2 ? hasBlank(w) : Ui.str(w, "meaning").length() > 0;
            if (ok && used.add(Ui.str(w, answerKey)) && items.size() < (mode == 1 ? 5 : 10)) items.add(w);
        }
        List<String> pool = new ArrayList<String>();
        for (JSONObject w : words) {
            String s = Ui.str(w, answerKey);
            if (s.length() > 0 && !pool.contains(s)) pool.add(s);
        }
        final List<String> matching = new ArrayList<String>();
        for (JSONObject w : items) matching.add(Ui.str(w, "meaning"));
        Collections.shuffle(matching);

        final List<List<String>> choices = new ArrayList<List<String>>();
        final int[] picked = new int[items.size()];
        Arrays.fill(picked, -1);
        final List<LinearLayout> cards = new ArrayList<LinearLayout>();
        for (int i = 0; i < items.size(); i++) {
            final int n = i;
            JSONObject w = items.get(i);
            String word = Ui.str(w, "word");
            final LinearLayout card = Ui.add(page, Ui.card(this), 10);
            cards.add(card);
            String question = mode == 0 ? "What does \"" + word + "\" mean?" : mode == 1 ? word
                    : Words.whole(word).matcher(Ui.str(w, "example")).replaceFirst("_____");
            card.addView(Ui.heading(this, (i + 1) + ". " + question, 16));
            final List<String> options = new ArrayList<String>();
            if (mode == 1) {
                options.addAll(matching);
                List<String> labels = new ArrayList<String>();
                labels.add("Choose the meaning");
                labels.addAll(matching);
                Spinner s = new Spinner(this, Spinner.MODE_DIALOG);
                s.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels));
                s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { picked[n] = pos - 1; }
                    @Override public void onNothingSelected(AdapterView<?> p) { }
                });
                Ui.add(card, s, 8);
            } else {
                String right = Ui.str(w, answerKey);
                List<String> others = new ArrayList<String>(pool);
                others.remove(right);
                Collections.shuffle(others);
                options.addAll(others.subList(0, Math.min(3, others.size())));
                options.add(right);
                Collections.shuffle(options);
                RadioGroup group = new RadioGroup(this);
                for (int j = 0; j < options.size(); j++) {
                    final int pick = j;
                    RadioButton r = new RadioButton(this);
                    r.setId(View.generateViewId());
                    r.setText(options.get(j));
                    r.setTextSize(15);
                    r.setTextColor(Ui.INK);
                    r.setPadding(dp(8), dp(8), dp(8), dp(8));
                    r.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { picked[n] = pick; }
                    });
                    group.addView(r);
                }
                Ui.add(card, group, 6);
            }
            choices.add(options);
        }
        final TextView check = Ui.add(page, Ui.button(this, "Check answers", null), 14);
        check.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (int p : picked) {
                    if (p < 0) { Words.toast(PracticeActivity.this, "Please answer every question."); return; }
                }
                int score = 0;
                for (int i = 0; i < items.size(); i++) {
                    String right = Ui.str(items.get(i), answerKey);
                    boolean ok = choices.get(i).get(picked[i]).equals(right);
                    if (ok) score++;
                    LinearLayout card = cards.get(i);
                    card.setBackground(Ui.shape(PracticeActivity.this, ok ? Ui.GOOD : Ui.BAD, 18, ok ? Ui.GOOD_LINE : Ui.BAD_LINE));
                    lock(card);
                    Ui.add(card, Ui.text(PracticeActivity.this, ok ? "Correct." : "Not correct. Answer: " + right, 14, Ui.INK), 6);
                }
                check.setText("Score: " + score + " / " + items.size() + "  ·  Back to practice");
                check.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View x) { menu(); scroll.scrollTo(0, 0); }
                });
                Words.toast(PracticeActivity.this, "Score: " + score + " / " + items.size());
            }
        });
    }

    private void lock(android.view.ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            v.setEnabled(false);
            if (v instanceof RadioGroup) lock((RadioGroup) v);
        }
    }
}
