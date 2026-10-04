package com.lyrnox.blog;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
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
import android.widget.ProgressBar;
import android.widget.Toolbar;

import com.lyrnox.blog.net.Auth;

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

    private WebView webView;
    private ProgressBar progressBar;
    private ValueCallback<Uri[]> filePathCallback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    /** 原生 POST 登录失败时的兜底：只自动填一次密码页 */
    private boolean jsAutoLoginDone = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);

        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle("lyrnox 的博客 ♡");
        toolbar.inflateMenu(R.menu.main_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_home) {
                webView.loadUrl(HOME_URL);
                return true;
            } else if (id == R.id.action_write) {
                // 原生离线写作：本地 SQLite 存草稿，有网自动同步
                startActivity(new Intent(this, DraftListActivity.class));
                return true;
            } else if (id == R.id.action_refresh) {
                webView.reload();
                return true;
            }
            return false;
        });

        progressBar = findViewById(R.id.progress);
        webView = findViewById(R.id.webview);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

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
                // 兜底：如果原生登录没成功导致密码页出现，自动填密码提交一次
                if (!jsAutoLoginDone) {
                    jsAutoLoginDone = true;
                    view.evaluateJavascript(
                            "(function(){var p=document.getElementById('password');" +
                            "if(p&&!document.cookie.includes('" + Auth.COOKIE_NAME + "')){" +
                            "p.value='" + Auth.SITE_PASSWORD + "';" +
                            "var f=p.form;if(f)f.submit();}})();",
                            null);
                }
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

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            // 先原生登录拿 Cookie，再进站；失败就直接加载，靠密码页兜底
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
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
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
        webView.destroy();
        super.onDestroy();
    }
}
