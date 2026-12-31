package bd.readreason;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONException;

/**
 * The newspaper's own page, unchanged, inside a small app toolbar.
 * Nothing on the publisher's page is hidden, blocked or edited.
 */
public class ReaderActivity extends Activity {
    private static final int MIN = 85, MAX = 150, STEP = 5;

    private WebView web;
    private TextView host, size;
    private LinearLayout sizeBar, errorView;
    private ProgressBar bar;
    private SharedPreferences prefs;
    private String url;

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.DARK);
        url = getIntent().getData().toString();
        prefs = getSharedPreferences("reader", 0);

        LinearLayout root = Ui.column(this);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setBackgroundColor(Ui.GREEN);
        toolbar.setGravity(16);
        toolbar.addView(tool("←  Quiz", "Back to quiz", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }), new LinearLayout.LayoutParams(-2, dp(52)));
        host = Ui.text(this, "", 14, Ui.SOFT);
        host.setSingleLine();
        host.setEllipsize(TextUtils.TruncateAt.START);   // the end of a domain matters most
        host.setGravity(17);
        toolbar.addView(host, new LinearLayout.LayoutParams(0, -2, 1));
        toolbar.addView(tool("Aa", "Font size", new View.OnClickListener() {
            @Override public void onClick(View v) {
                sizeBar.setVisibility(sizeBar.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(52)));
        toolbar.addView(tool("⋮", "More options", new View.OnClickListener() {
            @Override public void onClick(View v) { menu(); }
        }), new LinearLayout.LayoutParams(dp(48), dp(52)));
        root.addView(toolbar);

        sizeBar = new LinearLayout(this);
        sizeBar.setBackgroundColor(Ui.SOFT);
        sizeBar.setGravity(17);
        sizeBar.addView(zoomButton("A−", "Smaller text", -STEP), new LinearLayout.LayoutParams(dp(72), dp(48)));
        size = Ui.text(this, "", 16, Ui.INK);
        size.setGravity(17);
        sizeBar.addView(size, new LinearLayout.LayoutParams(dp(88), dp(48)));
        sizeBar.addView(zoomButton("A+", "Larger text", STEP), new LinearLayout.LayoutParams(dp(72), dp(48)));
        sizeBar.setVisibility(View.GONE);
        root.addView(sizeBar);

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        root.addView(bar, new LinearLayout.LayoutParams(-1, dp(3)));

        createWebView();
        FrameLayout frame = new FrameLayout(this);
        frame.addView(web, new FrameLayout.LayoutParams(-1, -1));
        createErrorView();
        frame.addView(errorView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        zoom(0);
        showHost(url);
        if (state == null || web.restoreState(state) == null) web.loadUrl(url);
    }

    private TextView tool(String label, String description, View.OnClickListener action) {
        TextView t = Ui.text(this, label, 17, Ui.CARD);
        t.setGravity(17);
        t.setPadding(dp(12), 0, dp(12), 0);
        t.setContentDescription(description);
        t.setOnClickListener(action);
        return t;
    }

    private TextView zoomButton(String label, String description, final int change) {
        TextView t = tool(label, description, new View.OnClickListener() {
            @Override public void onClick(View v) { zoom(change); }
        });
        t.setTextColor(Ui.GREEN);
        t.setTextSize(20);
        return t;
    }

    /** Text size only; the page's content and layout rules stay the publisher's. */
    private void zoom(int change) {
        int now = Math.max(MIN, Math.min(MAX, prefs.getInt("zoom", 100) + change));
        prefs.edit().putInt("zoom", now).apply();
        web.getSettings().setTextZoom(now);
        size.setText(now + "%");
    }

    private void createWebView() {
        JSONArray vocabulary = null;
        try {
            vocabulary = new JSONArray(String.valueOf(getIntent().getStringExtra("vocabulary")));
        } catch (JSONException ignored) { }
        String title = getIntent().getStringExtra("title"), paper = getIntent().getStringExtra("source");
        web = new ReaderWebView(this, new Words.Source(title == null ? "" : title, paper == null ? "" : paper, vocabulary));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setUseWideViewPort(true);          // follow the page's own mobile layout
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);      // pinch to zoom
        s.setDisplayZoomControls(false);

        web.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri to = req.getUrl();
                if (!"https".equals(to.getScheme())) return true;   // block app and ad deep links
                if (req.isForMainFrame() && req.hasGesture() && !sameSite(to)) {
                    browse(to);                                     // a tapped link to another site
                    return true;
                }
                return false;
            }
            @Override public void onPageStarted(WebView v, String link, Bitmap icon) {
                errorView.setVisibility(View.GONE);
                showHost(link);
            }
            @Override public void doUpdateVisitedHistory(WebView v, String link, boolean reload) {
                showHost(link);
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError error) {
                if (req.isForMainFrame()) errorView.setVisibility(View.VISIBLE);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p);
                bar.setVisibility(p == 100 ? View.INVISIBLE : View.VISIBLE);
            }
        });
    }

    private void createErrorView() {
        errorView = Ui.column(this);
        errorView.setBackgroundColor(Ui.BG);
        errorView.setGravity(17);
        errorView.setPadding(dp(32), dp(32), dp(32), dp(32));
        errorView.setClickable(true);
        TextView message = Ui.text(this, "📡\nCould not load the article.\nCheck your internet connection.", 17, Ui.INK);
        message.setGravity(17);
        errorView.addView(message);
        Ui.add(errorView, Ui.button(this, "Retry", new View.OnClickListener() {
            @Override public void onClick(View v) { reload(); }
        }), 16);
        errorView.setVisibility(View.GONE);
    }

    private void reload() {
        errorView.setVisibility(View.GONE);
        if (web.getUrl() == null) web.loadUrl(url); else web.reload();
    }

    private void menu() {
        new AlertDialog.Builder(this).setItems(new String[] {"Reload", "Open in browser"},
                new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) reload();
                        else browse(Uri.parse(web.getUrl() == null ? url : web.getUrl()));
                    }
                }).show();
    }

    private void browse(Uri to) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, to).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException e) {
            Words.toast(this, "No browser found.");
        }
    }

    private static String bare(String name) {
        if (name == null) return "";
        return name.startsWith("www.") ? name.substring(4) : name;
    }

    private boolean sameSite(Uri to) {
        String home = bare(Uri.parse(url).getHost()), other = bare(to.getHost());
        return other.equals(home) || other.endsWith("." + home);
    }

    private void showHost(String link) {
        String name = Uri.parse(link).getHost();
        if (name != null) host.setText(name);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override protected void onPause() {
        web.onPause();       // stops page activity while the app is in the background
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else finish();
    }

    @Override public void finish() {
        setResult(RESULT_OK);    // the article screen then shows the quiz
        super.finish();
    }

    @Override protected void onDestroy() {
        ((android.view.ViewGroup) web.getParent()).removeView(web);
        web.destroy();
        super.onDestroy();
    }
}
