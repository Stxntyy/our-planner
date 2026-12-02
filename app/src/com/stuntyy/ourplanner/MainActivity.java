package com.stuntyy.ourplanner;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;
import java.io.File;
import java.net.HttpURLConnection;
import java.net.URL;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private static final String HOST = "planner.stuntyy.com";
    private static final String HOME = "https://" + HOST + "/";
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor("#063047"));
        w.setNavigationBarColor(Color.parseColor("#041726"));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#041726"));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
        s.setUserAgentString(s.getUserAgentString() + " OurPlannerApp/1.1");
        CookieManager.getInstance().setAcceptCookie(true);

        web.addJavascriptInterface(new Bridge(), "OPApp");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return openOutside(req.getUrl());
            }
            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) loadBundled();
            }
            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return openOutside(Uri.parse(url));
            }
        });

        IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(done, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(done, f);

        if (state != null) web.restoreState(state);
        else web.loadUrl(HOME);
    }

    // ---- In-app updates from GitHub Releases ----
    private static final String REL = "https://github.com/Stxntyy/our-planner/releases/latest/download/";
    private boolean pendingInstall = false;
    private boolean askedNotify = false;
    private long dlId = -1;

    private int curCode() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }
    private String curName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }
    private void js(final String code) { runOnUiThread(() -> web.evaluateJavascript(code, null)); }
    private void msg(String t) { js("window.onAppMsg&&onAppMsg(" + JSONObject.quote(t) + ")"); }

    class Bridge {
        @JavascriptInterface public int version() { return curCode(); }
        @JavascriptInterface public void check() {
            new Thread(() -> {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(REL + "version.json?t=" + System.currentTimeMillis()).openConnection();
                    c.setInstanceFollowRedirects(true); c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    if (c.getResponseCode() != 200) return;
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    try (InputStream in = c.getInputStream()) { byte[] buf = new byte[4096]; int n; while ((n = in.read(buf)) > 0) b.write(buf, 0, n); }
                    JSONObject v = new JSONObject(b.toString("UTF-8"));
                    JSONObject o = new JSONObject();
                    o.put("code", v.optInt("code")); o.put("name", v.optString("name"));
                    o.put("cur", curCode()); o.put("curName", curName());
                    js("window.onAppUpdate&&onAppUpdate(" + o + ")");
                } catch (Exception e) {
                    try { JSONObject o = new JSONObject(); o.put("code", 0); o.put("cur", curCode()); o.put("curName", curName()); js("window.onAppUpdate&&onAppUpdate(" + o + ")"); } catch (Exception ignored) {}
                }
            }).start();
        }
        @JavascriptInterface public void setAlarms(String json) {
            Reminders.save(MainActivity.this, json);
            if (Build.VERSION.SDK_INT >= 33 && !askedNotify && json.length() > 2
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                askedNotify = true;
                runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7));
            }
        }
        @JavascriptInterface public void install() { runOnUiThread(MainActivity.this::startUpdate); }
    }

    private void startUpdate() {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            pendingInstall = true;
            msg("Allow Our Planner to install updates, then come back");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        pendingInstall = false;
        try {
            File old = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "OurPlanner-update.apk");
            if (old.exists()) old.delete();
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(REL + "OurPlanner.apk"));
            r.setTitle("Our Planner update");
            r.setMimeType("application/vnd.android.package-archive");
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
            r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "OurPlanner-update.apk");
            dlId = dm.enqueue(r);
        } catch (Exception e) { msg("Couldn't start the update"); }
    }

    private final BroadcastReceiver done = new BroadcastReceiver() {
        @Override public void onReceive(Context ctx, Intent in) {
            long id = in.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (id != dlId) return;
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            Uri u = dm.getUriForDownloadedFile(id);
            if (u == null) { msg("Update download failed"); return; }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception e) { msg("Couldn't open the installer"); }
        }
    };

    /** No signal: open the copy of the app built into the APK (same origin, so saved data still shows). */
    private boolean usedBundle = false;
    private void loadBundled() {
        if (usedBundle) return;
        usedBundle = true;
        try (InputStream in = getAssets().open("index.html")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            web.loadDataWithBaseURL(HOME, b.toString("UTF-8"), "text/html", "UTF-8", HOME);
        } catch (Exception e) { /* keep the error page */ }
    }

    /** Links to other sites (Google Calendar, Maps, stores) open in their own app or the browser. */
    private boolean openOutside(Uri u) {
        String host = u.getHost();
        if (host != null && host.equalsIgnoreCase(HOST)) return false;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, u);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) { /* nothing can open it */ }
        return true;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume(); web.onResume();
        if (pendingInstall && (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls())) startUpdate();
    }

    @Override
    protected void onPause() { web.onPause(); CookieManager.getInstance().flush(); super.onPause(); }

    @Override
    protected void onDestroy() { try { unregisterReceiver(done); } catch (Exception ignored) {} web.destroy(); super.onDestroy(); }
}
