package bd.readreason;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;

/** Quiz history, newest first, kept on the phone. */
final class Scores {
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("scores", 0); }

    static JSONArray all(Context c) {
        try {
            return new JSONArray(prefs(c).getString("history", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static void add(Context c, JSONObject result) {
        JSONArray old = all(c), next = new JSONArray();
        next.put(result);
        for (int i = 0; i < old.length() && i < 299; i++) next.put(old.opt(i));
        prefs(c).edit().putString("history", next.toString()).apply();
    }
}
