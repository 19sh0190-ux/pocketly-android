package com.sh0190ux.smartbuyer;

import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    // Keep this in sync with the <meta name="pocketly-build"> tag in index.html.
    private static final String BUILD_MARKER = "1.6";

    // Runs in the page once it is no longer loading.
    // - Returns "loading" while the document is still parsing.
    // - Returns "ok" when the current build's index.html is active.
    // - Returns "stale" when an older page is loaded (for example, one served
    //   from a service-worker cache left behind by an earlier app version).
    // In every case it removes any leftover service worker and Cache Storage
    // entries, since the Android shell does not need offline web caching.
    private static final String CHECK_PAGE_JS =
        "(function(){try{" +
        "var d=document;" +
        "if(d.readyState==='loading')return 'loading';" +
        "var m=d.querySelector('meta[name=\"pocketly-build\"]');" +
        "var current=!!m&&m.getAttribute('content')==='" + BUILD_MARKER + "';" +
        "try{" +
        "var regs='serviceWorker' in navigator?navigator.serviceWorker.getRegistrations():Promise.resolve([]);" +
        "var keys='caches' in window?caches.keys():Promise.resolve([]);" +
        "Promise.all([regs,keys]).then(function(r){" +
        "var registrations=r[0]||[],cacheKeys=r[1]||[];" +
        "if(!registrations.length&&!cacheKeys.length)return;" +
        "Promise.all(registrations.map(function(x){return x.unregister();})).then(function(){" +
        "return 'caches' in window?Promise.all(cacheKeys.map(function(k){return caches.delete(k);})):null;" +
        "});" +
        "}).catch(function(){});" +
        "}catch(e){}" +
        "return current?'ok':'stale';" +
        "}catch(e){return 'ok';}})()";

    private int reloadsPerformed = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Pocketly ships its own in-app light/dark themes. Keep the native
        // shell in light mode so no Android skin (MIUI/HyperOS, One UI, etc.)
        // or Android 13+ WebView can algorithmically darken the page when the
        // user has chosen light mode. Dark mode still works through the in-app
        // toggle, which only changes CSS.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);

        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        WebView webView = getBridge().getWebView();

        // Older app versions registered a service worker inside the Android
        // shell, and WebView keeps both its HTTP cache and that worker's cache
        // across APK updates. That could keep an outdated index.html (with the
        // old, broken light-mode styles) on screen even after updating.
        webView.clearCache(true);

        // Opt out of WebView force dark at every level available, including
        // older WebView versions that predate the algorithmic-darkening API.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            webView.setForceDarkAllowed(false);
        }
        WebSettings settings = webView.getSettings();
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false);
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(settings, WebSettingsCompat.FORCE_DARK_OFF);
        }
        webView.setBackgroundColor(Color.WHITE);

        // Check the loaded page a few times as it settles. If it is not the
        // current build, remove stale workers/caches, drop the HTTP cache and
        // reload once so the bundled index.html takes over.
        long[] checkDelaysMs = { 2000L, 5000L, 10000L };
        for (long delay : checkDelaysMs) {
            webView.postDelayed(() -> verifyLoadedPage(webView), delay);
        }
    }

    private void verifyLoadedPage(WebView webView) {
        if (webView == null || isFinishing() || isDestroyed()) return;
        webView.evaluateJavascript(CHECK_PAGE_JS, result -> {
            if (result == null || !result.contains("stale")) return;
            if (reloadsPerformed >= 2 || isFinishing() || isDestroyed()) return;
            reloadsPerformed++;
            webView.clearCache(true);
            webView.reload();
        });
    }
}
