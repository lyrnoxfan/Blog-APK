package com.lyrnox.blog;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ProgressBar;

import com.lyrnox.blog.net.Auth;
import com.lyrnox.blog.util.EdgeToEdge;

/**
 * lyrnox 博客的 Android 壳：
 * - WebView 直接加载 https://blog.lyrnox.com（在线版，不改动网站任何代码）
 * - 启动时用内置密码自动登录密码网关，Cookie 写入 WebView
 * - 顶部菜单：🏠 首页 / ✍️ 写文章（原生离线编辑器）/ ↻ 刷新
 * - 站外链接调起系统浏览器；支持网页端的图片文件选择
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = Auth.SITE + "/";
    private static final int FILE_CHOOSER_REQUEST = 1001;
    // WebView 缓存版本：+1 即在升级后强制清一次缓存，避免旧版页面/样式残留
    private static final int WEBVIEW_CACHE_VERSION = 1;

    private WebView webView;
    private ProgressBar progressBar;
    private ValueCallback<Uri[]> filePathCallback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    // 登录页自动提交（防循环）与历史清理
    private int loginSubmitAttempts = 0;
    private long lastLoginSubmitTime = 0;
    private boolean loginSeenInHistory = false;
    private android.window.OnBackInvokedCallback backCallback;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        EdgeToEdge.apply(this);

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);

        // 悬浮 Dock 按钮（顶栏已改为玻璃拟态展示条）
        Button dockHome = findViewById(R.id.dock_home);
        Button dockWrite = findViewById(R.id.dock_write);
        Button dockRefresh = findViewById(R.id.dock_refresh);

        progressBar = findViewById(R.id.progress);
        webView = findViewById(R.id.webview);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        dockHome.setOnClickListener(v -> webView.loadUrl(HOME_URL));
        dockWrite.setOnClickListener(v ->
                startActivity(new Intent(this, DraftListActivity.class)));
        // 强制刷新：绕过 WebView 缓存拿最新版，再恢复默认缓存策略
        dockRefresh.setOnClickListener(v -> {
            webView.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);
            webView.reload();
            mainHandler.postDelayed(
                    () -> webView.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT),
                    1500);
        });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        // App 升级后清一次 WebView 缓存（不碰 Cookie/DOM，不会掉登录）
        SharedPreferences prefs = getSharedPreferences("blog_prefs", MODE_PRIVATE);
        if (prefs.getInt("webview_cache_version", 0) != WEBVIEW_CACHE_VERSION) {
            webView.clearCache(true);
            prefs.edit().putInt("webview_cache_version", WEBVIEW_CACHE_VERSION).apply();
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost();
                if (host == null) return false;
                // 站内（含评论区 pl.lyrnox.com）留在 WebView，站外调起系统浏览器
                if (host.equals("blog.lyrnox.com") || host.endsWith(".lyrnox.com")) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (ActivityNotFoundException ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                // 登录页兜底：原生登录失败时自动填密码提交（限 2 次防循环）；
                // 登录成功后若历史里混入了登录页，清掉它，返回键不再落到密码页
                view.evaluateJavascript(
                        "(function(){return !!document.getElementById('password');})();",
                        hasLogin -> {
                            if ("true".equals(hasLogin)) {
                                loginSeenInHistory = true;
                                long now = System.currentTimeMillis();
                                if (loginSubmitAttempts < 2 && now - lastLoginSubmitTime > 2000) {
                                    loginSubmitAttempts++;
                                    lastLoginSubmitTime = now;
                                    view.evaluateJavascript(
                                            "(function(){var p=document.getElementById('password');" +
                                            "if(p){p.value='" + Auth.SITE_PASSWORD + "';" +
                                            "var f=p.form;if(f)f.submit();}})();",
                                            null);
                                }
                            } else if (loginSeenInHistory
                                    && view.copyBackForwardList().getCurrentIndex() <= 1) {
                                loginSeenInHistory = false;
                                loginSubmitAttempts = 0;
                                view.clearHistory();
                            }
                        });
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress < 100) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), FILE_CHOOSER_REQUEST);
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        registerBackCallback();

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {            // 先原生登录拿 Cookie，再进站；失败就直接加载，靠密码页兜底
            progressBar.setVisibility(View.VISIBLE);
            new Thread(() -> {
                String cookie = Auth.loginAndGetCookie();
                mainHandler.post(() -> {
                    if (cookie != null) {
                        CookieManager.getInstance().setCookie(Auth.SITE, cookie + "; Path=/; Secure");
                        CookieManager.getInstance().flush();
                    }
                    webView.loadUrl(HOME_URL);
                });
            }).start();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && filePathCallback != null) {
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        // API 33 以下走这里；33+ 走 OnBackInvokedCallback（onBackPressed 重写已是死代码）
        handleBackPress();
    }

    private void handleBackPress() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            finish();
        }
    }

    private void registerBackCallback() {
        if (android.os.Build.VERSION.SDK_INT
                >= android.os.Build.VERSION_CODES.TIRAMISU) {
            backCallback = this::handleBackPress;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    private void unregisterBackCallback() {
        if (android.os.Build.VERSION.SDK_INT
                        >= android.os.Build.VERSION_CODES.TIRAMISU
                && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        webView.onResume();
    }

    @Override
    protected void onDestroy() {
        unregisterBackCallback();
        webView.destroy();
        super.onDestroy();
    }
}
