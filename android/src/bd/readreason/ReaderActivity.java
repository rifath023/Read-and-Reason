package bd.readreason;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;

/** Opens the newspaper's own page inside the app, so the reader never loses their quiz. */
public class ReaderActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF06402D);
        float d = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView back = new TextView(this);
        back.setText("←  Back to quiz   ·   " + getIntent().getData().getHost());
        back.setTextSize(16);
        back.setTextColor(0xFFFFFFFF);
        back.setBackgroundColor(0xFF0B7A55);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding((int) (16 * d), (int) (14 * d), (int) (16 * d), (int) (14 * d));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return !"https".equals(req.getUrl().getScheme());   // block app and ad deep links
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p);
                bar.setVisibility(p == 100 ? View.GONE : View.VISIBLE);
            }
        });

        root.addView(back);
        root.addView(bar, new LinearLayout.LayoutParams(-1, (int) (4 * d)));
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        web.loadUrl(getIntent().getData().toString());
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
