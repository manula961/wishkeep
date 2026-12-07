package com.wishkeep.app;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.util.Collections;

/** User-visible first-party authentication, deliberately without a native JavaScript bridge. */
public final class AccountLoginActivity extends Activity {
    private static final String LAB = "https://www.hoyolab.com/home";
    private static final String ACCOUNT = "https://account.hoyoverse.com/";
    private static final String GENSHIN = "https://genshin.hoyoverse.com/en/gift";
    public static final String EXTRA_WISH_ACCESS = "wishkeep_wish_access";
    private WebView browser;
    private TextView address, status;
    private Button connect;
    private boolean closing;
    private boolean wishAccess;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        wishAccess = getIntent() != null && getIntent().getBooleanExtra(EXTRA_WISH_ACCESS, false);
        getWindow().setStatusBarColor(Color.rgb(248,245,237));
        getWindow().setNavigationBarColor(Color.rgb(248,245,237));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(248,245,237));
        LinearLayout heading = row();
        Button cancel = button("Cancel");
        cancel.setOnClickListener(v -> finish());
        heading.addView(cancel, new LinearLayout.LayoutParams(-2, dp(48)));
        TextView title = text(wishAccess ? "Connect automatic wishes" : "Connect HoYoLAB", 18);
        title.setTypeface(android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD));
        title.setGravity(android.view.Gravity.CENTER_VERTICAL);
        heading.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(heading);
        TextView explanation = text(wishAccess
                ? "Sign in on the official Genshin page, then tap Connect. You do not need to redeem a code. Wishkeep verifies wish access and starts importing when this session supports it."
                : "Sign in on HoYoLAB’s own page, then connect. Supported account data and authorized wish history refresh automatically. Use Genshin sign-in below if additional wish access is needed.", 12);
        explanation.setPadding(dp(16), dp(4), dp(16), dp(8));
        root.addView(explanation);
        address = text(wishAccess ? "genshin.hoyoverse.com" : "www.hoyolab.com", 12);
        address.setPadding(dp(16), dp(6), dp(16), dp(6));
        address.setTextColor(Color.rgb(36,104,79));
        address.setBackgroundColor(Color.rgb(231,239,229));
        root.addView(address);
        browser = new WebView(this);
        WebView.setWebContentsDebuggingEnabled(false);
        browser.setBackgroundColor(Color.WHITE);
        WebSettings settings = browser.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setSaveFormData(false);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSafeBrowsingEnabled(true);
        browser.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(browser, true); // First-party SDK login can use an official account iframe.
        browser.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                if (LoginPolicy.allowedMainFrame(request.getUrl().toString())) return false;
                status.setText("This link leaves the supported sign-in pages. Use the account’s email sign-in on HoYoLAB, or return with the controls below.");
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request.isForMainFrame() && !LoginPolicy.allowedMainFrame(request.getUrl().toString()))
                    return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
                String scheme = request.getUrl().getScheme();
                if ("https".equalsIgnoreCase(scheme)) return null;
                if (!request.isForMainFrame() && ("data".equals(scheme) || "blob".equals(scheme))) return null;
                return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                if (!LoginPolicy.allowedMainFrame(url)) { view.stopLoading(); return; }
                String host = Uri.parse(url).getHost();
                address.setText("HTTPS · " + host);
                status.setText("Complete sign-in and any verification on the official page.");
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                status.setText("The sign-in page’s secure connection could not be verified. Check your network and device date.");
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) status.setText("The official page could not load. Check your connection, then choose an official sign-in page below to retry.");
            }
        });
        browser.setWebChromeClient(new WebChromeClient());
        // There is intentionally no addJavascriptInterface call anywhere in this Activity.
        root.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout routes = row();
        Button lab = button("HoYoLAB");
        lab.setOnClickListener(v -> browser.loadUrl(LAB));
        Button account = button("HoYoverse account");
        account.setOnClickListener(v -> {
            browser.loadUrl(ACCOUNT);
            status.setText("Use the same account. This optional page may provide the additional session needed for wish-history authorization.");
        });
        routes.addView(lab, new LinearLayout.LayoutParams(0, dp(44), 1));
        routes.addView(account, new LinearLayout.LayoutParams(0, dp(44), 1));
        root.addView(routes);
        Button genshin = button("Genshin sign-in for automatic wishes");
        genshin.setOnClickListener(v -> {
            browser.loadUrl(GENSHIN);
            status.setText("Sign in with the same account on the official Genshin page. No code redemption is needed. Then tap Connect to check wish access.");
        });
        root.addView(genshin, new LinearLayout.LayoutParams(-1, dp(44)));
        status = text("Preparing a private sign-in page…", 11);
        status.setPadding(dp(16), dp(3), dp(16), dp(6));
        status.setMinHeight(dp(38));
        root.addView(status);
        connect = button("Connect signed-in account");
        connect.setTextColor(Color.WHITE);
        connect.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(36,104,79)));
        connect.setOnClickListener(v -> connectSession());
        LinearLayout.LayoutParams submit = new LinearLayout.LayoutParams(-1, dp(52));
        submit.setMargins(dp(12), 0, dp(12), dp(8));
        root.addView(connect, submit);
        setContentView(root);
        // Clear only this app's transient WebView session, never the system browser or HoYoLAB app.
        cookies.removeAllCookies(removed -> {
            if (!closing && browser != null) {
                WebStorage.getInstance().deleteAllData();
                browser.loadUrl(wishAccess ? GENSHIN : LAB);
            }
        });
    }

    private void connectSession() {
        if (closing) return;
        try {
            CookieManager cookies = CookieManager.getInstance();
            String header = LoginPolicy.mergeCookies(cookies.getCookie("https://www.hoyolab.com/"),
                    cookies.getCookie("https://account.hoyoverse.com/"), cookies.getCookie("https://genshin.hoyoverse.com/"));
            if (header.isEmpty()) {
                status.setText("No supported signed-in session was found yet. Finish signing in on one of the official pages, then try Connect again.");
                return;
            }
            connect.setEnabled(false);
            if (!AccountController.get(this).acceptCookies(header)) {
                connect.setEnabled(true);
                status.setText("The account check is busy or still loading. Keep this sign-in page open, then tap Connect again when the current check finishes.");
                return;
            }
            finish(); // The main screen shows actual verification results, not a claimed successful login.
        } catch (IllegalArgumentException invalid) {
            connect.setEnabled(true);
            status.setText(invalid.getMessage());
        } catch (Exception unavailable) {
            connect.setEnabled(true);
            status.setText("The session could not be read. Close this page, reopen it, and sign in again.");
        }
    }

    @Override public void onBackPressed() {
        if (browser != null && browser.canGoBack()) browser.goBack(); else finish();
    }
    @Override public void finish() { closing = true; super.finish(); }
    @Override protected void onDestroy() {
        closing = true;
        if (browser != null) {
            browser.stopLoading(); browser.clearCache(true); browser.clearHistory(); browser.destroy(); browser = null;
        }
        CookieManager.getInstance().removeAllCookies(value -> CookieManager.getInstance().flush());
        WebStorage.getInstance().deleteAllData();
        super.onDestroy();
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private LinearLayout row() {
        LinearLayout result = new LinearLayout(this); result.setOrientation(LinearLayout.HORIZONTAL);
        result.setPadding(dp(8), 0, dp(8), 0); return result;
    }
    private TextView text(String value, int size) {
        TextView result = new TextView(this); result.setText(value); result.setTextSize(size);
        result.setTextColor(Color.rgb(37,55,45)); return result;
    }
    private Button button(String value) {
        Button result = new Button(this); result.setText(value); result.setTextSize(12); result.setAllCaps(false);
        result.setTextColor(Color.rgb(36,104,79)); return result;
    }
}
