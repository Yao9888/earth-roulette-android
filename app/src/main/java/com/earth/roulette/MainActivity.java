package com.earth.roulette;
import android.app.Activity;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;

public class MainActivity extends Activity {
    private WebView web;
    private String lightCss;

    private boolean isNight() {
        return (getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private String loadLightCss() {
        if (lightCss != null) return lightCss;
        try (InputStream in = getAssets().open("light.css");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            lightCss = out.toString("UTF-8");
        } catch (IOException e) { lightCss = ""; }
        return lightCss;
    }

    // 白天注入苹果风浅色覆盖；黑夜移除覆盖、沿用原配色。幂等，可重复调用。
    private void applyTheme() {
        boolean night = isNight();
        web.setBackgroundColor(Color.parseColor(night ? "#050914" : "#ffffff"));
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor(night ? "#050914" : "#ffffff"));
        w.setNavigationBarColor(Color.parseColor(night ? "#050914" : "#ffffff"));
        int vis = w.getDecorView().getSystemUiVisibility();
        if (night) vis &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        else vis |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        w.getDecorView().setSystemUiVisibility(vis);
        String js;
        if (night) {
            js = "(function(){document.documentElement.classList.remove('earth-light');"
               + "var e=document.getElementById('earth-light-css');if(e)e.remove();})()";
        } else {
            js = "(function(){var e=document.getElementById('earth-light-css');"
               + "if(!e){e=document.createElement('style');e.id='earth-light-css';"
               + "(document.head||document.documentElement).appendChild(e);}"
               + "e.textContent=" + JSONObject.quote(loadLightCss()) + ";"
               + "document.documentElement.classList.add('earth-light');})()";
        }
        web.evaluateJavascript(js, null);
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        applyTheme(); // manifest 已声明 configChanges=uiMode，不重建、不丢状态，实时跟随
    }

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor(isNight() ? "#050914" : "#ffffff"));
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setBuiltInZoomControls(false);
        ws.setSupportZoom(false);
        ws.setDisplayZoomControls(false);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebView.setWebContentsDebuggingEnabled(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return handleUrl(req.getUrl().toString());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return handleUrl(url);
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap fav) {
                applyTheme();
            }
            @Override public void onPageFinished(WebView v, String url) {
                applyTheme();
            }
        });
        setContentView(web);
        if (s != null) web.restoreState(s);
        else web.loadUrl("file:///android_asset/EarthBox.html");
    }

    private boolean handleUrl(String url) {
        if (url == null) return true;
        if (url.startsWith("file:///android_asset/") || url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:")) return false;
        openExternal(url);
        return true; // never open external links inside WebView
    }

    private void openExternal(String url) {
        Uri uri = Uri.parse(url);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        // Bilibili: prefer app via package-targeted VIEW, then bilibili:// scheme, then browser
        if (host.contains("bilibili.com") || host.equals("b23.tv")) {
            if (tryIntent(new Intent(Intent.ACTION_VIEW, uri).setPackage("tv.danmaku.bili"))) return;
            String bv = extractBv(url);
            if (bv != null && tryIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("bilibili://video/" + bv)))) return;
            if (host.contains("search.bilibili.com")) {
                String kw = uri.getQueryParameter("keyword");
                if (kw != null && tryIntent(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("bilibili://search?keyword=" + Uri.encode(kw))))) return;
            }
            openBrowser(uri); return;
        }
        // YouTube: prefer app, then vnd.youtube scheme, then browser
        if (host.contains("youtube.com") || host.equals("youtu.be") || host.contains("youtube-nocookie.com")) {
            if (tryIntent(new Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.youtube"))) return;
            String vid = uri.getQueryParameter("v");
            if (vid == null && host.equals("youtu.be")) vid = uri.getLastPathSegment();
            if (vid != null && tryIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:" + vid)))) return;
            openBrowser(uri); return;
        }
        openBrowser(uri);
    }

    private String extractBv(String url) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("BV[0-9A-Za-z]{10}").matcher(url);
        return m.find() ? m.group() : null;
    }
    private boolean tryIntent(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); return true; }
        catch (ActivityNotFoundException | SecurityException e) { return false; }
    }
    private void openBrowser(Uri uri) {
        if (!tryIntent(new Intent(Intent.ACTION_VIEW, uri)))
            Toast.makeText(this, "没有可打开此链接的应用", Toast.LENGTH_SHORT).show();
    }

    @Override public void onBackPressed() {
        // Let page close its own panels first if it exposes a hook; else WebView history; else exit
        web.evaluateJavascript("(function(){try{if(window.__earthBack&&window.__earthBack())return 'handled';}catch(e){}return '';})()",
            v -> {
                if (v != null && v.contains("handled")) return;
                if (web.canGoBack()) web.goBack(); else finish();
            });
    }
    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); web.saveState(o); }
    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); applyTheme(); }
    @Override protected void onDestroy() { if (web != null) { web.destroy(); } super.onDestroy(); }
}
