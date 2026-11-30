package com.tasnim.office;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.Window;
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
import android.widget.LinearLayout;
import android.graphics.Color;

public class MainActivity extends Activity {
    private static final String HOME_URL = "https://tasnim-office-system.vercel.app";
    private WebView webView;
    private ProgressBar progress;
    private FrameLayout offlinePanel;
    private ValueCallback<Uri[]> fileCallback;
    private SharedPreferences preferences;
    private Button themeButton;
    private boolean darkMode;
    private static final int FILE_CHOOSER_REQUEST = 7101;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(16, 29, 54));
        getWindow().setNavigationBarColor(Color.rgb(16, 29, 54));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        preferences = getSharedPreferences("tasnim_settings", MODE_PRIVATE);
        darkMode = preferences.getBoolean("dark_mode", false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        toolbar.setPadding(16, 0, 12, 0);
        toolbar.setBackgroundColor(Color.rgb(16, 29, 54));
        TextView appTitle = new TextView(this);
        appTitle.setText("تسنيم للمحاسبة");
        appTitle.setTextColor(Color.WHITE);
        appTitle.setTextSize(17);
        appTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        toolbar.addView(appTitle, new LinearLayout.LayoutParams(0, dp(52), 1));
        themeButton = new Button(this);
        themeButton.setText(darkMode ? "☀ الوضع النهاري" : "☾ الوضع الليلي");
        themeButton.setTextSize(12);
        themeButton.setTextColor(Color.WHITE);
        themeButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(37, 112, 130)));
        themeButton.setOnClickListener(v -> {
            darkMode = !darkMode;
            preferences.edit().putBoolean("dark_mode", darkMode).apply();
            applyDarkMode();
        });
        toolbar.addView(themeButton, new LinearLayout.LayoutParams(-2, dp(42)));
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(52)));

        FrameLayout content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        webView = new WebView(this);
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

        content.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        content.addView(progress, new FrameLayout.LayoutParams(-1, 5));
        content.addView(offlinePanel, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        applyDarkMode();

        if (savedInstanceState != null) webView.restoreState(savedInstanceState);
        else webView.loadUrl(HOME_URL);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void applyDarkMode() {
        if (webView != null && android.os.Build.VERSION.SDK_INT >= 29) {
            WebSettings settings = webView.getSettings();
            settings.setForceDark(darkMode ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                settings.setAlgorithmicDarkeningAllowed(darkMode);
            }
        }
        if (themeButton != null) {
            themeButton.setText(darkMode ? "☀ الوضع النهاري" : "☾ الوضع الليلي");
        }
        int barColor = darkMode ? Color.rgb(10, 16, 28) : Color.rgb(16, 29, 54);
        getWindow().setStatusBarColor(barColor);
        getWindow().setNavigationBarColor(barColor);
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
        webView.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("الخروج من تسنيم")
            .setMessage("هل تريد إغلاق التطبيق؟")
            .setNegativeButton("البقاء في التطبيق", (dialog, which) -> dialog.dismiss())
            .setPositiveButton("خروج", (dialog, which) -> finish())
            .show();
    }

    @Override
    protected void onDestroy() {
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }
}
