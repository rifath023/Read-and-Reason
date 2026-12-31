package bd.readreason;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** One article: reading section first, then the quiz and vocabulary. */
public class ArticleActivity extends Activity {
    private LinearLayout page;
    private ScrollView scroll;
    private JSONObject article;
    private JSONArray questions;
    private int[] answers;
    private boolean submitted;
    private String start;       // "read" or "quiz" when opened from a feed card

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(final Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.DARK);
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        TextView back = Ui.text(this, "←  All news", 16, Ui.CARD);
        back.setBackgroundColor(Ui.GREEN);
        back.setPadding(dp(16), dp(14), dp(16), dp(14));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        root.addView(back);
        scroll = new ScrollView(this);
        page = Ui.column(this);
        page.setPadding(dp(12), dp(12), dp(12), dp(24));
        page.setFocusableInTouchMode(true);   // selectable text must not pull the scroll position
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (state != null) {
            answers = state.getIntArray("answers");
            submitted = state.getBoolean("submitted");
        } else {
            start = getIntent().getStringExtra("start");
        }
        load();
    }

    private void load() {
        page.removeAllViews();
        page.addView(new ProgressBar(this));
        Data.load(this, "articles/" + getIntent().getStringExtra("id") + ".json", new Data.Callback() {
            @Override public void done(String text, boolean offline) {
                if (isDestroyed()) return;
                try {
                    if (text == null) throw new JSONException("not available");
                    article = new JSONObject(text);
                    questions = article.getJSONArray("questions");
                    if (answers == null || answers.length != questions.length()) {
                        answers = new int[questions.length()];
                        Arrays.fill(answers, -1);
                        submitted = false;
                    }
                    render();
                    begin();
                } catch (JSONException e) {
                    page.removeAllViews();
                    page.addView(Ui.text(ArticleActivity.this,
                            "This article is not saved on your phone. Connect to the internet.", 16, Ui.INK));
                    Ui.add(page, Ui.button(ArticleActivity.this, "Try again", new View.OnClickListener() {
                        @Override public void onClick(View v) { load(); }
                    }), 16);
                }
            }
        });
    }

    private void begin() {
        String wanted = start;
        start = null;                          // only the first time
        if ("quiz".equals(wanted)) showQuiz();
        else if ("read".equals(wanted) && (article.optJSONArray("body") == null
                || article.optJSONArray("body").length() == 0)) read();
    }

    private void showQuiz() {
        scroll.post(new Runnable() {
            @Override public void run() {
                View quiz = page.findViewWithTag("quiz");
                if (quiz != null) scroll.smoothScrollTo(0, quiz.getTop());
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putIntArray("answers", answers);
        out.putBoolean("submitted", submitted);
    }

    private void render() {
        page.removeAllViews();
        String picture = Ui.str(article, "image");
        if (picture.startsWith("https://")) {
            ImageView hero = new ImageView(this);
            hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
            hero.setBackground(Ui.shape(this, Ui.SOFT, 18, 0));
            hero.setClipToOutline(true);
            int width = getResources().getDisplayMetrics().widthPixels - dp(24);
            page.addView(hero, new LinearLayout.LayoutParams(-1, width * 9 / 16));
            Data.image(this, picture, hero, width);
        }
        LinearLayout head = Ui.add(page, Ui.card(this), 10);
        Ui.add(head, Ui.text(this, Ui.str(article, "category") + " · " + Ui.str(article, "difficulty"), 12, Ui.GREEN), 0);
        Ui.add(head, select(Ui.heading(this, Ui.str(article, "title"), 22)), 6);
        String author = Ui.str(article, "author");
        Ui.add(head, Ui.text(this, Ui.str(article, "source") + " · " + Ui.date(Ui.str(article, "published"))
                + (author.length() > 0 ? " · " + author : ""), 13, Ui.MUTE), 8);
        Ui.add(head, link("Original article ↗"), 6);

        LinearLayout summary = Ui.add(page, Ui.card(this), 10);
        summary.setBackground(Ui.shape(this, Ui.SOFT, 18, Ui.GREEN));
        summary.addView(Ui.text(this, "✨ AI SUMMARY · NOT THE ORIGINAL ARTICLE", 11, Ui.GREEN));
        Ui.add(summary, select(Ui.text(this, Ui.str(article, "summary"), 15, Ui.INK)), 6);

        LinearLayout reading = Ui.add(page, Ui.card(this), 10);
        JSONArray body = article.optJSONArray("body");
        if (body != null && body.length() > 0) {
            reading.addView(Ui.heading(this, "Full article", 19));
            for (int i = 0; i < body.length(); i++) {
                JSONObject b = body.optJSONObject(i);
                TextView t = b.optString("t").equals("h") ? Ui.heading(this, b.optString("x"), 17)
                        : Ui.text(this, (b.optString("t").equals("li") ? "• " : "") + b.optString("x"), 17, Ui.INK);
                Ui.add(reading, select(t), 12);
            }
        } else {
            reading.addView(Ui.heading(this, "Read the original article", 19));
            Ui.add(reading, Ui.text(this, "The complete article is on " + Ui.str(article, "source")
                    + "'s page. It needs internet. Read it, then come back for the quiz.", 15, Ui.MUTE), 8);
            Ui.add(reading, Ui.button(this, "📖 Read the full article", new View.OnClickListener() {
                @Override public void onClick(View v) { read(); }
            }), 12);
        }
        quiz();
    }

    private TextView link(String label) {
        TextView t = Ui.text(this, label, 14, Ui.GREEN);
        t.setPadding(0, dp(6), 0, dp(6));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { read(); }
        });
        return t;
    }

    private void read() {
        String url = Ui.str(article, "url");
        if (url.startsWith("https://")) {
            startActivityForResult(new Intent(this, ReaderActivity.class).setData(Uri.parse(url))
                    .putExtra("title", Ui.str(article, "title")).putExtra("source", Ui.str(article, "source"))
                    .putExtra("vocabulary", String.valueOf(article.optJSONArray("vocabulary"))), 1);
        }
    }

    /** Coming back from the newspaper page goes straight to the quiz. */
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1) showQuiz();
    }

    private Words.Source source() {
        return new Words.Source(Ui.str(article, "title"), Ui.str(article, "source"), article.optJSONArray("vocabulary"));
    }

    private TextView select(TextView t) { return Words.selectable(this, t, source()); }

    private void quiz() {
        final LinearLayout scoreBox = Ui.add(page, Ui.column(this), 16);
        scoreBox.setTag("score");
        Ui.add(page, Ui.heading(this, "Quiz · " + questions.length() + " questions", 20), 12).setTag("quiz");
        int score = 0;
        for (int i = 0; i < questions.length(); i++) {
            final int n = i;
            JSONObject q = questions.optJSONObject(i);
            JSONArray options = q.optJSONArray("options");
            int right = q.optInt("answer");
            LinearLayout card = Ui.add(page, Ui.card(this), 10);
            card.addView(select(Ui.heading(this, (i + 1) + ". " + Ui.str(q, "question"), 16)));
            if (q.optBoolean("show_evidence")) Ui.add(card, select(quote(this, Ui.str(q, "evidence"))), 8);
            final TextView[] rows = new TextView[options.length()];
            for (int j = 0; j < options.length(); j++) {
                final int pick = j;
                String mark = !submitted ? (answers[i] == j ? "◉  " : "○  ")
                        : j == right ? "✔  " : answers[i] == j ? "✘  " : "○  ";
                rows[j] = Ui.text(this, mark + options.optString(j), 15, Ui.INK);
                rows[j].setPadding(dp(12), dp(12), dp(12), dp(12));
                paint(rows[j], j, answers[i], right);
                if (!submitted) rows[j].setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        answers[n] = pick;
                        for (int k = 0; k < rows.length; k++) {
                            String s = rows[k].getText().toString().substring(3);
                            rows[k].setText((k == pick ? "◉  " : "○  ") + s);
                            paint(rows[k], k, pick, -1);
                        }
                    }
                });
                Ui.add(card, rows[j], 8);
            }
            if (submitted) {
                boolean ok = answers[i] == right;
                if (ok) score++;
                Ui.add(card, Ui.heading(this, ok ? "Correct." : "Not correct.", 15), 10);
                if (!ok) {
                    JSONArray why = q.optJSONArray("why_wrong");
                    Ui.add(card, Ui.text(this, "Why your choice is wrong: " + why.optString(answers[i]), 14, Ui.INK), 4);
                }
                Ui.add(card, select(Ui.text(this, Ui.str(q, "explanation"), 14, Ui.INK)), 6);
                Ui.add(card, select(quote(this, Ui.str(q, "evidence"))), 8);
            }
        }
        if (submitted) {
            LinearLayout card = Ui.add(scoreBox, Ui.card(this), 0);
            TextView big = Ui.heading(this, score + " / " + questions.length(), 36);
            big.setGravity(17);
            card.addView(big);
            TextView word = Ui.text(this, score * 100 >= questions.length() * 80 ? "Excellent! 🎉"
                    : score * 2 >= questions.length() ? "Good work 👍" : "Keep practising 💪", 16, Ui.MUTE);
            word.setGravity(17);
            card.addView(word);
            Ui.add(page, Ui.button(this, "Try again", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Arrays.fill(answers, -1);
                    submitted = false;
                    render();
                    scroll.scrollTo(0, 0);
                }
            }), 14);
        } else {
            Ui.add(page, Ui.button(this, "Submit answers", new View.OnClickListener() {
                @Override public void onClick(View v) { submit(); }
            }), 14);
        }
        JSONArray words = article.optJSONArray("vocabulary");
        if (words == null) return;
        Ui.add(page, Ui.heading(this, "Vocabulary", 20), 20);
        for (int i = 0; i < words.length(); i++) Ui.add(page, wordCard(this, words.optJSONObject(i), source()), 10);
    }

    private void paint(TextView row, int option, int picked, int right) {
        int fill = Ui.CARD, line = Ui.LINE;
        if (submitted && option == right) { fill = Ui.GOOD; line = Ui.GOOD_LINE; }
        else if (submitted && option == picked) { fill = Ui.BAD; line = Ui.BAD_LINE; }
        else if (option == picked) { fill = Ui.SOFT; line = Ui.GREEN; }
        row.setBackground(Ui.shape(this, fill, 14, line));
    }

    private void submit() {
        for (int a : answers) {
            if (a < 0) {
                Toast.makeText(this, "Please answer every question.", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        submitted = true;
        try {
            int score = 0;
            JSONObject types = new JSONObject();
            for (int i = 0; i < answers.length; i++) {
                JSONObject q = questions.getJSONObject(i);
                int ok = answers[i] == q.optInt("answer") ? 1 : 0;
                score += ok;
                JSONArray t = types.optJSONArray(q.optString("type"));
                if (t == null) t = new JSONArray().put(0).put(0);
                t.put(0, t.optInt(0) + ok).put(1, t.optInt(1) + 1);
                types.put(q.optString("type"), t);
            }
            Scores.add(this, new JSONObject().put("id", Ui.str(article, "id")).put("title", Ui.str(article, "title"))
                    .put("score", score).put("total", answers.length).put("types", types)
                    .put("at", new SimpleDateFormat("d MMM, HH:mm", Locale.UK).format(new Date())));
        } catch (JSONException ignored) { }
        render();
        scroll.post(new Runnable() {   // once the new layout exists
            @Override public void run() {
                View box = page.findViewWithTag("score");
                if (box != null) scroll.smoothScrollTo(0, box.getTop());
            }
        });
    }

    private static TextView quote(Context c, String s) {
        TextView t = Ui.text(c, "“" + s + "”", 14, Ui.INK);
        t.setBackground(Ui.shape(c, Ui.SOFT, 10, 0));
        t.setPadding(Ui.dp(c, 12), Ui.dp(c, 8), Ui.dp(c, 12), Ui.dp(c, 8));
        return t;
    }

    static View wordCard(final android.app.Activity c, final JSONObject v, final Words.Source from) {
        LinearLayout card = Ui.card(c);
        card.addView(Ui.heading(c, Ui.str(v, "word") + "  " + Ui.str(v, "pronunciation"), 17));
        Ui.add(card, Ui.text(c, Ui.str(v, "meaning"), 15, Ui.INK), 4);
        if (Ui.str(v, "bengali").length() > 0) Ui.add(card, Ui.text(c, Ui.str(v, "bengali"), 15, Ui.INK), 2);
        String[][] lists = {{"synonyms", "Synonyms: "}, {"antonyms", "Antonyms: "}};
        for (String[] l : lists) {
            JSONArray a = v.optJSONArray(l[0]);
            if (a == null || a.length() == 0) continue;
            StringBuilder s = new StringBuilder(l[1]);
            for (int i = 0; i < a.length(); i++) s.append(i > 0 ? ", " : "").append(a.optString(i));
            Ui.add(card, Ui.text(c, s.toString(), 13, Ui.MUTE), 4);
        }
        if (Ui.str(v, "example").length() > 0) Ui.add(card, Ui.text(c, "Example: " + Ui.str(v, "example"), 14, Ui.INK), 6);
        if (Ui.str(v, "original").length() > 0) Ui.add(card, quote(c, Ui.str(v, "original")), 6);
        final String word = Words.clean(Ui.str(v, "word"));
        if (word.length() > 0) {
            TextView keep = Ui.text(c, "＋ Save Word", 14, Ui.GREEN);
            keep.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 4));
            keep.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) { Words.save(c, word, Ui.str(v, "original"), from); }
            });
            Ui.add(card, keep, 2);
        }
        return card;
    }
}
