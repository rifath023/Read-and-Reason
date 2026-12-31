package bd.readreason;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.*;

/** Stories the reader kept, newest first, stored on the phone. */
final class Bookmarks {
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("bookmarks", 0); }

    static List<JSONObject> all(Context c) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (JSONException ignored) { }
        return out;
    }

    static boolean has(Context c, String id) {
        for (JSONObject a : all(c)) if (Ui.str(a, "id").equals(id)) return true;
        return false;
    }

    /** Adds or removes the story; true if it is now saved. */
    static boolean toggle(Context c, JSONObject story) {
        String id = Ui.str(story, "id");
        boolean add = !has(c, id);
        JSONArray next = new JSONArray();
        if (add) next.put(story);
        for (JSONObject a : all(c)) if (!Ui.str(a, "id").equals(id)) next.put(a);
        prefs(c).edit().putString("list", next.toString()).apply();
        if (add) Data.keep(c, "articles/" + id + ".json");   // so it opens offline
        return add;
    }
}
