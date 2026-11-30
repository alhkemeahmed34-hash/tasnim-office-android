package com.tasnim.office;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Button;
import android.graphics.Color;

import java.util.Calendar;
import org.json.JSONObject;
import android.view.MotionEvent;

public class MainActivity extends Activity {
    private static final String HOME_URL = "https://tasnim-office-system.vercel.app";
    private WebView webView;
    private ProgressBar progress;
    private FrameLayout offlinePanel;
    private ValueCallback<Uri[]> fileCallback;
    private boolean darkMode;
    private boolean backAtHome = false;
    private boolean receiverRegistered = false;
    private static final int FILE_CHOOSER_REQUEST = 7101;

    private final BroadcastReceiver clockReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateAutomaticTheme();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        updateAutomaticTheme();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.WHITE);

        webView = new WebView(this);
        webView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) backAtHome = false;
            return false;
        });
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setIndeterminate(false);
        offlinePanel = makeOfflinePanel();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return routeUrl(request.getUrl());
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showOffline();
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, android.webkit.WebResourceResponse response) {
                if (request.isForMainFrame() && response.getStatusCode() >= 500) showOffline();
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                showOffline();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                offlinePanel.setVisibility(View.GONE);
                webView.setVisibility(View.VISIBLE);
                progress.setVisibility(View.GONE);
                installSpaBackSupport();
                applyWebTheme();
                if (HOME_URL.equals(url)) backAtHome = true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = params.createIntent();
                try {
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                } catch (ActivityNotFoundException ex) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            try {
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                request.setMimeType(mimeType);
                String cookies = CookieManager.getInstance().getCookie(url);
                if (cookies != null) request.addRequestHeader("Cookie", cookies);
                request.addRequestHeader("User-Agent", userAgent);
                request.setTitle("تنزيل ملف من تسنيم");
                request.setDescription("جارٍ تنزيل الملف");
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Tasnim-" + System.currentTimeMillis());
                ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(request);
            } catch (Exception ignored) { }
        });

        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(progress, new FrameLayout.LayoutParams(-1, dp(3), android.view.Gravity.TOP));
        root.addView(offlinePanel, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        if (savedInstanceState != null) {
            if (webView.restoreState(savedInstanceState) == null) webView.loadUrl(HOME_URL);
        } else {
            webView.loadUrl(HOME_URL);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    // Automatic local-phone schedule: dark from 6:00 PM to 5:59 AM.
    private void updateAutomaticTheme() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        boolean shouldBeDark = hour >= 18 || hour < 6;
        if (darkMode != shouldBeDark) {
            darkMode = shouldBeDark;
            applyWebTheme();
        } else {
            darkMode = shouldBeDark;
            updateSystemBars();
        }
    }

    private void applyWebTheme() {
        if (webView != null) {
            WebSettings settings = webView.getSettings();
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                settings.setForceDark(darkMode ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
                if (android.os.Build.VERSION.SDK_INT >= 33) settings.setAlgorithmicDarkeningAllowed(false);
            }
            String css = darkMode
                ? "html,body{background:#0b1220!important;color:#e5e7eb!important;color-scheme:dark!important;}" +
                  "body{background:#0b1220!important;}" +
                  "body *{border-color:#334155!important;}" +
                  ".bg-white,.bg-gray-50,.bg-gray-100,.bg-slate-50,.bg-slate-100,.bg-neutral-50,.bg-neutral-100,.bg-zinc-50,.bg-zinc-100{background-color:#172235!important;}" +
                  "[class~='text-slate-900'],[class~='text-slate-800'],[class~='text-gray-900'],[class~='text-gray-800'],[class~='text-neutral-900'],[class~='text-zinc-900']{color:#e5e7eb!important;}" +
                  "input,textarea,select{background:#111c2e!important;color:#f8fafc!important;border-color:#475569!important;color-scheme:dark!important;}" +
                  "table,thead,tbody,tr{background-color:#111c2e!important;color:#e2e8f0!important;}" +
                  "img,video,canvas,svg{filter:none!important;}"
                : "html,body{background:#ffffff!important;color:#172033!important;color-scheme:light!important;}" +
                  "input,textarea,select{color-scheme:light!important;}";
            String js = "(function(){try{" +
                "var old=document.getElementById('tasnim-auto-theme');if(old)old.remove();" +
                "var s=document.createElement('style');s.id='tasnim-auto-theme';s.textContent=" +
                JSONObject.quote(css) + ";document.head.appendChild(s);" +
                "document.documentElement.classList.toggle('dark'," + darkMode + ");" +
                "}catch(e){}})();";
            webView.evaluateJavascript(js, null);
        }
        updateSystemBars();
    }

    private void updateSystemBars() {
        int bar = darkMode ? Color.rgb(12, 20, 36) : Color.WHITE;
        getWindow().setStatusBarColor(bar);
        getWindow().setNavigationBarColor(bar);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            getWindow().getDecorView().setSystemUiVisibility(darkMode ? 0 :
                (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }
    }

    // Adds a harmless history entry so Android Back is routed through SPA popstate
    // instead of immediately asking to close the app on client-side screens.
    private void installSpaBackSupport() {
        String js = "(function(){try{" +
            "if(!window.__tasnimBackInstalled){" +
            "window.__tasnimBackInstalled=true;" +
            "history.pushState({__tasnimAndroidRoot:true},'',location.href);" +
            "window.addEventListener('popstate',function(){setTimeout(function(){" +
            "try{history.pushState({__tasnimAndroidRoot:true},'',location.href);}catch(e){}" +
            "},80);});" +
            "}" +
            "}catch(e){}})();";
        webView.evaluateJavascript(js, null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAutomaticTheme();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_TIME_TICK);
            filter.addAction(Intent.ACTION_TIME_CHANGED);
            filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            registerReceiver(clockReceiver, filter);
            receiverRegistered = true;
        }
    }

    @Override
    protected void onPause() {
        if (receiverRegistered) {
            unregisterReceiver(clockReceiver);
            receiverRegistered = false;
        }
        super.onPause();
    }

    private boolean routeUrl(Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme();
        String host = uri.getHost() == null ? "" : uri.getHost();
        if ("https".equalsIgnoreCase(scheme) &&
            (host.equals("tasnim-office-system.vercel.app") || host.equals("ecldmphkqxqicwirbbsy.supabase.co"))) {
            return false;
        }
        if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme) ||
            "tel".equalsIgnoreCase(scheme) || "mailto".equalsIgnoreCase(scheme) ||
            "geo".equalsIgnoreCase(scheme)) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
            catch (ActivityNotFoundException ignored) { }
            return true;
        }
        return true;
    }

    private FrameLayout makeOfflinePanel() {
        FrameLayout panel = new FrameLayout(this);
        panel.setBackgroundColor(Color.rgb(248, 250, 252));
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        box.setPadding(36, 36, 36, 36);
        TextView title = new TextView(this);
        title.setText("تعذر الاتصال بنظام تسنيم");
        title.setTextColor(Color.rgb(16, 29, 54));
        title.setTextSize(22);
        title.setGravity(android.view.Gravity.CENTER);
        TextView message = new TextView(this);
        message.setText("تأكد من اتصال الإنترنت ثم حاول مرة أخرى.");
        message.setTextColor(Color.DKGRAY);
        message.setTextSize(16);
        message.setGravity(android.view.Gravity.CENTER);
        message.setPadding(0, 16, 0, 24);
        Button retry = new Button(this);
        retry.setText("إعادة المحاولة");
        retry.setOnClickListener(v -> {
            panel.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            progress.setVisibility(View.VISIBLE);
            webView.loadUrl(HOME_URL);
        });
        box.addView(title);
        box.addView(message);
        box.addView(retry);
        panel.addView(box, new FrameLayout.LayoutParams(-1, -1));
        panel.setVisibility(View.GONE);
        return panel;
    }

    private void showOffline() {
        runOnUiThread(() -> {
            webView.setVisibility(View.GONE);
            progress.setVisibility(View.GONE);
            offlinePanel.setVisibility(View.VISIBLE);
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && fileCallback != null) {
            Uri[] result = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView == null) {
            showExitDialog();
            return;
        }
        // Keep signed-out users on the login page; do not expose the previous session.
        webView.evaluateJavascript(
            "(function(){return !!document.querySelector('input[type=email],input[autocomplete=username],form input[type=password]') && !!document.querySelector('button[type=submit],input[type=submit]');})()",
            value -> {
                if ("true".equals(value)) {
                    webView.clearHistory();
                    backAtHome = true;
                    return;
                }
                if (!backAtHome) {
                    backAtHome = true;
                    webView.loadUrl(HOME_URL);
                    return;
                }
                showExitDialog();
            }
        );
    }

    private void showExitDialog() {
        new AlertDialog.Builder(this)
            .setTitle("الخروج من تسنيم")
            .setMessage("هل تريد إغلاق التطبيق؟")
            .setNegativeButton("البقاء في التطبيق", (dialog, which) -> dialog.dismiss())
            .setPositiveButton("خروج", (dialog, which) -> finish())
            .show();
    }

    @Override
    protected void onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(clockReceiver);
            receiverRegistered = false;
        }
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }
}