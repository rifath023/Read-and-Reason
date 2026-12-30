package bd.readreason;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;

/** Shows the live website, with loading indicator, refresh button and an offline screen. */
public class MainActivity extends Activity {
    private static final String HOME = "https://rifath023.github.io/Read-and-Reason/";
    private static final int GREEN = 0xFF0B7A55;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private ProgressBar bar, spinner;
    private TextView refresh;
    private LinearLayout errorView;
    private boolean loading, failed;
    private String lastUrl = HOME;

    private final Runnable timeout = new Runnable() {
        @Override public void run() {
            if (loading) { web.stopLoading(); showError(); }
        }
    };

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF06402D);

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);      // quiz history
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setSupportMultipleWindows(false); // target=_blank links reach us below

        web.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                String link = req.getUrl().toString();
                if (link.startsWith(HOME)) return false;
                if ("https".equals(req.getUrl().getScheme())) {   // newspaper article
                    startActivity(new Intent(MainActivity.this, ReaderActivity.class).setData(req.getUrl()));
                } else {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl())); }
                    catch (ActivityNotFoundException ignored) { }
                }
                return true;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap icon) {
                failed = false;
                startLoading();
            }
            @Override public void onPageFinished(WebView v, String url) {
                if (!failed) {
                    if (url.startsWith(HOME)) lastUrl = url;
                    errorView.setVisibility(View.GONE);
                }
                stopLoading();
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                if (url.startsWith(HOME)) lastUrl = url;           // remembers the current #page
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError e) {
                if (req.isForMainFrame()) showError();
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest req, WebResourceResponse r) {
                if (req.isForMainFrame()) showError();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p);
                if (p == 100) stopLoading();
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        errorView = new LinearLayout(this);
        errorView.setOrientation(LinearLayout.VERTICAL);
        errorView.setGravity(Gravity.CENTER);
        errorView.setBackgroundColor(Color.WHITE);
        errorView.setPadding(dp(32), dp(32), dp(32), dp(32));
        errorView.setClickable(true);
        TextView message = new TextView(this);
        message.setText("📡\n\nCould not load Read and Reason.\nCheck your internet connection.\n");
        message.setTextSize(17);
        message.setTextColor(0xFF14201C);
        message.setGravity(Gravity.CENTER);
        Button retry = new Button(this);
        retry.setText("Try again");
        retry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { reload(); }
        });
        errorView.addView(message);
        errorView.addView(retry, new LinearLayout.LayoutParams(-2, -2));
        errorView.setVisibility(View.GONE);
        root.addView(errorView, new FrameLayout.LayoutParams(-1, -1));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        root.addView(bar, new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP));

        // Floating refresh button, above the website's bottom menu.
        FrameLayout button = new FrameLayout(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(GREEN);
        button.setBackground(circle);
        button.setElevation(dp(6));
        refresh = new TextView(this);
        refresh.setText("↻");
        refresh.setTextSize(26);
        refresh.setTextColor(Color.WHITE);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription("Refresh");
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { reload(); }
        });
        spinner = new ProgressBar(this);
        spinner.getIndeterminateDrawable().setTint(Color.WHITE);
        spinner.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.addView(refresh, new FrameLayout.LayoutParams(-1, -1));
        button.addView(spinner, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.BOTTOM | Gravity.END);
        at.setMargins(0, 0, dp(16), dp(88));
        root.addView(button, at);

        setContentView(root);
        if (state == null || web.restoreState(state) == null) {
            startLoading();
            web.loadUrl(HOME);
        } else {
            stopLoading();
        }
    }

    /** Fetches the latest version from the server. Ignored while a load is running. */
    private void reload() {
        if (loading) return;
        startLoading();
        web.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);
        if (failed || web.getUrl() == null) web.loadUrl(lastUrl); else web.reload();
    }

    private void startLoading() {
        loading = true;
        refresh.setEnabled(false);
        refresh.setVisibility(View.INVISIBLE);
        spinner.setVisibility(View.VISIBLE);
        bar.setProgress(5);
        bar.setVisibility(View.VISIBLE);
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, 30000);
    }

    private void stopLoading() {
        loading = false;
        handler.removeCallbacks(timeout);
        refresh.setEnabled(true);
        refresh.setVisibility(View.VISIBLE);
        spinner.setVisibility(View.GONE);
        bar.setVisibility(View.GONE);
        web.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT);
    }

    private void showError() {
        failed = true;
        errorView.setVisibility(View.VISIBLE);
        stopLoading();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(timeout);
        web.destroy();
        super.onDestroy();
    }
}
