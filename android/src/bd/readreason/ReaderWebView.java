package bd.readreason;

import android.app.Activity;
import android.graphics.Rect;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONTokener;

/** A WebView whose text-selection menu also offers Save Word and Meaning. */
final class ReaderWebView extends WebView {
    private static final String SELECTION = "(function(){var s=window.getSelection();if(!s.rangeCount)return '';"
            + "var n=s.anchorNode.parentElement;var b=n.closest('p,li,h1,h2,h3,blockquote')||n;"
            + "return JSON.stringify([s.toString(),(b.textContent||'').slice(0,5000)])})()";
    private final Activity activity;
    private final Words.Source from;

    ReaderWebView(Activity a, Words.Source from) {
        super(a);
        this.activity = a;
        this.from = from;
    }

    @Override
    public ActionMode startActionMode(ActionMode.Callback callback, int type) {
        return super.startActionMode(wrap(callback), type);
    }

    private ActionMode.Callback wrap(final ActionMode.Callback inner) {
        return new ActionMode.Callback2() {
            @Override public boolean onCreateActionMode(ActionMode m, Menu menu) {
                boolean ok = inner.onCreateActionMode(m, menu);
                Words.addMenu(menu);
                return ok;
            }
            @Override public boolean onPrepareActionMode(ActionMode m, Menu menu) {
                boolean changed = inner.onPrepareActionMode(m, menu);
                Words.addMenu(menu);
                return changed;
            }
            @Override public boolean onActionItemClicked(final ActionMode m, final MenuItem item) {
                if (!"Save Word".contentEquals(item.getTitle()) && !"Meaning".contentEquals(item.getTitle())) {
                    return inner.onActionItemClicked(m, item);
                }
                evaluateJavascript(SELECTION, new ValueCallback<String>() {
                    @Override public void onReceiveValue(String value) {
                        try {
                            Object json = new JSONTokener(value).nextValue();
                            JSONArray a = new JSONArray(String.valueOf(json));
                            Words.handle(activity, item, a.optString(0), a.optString(1), from);
                        } catch (JSONException e) {
                            Words.toast(activity, "Could not read the selection. Try again.");
                        }
                        m.finish();
                    }
                });
                return true;
            }
            @Override public void onDestroyActionMode(ActionMode m) { inner.onDestroyActionMode(m); }
            @Override public void onGetContentRect(ActionMode m, View view, Rect out) {
                if (inner instanceof ActionMode.Callback2) ((ActionMode.Callback2) inner).onGetContentRect(m, view, out);
                else super.onGetContentRect(m, view, out);
            }
        };
    }
}
