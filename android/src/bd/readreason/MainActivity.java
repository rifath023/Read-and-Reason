package bd.readreason;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import java.io.*;

public class MainActivity extends Activity {
    // Used when no website address is built in: serves the files packed inside the app.
    private static final String LOCAL = "https://app.invalid/";
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String url = LOCAL;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("site_url.txt"), "UTF-8"));
            String line = r.readLine();
            r.close();
            if (line != null && line.startsWith("https://")) url = line.trim();
        } catch (IOException ignored) { }
        final String home = url;

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);   // quiz history
        web.getSettings().setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String link) {
                if (link.startsWith(home)) return false;
                if (link.startsWith("http")) {          // newspaper links open in the browser
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }
                    catch (ActivityNotFoundException ignored) { }
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                String link = req.getUrl().toString();
                if (!link.startsWith(LOCAL)) return null;
                String path = req.getUrl().getPath().substring(1);
                if (path.length() == 0) path = "index.html";
                String type = path.endsWith(".html") ? "text/html" : "application/json";
                try {
                    return new WebResourceResponse(type, "UTF-8", getAssets().open("site/" + path));
                } catch (IOException e) {
                    return new WebResourceResponse(type, "UTF-8", 404, "Not found", null,
                            new ByteArrayInputStream(new byte[0]));
                }
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (!req.isForMainFrame()) return;
                v.loadDataWithBaseURL(home, "<meta name=viewport content='width=device-width'>"
                        + "<p>Could not connect. Check your internet.</p><a href='" + home + "'>Try again</a>",
                        "text/html", "UTF-8", null);
            }
        });
        getWindow().setStatusBarColor(0xFF06402D);   // matches the site header
        setContentView(web);
        if (state == null || web.restoreState(state) == null) web.loadUrl(home);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
