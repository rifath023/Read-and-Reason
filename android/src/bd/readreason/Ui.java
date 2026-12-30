package bd.readreason;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONObject;

/** Colours and small view helpers. */
final class Ui {
    static final int DARK = 0xFF06402D, GREEN = 0xFF0B7A55, SOFT = 0xFFE4F4EC, BG = 0xFFF3F5F2,
            CARD = 0xFFFFFFFF, INK = 0xFF14201C, MUTE = 0xFF5F6F69, LINE = 0xFFE1E7E3,
            GOOD = 0xFFDFF5E7, GOOD_LINE = 0xFF27A567, BAD = 0xFFFDE7E4, BAD_LINE = 0xFFDC5A4B;

    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    /** Text from JSON; a missing or null value is an empty string. */
    static String str(JSONObject o, String key) { return o.isNull(key) ? "" : o.optString(key); }

    static GradientDrawable shape(Context c, int fill, int radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radius));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    static TextView text(Context c, CharSequence s, int size, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.2f);
        return t;
    }

    static TextView heading(Context c, CharSequence s, int size) {
        TextView t = text(c, s, size, INK);
        t.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        return t;
    }

    static TextView button(Context c, String s, View.OnClickListener l) {
        TextView t = text(c, s, 16, CARD);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(17);
        t.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));
        t.setBackground(shape(c, GREEN, 14, 0));
        t.setOnClickListener(l);
        t.setFocusable(true);
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16));
        l.setBackground(shape(c, CARD, 18, LINE));
        return l;
    }

    /** Adds a child with a top margin. */
    static <T extends View> T add(LinearLayout parent, T child, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(parent.getContext(), top);
        parent.addView(child, p);
        return child;
    }

    static String date(String iso) {
        if (iso.length() < 19) return "Date not stated";
        String s = iso.replaceAll("\\.\\d+", "").replaceAll("Z$", "+00:00");
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).parse(s);
            SimpleDateFormat out = new SimpleDateFormat("d MMM yyyy, HH:mm", Locale.UK);
            out.setTimeZone(TimeZone.getTimeZone("Asia/Dhaka"));
            return out.format(d);
        } catch (ParseException e) {
            return iso.substring(0, 10);
        }
    }

    static long time(String iso) {
        if (iso.length() < 19) return 0;
        try {
            return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
                    .parse(iso.replaceAll("\\.\\d+", "").replaceAll("Z$", "+00:00")).getTime();
        } catch (ParseException e) {
            return 0;
        }
    }
}
