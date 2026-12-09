package com.wishkeep.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/** Offline interface. No external page ever receives the native JavaScript bridge. */
public final class MainActivity extends Activity implements SyncCoordinator.Observer, AiController.Observer, ReminderController.Observer, DiagnosticsController.Observer, AccountController.Observer {
    private static final String ORIGIN = "https://app.wishkeep.local";
    private static final int IMPORT_REQUEST = 101;
    private static final int EXPORT_REQUEST = 102;
    private static final int NOTIFICATION_REQUEST = 103;
    private static final int DIAGNOSTIC_EXPORT_REQUEST = 104;
    private static final int COMPANION_IMPORT_REQUEST = 105;
    private static final int COMPANION_EXPORT_REQUEST = 106;
    private WebView web;
    private SyncCoordinator coordinator;
    private AiController assistant;
    private ReminderController reminders;
    private PlannerVault plans;
    private JourneyVault journey;
    private CompanionVault companion;
    private DiagnosticsController diagnostics;
    private AccountController account;
    private boolean loaded;
    private String sharedUrl;
    private boolean showReminders;
    private boolean showDiagnostics;
    private String pendingDiagnosticReport;
    private String companionPage;
    private long pendingCompanionImportRevision = -1;
    private boolean pendingCompanionExport;
    private boolean pendingWidgetRefresh;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        coordinator = SyncCoordinator.get(this);
        assistant = AiController.get(this);
        reminders = ReminderController.get(this);
        plans = new PlannerVault(this);
        journey = JourneyVault.get(this);
        companion = new CompanionVault(this);
        diagnostics = DiagnosticsController.get(this);
        account = AccountController.get(this);
        if (savedInstanceState != null) {
            pendingDiagnosticReport = savedInstanceState.getString("pending_diagnostic_report");
            pendingCompanionImportRevision = savedInstanceState.getLong("pending_companion_import_revision", -1);
            pendingCompanionExport = savedInstanceState.getBoolean("pending_companion_export", false);
            companionPage = savedInstanceState.getString("companion_page");
            pendingWidgetRefresh = savedInstanceState.getBoolean("pending_widget_refresh", false);
        }
        ReminderScheduler.restore(this);
        getWindow().setStatusBarColor(Color.rgb(248,245,237));
        getWindow().setNavigationBarColor(Color.rgb(248,245,237));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(248,245,237));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets system = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(system.left, system.top, system.right, Math.max(system.bottom, keyboard.bottom));
                return WindowInsets.CONSUMED;
            }
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(248,245,237));
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setBlockNetworkLoads(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSafeBrowsingEnabled(true);
        web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        // Login has a separate WebView without this bridge. The local UI has no network access.
        web.addJavascriptInterface(new Bridge(), "WishKeep");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (!"GET".equals(request.getMethod()) || !"https".equals(uri.getScheme()) || !"app.wishkeep.local".equals(uri.getHost())) return blocked();
                String path = uri.getPath();
                String mime;
                if ("/index.html".equals(path)) mime = "text/html";
                else if ("/app.css".equals(path) || "/features.css".equals(path) || "/journey.css".equals(path) || "/diagnostics.css".equals(path) || "/art-ui.css".equals(path) || "/journal.css".equals(path) || "/account.css".equals(path) || "/companion.css".equals(path)) mime = "text/css";
                else if ("/app.js".equals(path) || "/features.js".equals(path) || "/planner.js".equals(path) || "/planner-data.js".equals(path) || "/journey.js".equals(path) || "/diagnostics.js".equals(path) || "/art-data.js".equals(path) || "/art-ui.js".equals(path) || "/journal.js".equals(path) || "/account.js".equals(path) || "/companion-logic.js".equals(path) || "/companion.js".equals(path)) mime = "text/javascript";
                else if (path != null && path.matches("/art/(characters|weapons)/[a-z0-9_-]{1,100}\\.png")) mime = "image/png";
                else if (path != null && path.matches("/art/(characters|weapons)/[a-z0-9_-]{1,100}\\.webp")) mime = "image/webp";
                else return blocked();
                try {
                    return new WebResourceResponse(mime, "UTF-8", 200, "OK", Collections.singletonMap("Cache-Control", "no-store"), getAssets().open(path.substring(1)));
                } catch (Exception ignored) { return blocked(); }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (ORIGIN.equals(uri.getScheme() + "://" + uri.getHost()) && "/index.html".equals(uri.getPath())) return false;
                // Format attribution opens in the system browser, never in this WebView.
                if (request.isForMainFrame() && "https".equals(uri.getScheme()) && "uigf.org".equals(uri.getHost())) openExternal("https://uigf.org/en/standards/uigf.html");
                return true;
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (!(ORIGIN + "/index.html").equals(url)) return;
                loaded = true;
                onState(coordinator.state());
                onAiState(assistant.state());
                onReminderState(reminders.state());
                onDiagnosticsState(diagnostics.state());
                onAccountState(account.state());
                deliverSharedUrl();
                deliverReminderPage();
                deliverDiagnosticsPage();
                deliverCompanionPage();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Wishkeep").setMessage(message)
                    .setPositiveButton("Confirm", (dialog, which) -> result.confirm())
                    .setNegativeButton("Cancel", (dialog, which) -> result.cancel())
                    .setOnCancelListener(dialog -> result.cancel()).show();
                return true;
            }
        });
        root.addView(web, new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
        root.requestApplyInsets();
        receiveSharedUrl(getIntent());
        receiveReminderIntent(getIntent());
        receiveDiagnosticsIntent(getIntent());
        receiveCompanionIntent(getIntent());
        web.loadUrl(ORIGIN + "/index.html");
    }
    private WebResourceResponse blocked() {
        return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }
    @Override protected void onResume() {
        super.onResume();
        coordinator.observe(this);
        coordinator.refresh();
        assistant.observe(this);
        reminders.observe(this);
        reminders.refresh();
        diagnostics.observe(this);
        account.observe(this);
        if (!refreshAccountFromWidget()) account.refreshIfDue();
        if (web != null) web.onResume();
    }
    @Override protected void onPause() {
        coordinator.remove(this);
        assistant.remove(this);
        reminders.remove(this);
        diagnostics.remove(this);
        account.remove(this);
        if (web != null) web.onPause();
        super.onPause();
    }
    @Override protected void onDestroy() {
        coordinator.remove(this);
        assistant.remove(this);
        reminders.remove(this);
        diagnostics.remove(this);
        account.remove(this);
        if (web != null) {
            web.removeJavascriptInterface("WishKeep");
            web.stopLoading();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        receiveSharedUrl(intent);
        receiveReminderIntent(intent);
        receiveDiagnosticsIntent(intent);
        receiveCompanionIntent(intent);
        deliverSharedUrl();
        deliverReminderPage();
        deliverDiagnosticsPage();
        deliverCompanionPage();
        refreshAccountFromWidget();
    }
    @Override protected void onSaveInstanceState(Bundle savedState) {
        super.onSaveInstanceState(savedState);
        if (pendingDiagnosticReport != null) savedState.putString("pending_diagnostic_report", pendingDiagnosticReport);
        savedState.putLong("pending_companion_import_revision", pendingCompanionImportRevision);
        savedState.putBoolean("pending_companion_export", pendingCompanionExport);
        if (companionPage != null) savedState.putString("companion_page", companionPage);
        savedState.putBoolean("pending_widget_refresh", pendingWidgetRefresh);
    }
    private void receiveCompanionIntent(Intent intent) {
        if (intent == null) return;
        String page = intent.getStringExtra("wishkeep_page");
        if ("toolbox".equals(page) || "overview".equals(page)) {
            companionPage = page;
            intent.removeExtra("wishkeep_page");
        }
        if (intent.getBooleanExtra("wishkeep_widget_refresh", false)) {
            if (CompanionWidgetProvider.authorizesRefresh(this, intent)) pendingWidgetRefresh = true;
            intent.removeExtra("wishkeep_widget_refresh");
        }
        intent.removeExtra(CompanionWidgetProvider.REFRESH_TOKEN_EXTRA);
    }
    private boolean refreshAccountFromWidget() {
        if (!pendingWidgetRefresh) return false;
        if (account.isReadyForHistory()) {
            pendingWidgetRefresh = false;
            account.refresh();
        }
        return true;
    }
    private void deliverCompanionPage() {
        if (!loaded || companionPage == null) return;
        // Only these fixed local routes can be selected by a widget intent.
        if ("toolbox".equals(companionPage)) evaluate("window.WishkeepUI && window.WishkeepUI.go('toolbox');");
        else if ("overview".equals(companionPage)) evaluate("window.WishkeepUI && window.WishkeepUI.go('overview');");
        companionPage = null;
    }
    private void receiveDiagnosticsIntent(Intent intent) {
        if (intent == null) return;
        if ("diagnostics".equals(intent.getStringExtra("wishkeep_page"))) {
            showDiagnostics = true;
            intent.removeExtra("wishkeep_page");
        }
        if (intent.getBooleanExtra("wishkeep_diagnostic_notification", false)) {
            diagnostics.markOpenedFromNotification(intent.getStringExtra("wishkeep_diagnostic_token"));
            intent.removeExtra("wishkeep_diagnostic_notification");
            intent.removeExtra("wishkeep_diagnostic_token");
        }
    }
    private void deliverDiagnosticsPage() {
        if (loaded && showDiagnostics) {
            evaluate("window.WishkeepUI && window.WishkeepUI.go('diagnostics');");
            showDiagnostics = false;
        }
    }
    private void receiveReminderIntent(Intent intent) {
        if (intent != null && "reminders".equals(intent.getStringExtra("wishkeep_page"))) {
            showReminders = true;
            intent.removeExtra("wishkeep_page");
        }
    }
    private void deliverReminderPage() {
        if (loaded && showReminders) {
            evaluate("window.WishkeepUI && window.WishkeepUI.go('reminders');");
            showReminders = false;
        }
    }
    private void receiveSharedUrl(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction()) || !"text/plain".equals(intent.getType())) return;
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (text != null && text.length() <= 32_768) sharedUrl = "shared"; // Never retain a history authkey from an incoming share.
        intent.removeExtra(Intent.EXTRA_TEXT);
    }
    private void deliverSharedUrl() {
        if (loaded && sharedUrl != null) {
            evaluate("window.onSharedUrl && window.onSharedUrl();"); // Pass only the share event, not its sensitive URL.
            sharedUrl = null;
        }
    }
    private void evaluate(String script) {
        runOnUiThread(() -> { if (web != null && loaded && !isFinishing()) web.evaluateJavascript(script, null); });
    }
    @Override public void onState(String state) {
        evaluate("window.onNativeState && window.onNativeState(JSON.parse(" + JSONObject.quote(state) + "));");
    }
    @Override public void onError(String message) {
        evaluate("window.onNativeError && window.onNativeError(" + JSONObject.quote(message) + ");");
    }
    @Override public void onAiState(String state) {
        evaluate("window.onNativeAiState && window.onNativeAiState(JSON.parse(" + JSONObject.quote(state) + "));");
    }
    @Override public void onReminderState(String state) {
        evaluate("window.onNativeReminderState && window.onNativeReminderState(JSON.parse(" + JSONObject.quote(state) + "));");
    }
    @Override public void onDiagnosticsState(String state) {
        evaluate("window.onNativeDiagnosticsState && window.onNativeDiagnosticsState(JSON.parse(" + JSONObject.quote(state) + "));");
    }
    @Override public void onAccountState(String state) {
        evaluate("window.onNativeAccountState && window.onNativeAccountState(JSON.parse(" + JSONObject.quote(state) + "));");
        refreshAccountFromWidget();
    }
    private void onCompanionState(String state, boolean imported) {
        evaluate("window.onNativeCompanionState && window.onNativeCompanionState(JSON.parse(" + JSONObject.quote(state) + "));");
        String error;
        try { error = new JSONObject(state).optString("error", ""); }
        catch (Exception invalid) { error = "The companion action could not be completed."; }
        if (!error.isEmpty()) companionToast(error);
        else if (imported) companionToast("Companion workspace imported. Review your teams, tasks, bookmarks, and events.");
    }
    private void companionToast(String message) {
        runOnUiThread(() -> Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show());
    }
    private void companionFileError(String message) {
        try { onCompanionState(new JSONObject(companion.state()).put("error", message).toString(), false); }
        catch (Exception ignored) { companionToast(message); }
    }
    @Override public void onBackPressed() {
        if (!loaded || web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("window.onNativeBack ? window.onNativeBack() : false", result -> {
            if (!"true".equals(result)) MainActivity.super.onBackPressed();
        });
    }
    private void openExternal(String url) {
        runOnUiThread(() -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (ActivityNotFoundException ignored) { onError("Install a web browser to open the connection guide."); }
        });
    }
    private void requestNotificationsIfNeeded() {
        requestNotifications(false);
    }
    private void requestNotifications(boolean force) {
        runOnUiThread(() -> {
            boolean asked = getPreferences(MODE_PRIVATE).getBoolean("asked_notifications", false);
            if (!force && asked) return;
            boolean needsPermission = Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
            if (needsPermission && (!force || !asked || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("asked_notifications", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_REQUEST);
            } else if (force) {
                // Older Android versions and disabled channels are managed in system settings.
                try {
                    startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                } catch (ActivityNotFoundException ignored) {
                    Toast.makeText(this, "Open Android Settings → Apps → Wishkeep → Notifications.", Toast.LENGTH_LONG).show();
                }
            }
        });
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_REQUEST && reminders != null) reminders.refresh();
        if (requestCode == NOTIFICATION_REQUEST && diagnostics != null) onDiagnosticsState(diagnostics.state());
    }
    private void showGuide() {
        runOnUiThread(() -> new AlertDialog.Builder(this)
            .setTitle("Connect your Genshin account")
            .setMessage("1. In Sync, open Automatic Wish History and choose the official sign-in action. Sign in to your Genshin account, then tap Connect signed-in account. No code redemption is needed. Select your Global game role if asked.\n\n2. Wishkeep checks wish access and automatically starts importing when your session supports it and automatic import is enabled. Keep the app open for the first import. Afterward, it reuses your saved connection and renews temporary wish access when your signed-in session permits.\n\n3. Wishes refresh independently of resin and other account readings. Background checks become eligible after 15 minutes; Android can delay them. New wishes appear only after the game publishes them. Pausing automatic import stays in effect until you resume it; Check for new wishes requests one refresh.\n\nIf wish access needs attention, complete the official sign-in again. A basic HoYoLAB session or UID alone may not provide wish authorization. The history-link form under Use a history link instead remains a fallback; the Android and PC guides below explain obtaining a game-generated link.\n\nCurrent Primogem/Fate balances and a complete inventory are not available through this connection. Only enter your password on the official sign-in page. Keep session cookies and history URLs private; do not paste them into a chat or report.")
            .setPositiveButton("Android guide", (dialog, which) -> openExternal("https://github.com/4o3F/Ascent"))
            .setNeutralButton("PC guide", (dialog, which) -> openExternal("https://snaphutaorp.org/en/features/wish-export"))
            .setNegativeButton("Close", null).show());
    }

    private final class Bridge {
        private boolean accountReadyForHistory() {
            try { if (new JSONObject(account.state()).optBoolean("loaded", false)) return true; }
            catch (Exception ignored) { }
            onError("Wait for the saved account connection to finish loading before changing wish history.");
            return false;
        }
        @JavascriptInterface public String getState() { return coordinator.state(); }
        @JavascriptInterface public String getAccountState() { return account.state(); }
        @JavascriptInterface public void connectAccount() {
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, AccountLoginActivity.class)));
        }
        @JavascriptInterface public void connectWishAccount() {
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, AccountLoginActivity.class)
                    .putExtra(AccountLoginActivity.EXTRA_WISH_ACCESS, true)));
        }
        @JavascriptInterface public void refreshWishHistory() {
            if (accountReadyForHistory()) account.refreshWishHistory(true, false, null);
        }
        @JavascriptInterface public void refreshAccount() { account.refresh(); }
        @JavascriptInterface public void refreshChronicle(String source, int month) { account.refreshChronicle(source, month); }
        @JavascriptInterface public void cancelAccountSync() { account.cancel(); }
        @JavascriptInterface public void disconnectAccount() { account.disconnect(); }
        @JavascriptInterface public void selectAccountRole(String uid, String region) { account.selectRole(uid, region); }
        @JavascriptInterface public void setAccountAutoSync(boolean enabled) { account.setAutoSync(enabled); }
        @JavascriptInterface public void calculateAccountPlan(String input) { account.calculatePlan(input); }
        @JavascriptInterface public void loadAccountCharacter(String avatarId) { account.loadCharacter(avatarId); }
        @JavascriptInterface public void openAccountTools() { openExternal("https://act.hoyolab.com/app/community-game-records-sea/index.html"); }
        @JavascriptInterface public String getDiagnosticsState() { return diagnostics.state(); }
        @JavascriptInterface public void runDiagnostics(String checks) { diagnostics.run(checks); }
        @JavascriptInterface public void sendTestNotification() { diagnostics.testNotification(); }
        @JavascriptInterface public void confirmTestNotification() { diagnostics.confirmNotification(); }
        @JavascriptInterface public void copyDiagnosticsReport() {
            runOnUiThread(() -> {
                ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if (clipboard == null) { onError("The clipboard is unavailable. Use Save report instead."); return; }
                clipboard.setPrimaryClip(ClipData.newPlainText("Wishkeep phone test", diagnostics.report()));
                Toast.makeText(MainActivity.this, "Phone test report copied. Paste it into this chat for review.", Toast.LENGTH_LONG).show();
            });
        }
        @JavascriptInterface public void exportDiagnosticsReport() {
            runOnUiThread(() -> {
                String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                pendingDiagnosticReport = diagnostics.report();
                Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);
                save.putExtra(Intent.EXTRA_TITLE, "Wishkeep-phone-test-" + date + ".json");
                try { startActivityForResult(save, DIAGNOSTIC_EXPORT_REQUEST); }
                catch (ActivityNotFoundException ignored) { pendingDiagnosticReport = null; onError("No document picker is available. Use Copy report instead."); }
            });
        }
        @JavascriptInterface public String getAiState() { return assistant.state(); }
        @JavascriptInterface public String getPlannerState() { return plans.state(); }
        @JavascriptInterface public void savePlannerState(String state) {
            String result = plans.save(state);
            evaluate("window.onNativePlannerState && window.onNativePlannerState(JSON.parse(" + JSONObject.quote(result) + "));");
        }
        @JavascriptInterface public String getJourneyState() { return journey.state(); }
        @JavascriptInterface public void saveJourneyState(String state) {
            String result = journey.save(state);
            evaluate("window.onNativeJourneyState && window.onNativeJourneyState(JSON.parse(" + JSONObject.quote(result) + "));");
        }
        @JavascriptInterface public String getCompanionState() { return companion.state(); }
        @JavascriptInterface public void saveCompanionState(String state) {
            onCompanionState(companion.save(state), false);
        }
        @JavascriptInterface public void importCompanionFile() {
            final long revision;
            try { revision = companion.revision(); }
            catch (Exception locked) { companionToast("Your saved companion workspace could not be unlocked. Reopen Wishkeep before importing."); return; }
            runOnUiThread(() -> {
                if (pendingCompanionImportRevision >= 0 || pendingCompanionExport) {
                    companionToast("Finish the open companion file picker first."); return;
                }
                pendingCompanionImportRevision = revision;
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
                pick.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
                try { startActivityForResult(pick, COMPANION_IMPORT_REQUEST); }
                catch (RuntimeException unavailable) {
                    pendingCompanionImportRevision = -1;
                    companionToast("No document picker is available on this device.");
                }
            });
        }
        @JavascriptInterface public void exportCompanionFile() {
            runOnUiThread(() -> {
                if (pendingCompanionImportRevision >= 0 || pendingCompanionExport) {
                    companionToast("Finish the open companion file picker first."); return;
                }
                pendingCompanionExport = true;
                String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);
                save.putExtra(Intent.EXTRA_TITLE, "Wishkeep-companion-" + date + ".json");
                try { startActivityForResult(save, COMPANION_EXPORT_REQUEST); }
                catch (RuntimeException unavailable) {
                    pendingCompanionExport = false;
                    companionToast("No document picker is available on this device.");
                }
            });
        }
        @JavascriptInterface public void requestCompanionWidget() {
            runOnUiThread(() -> {
                try {
                    if (CompanionWidgetProvider.requestPin(MainActivity.this)) {
                        companionToast("Confirm the Wishkeep widget in your launcher when prompted.");
                    } else companionToast("Your launcher does not support pinning widgets here. Try adding Wishkeep from its widget list.");
                } catch (RuntimeException unavailable) {
                    companionToast("The widget prompt could not be opened. Try your launcher's widget list.");
                }
            });
        }
        @JavascriptInterface public void addCompanionCalendarEvent(String title, long startAt, long endAt, String notes) {
            final JSONObject entry;
            try { entry = CompanionProtocol.calendarEntry(title, startAt, endAt, notes); }
            catch (Exception invalid) { companionToast("Check the event title and start/end dates before opening your calendar."); return; }
            runOnUiThread(() -> {
                Intent add = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, entry.optLong("startAt"))
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, entry.optLong("endAt"))
                    .putExtra(CalendarContract.Events.TITLE, entry.optString("title"))
                    .putExtra(CalendarContract.Events.DESCRIPTION, entry.optString("notes"));
                try { startActivity(add); }
                catch (ActivityNotFoundException unavailable) { companionToast("Install a calendar app to review and save this event with a reminder."); }
                catch (RuntimeException unavailable) { companionToast("Your calendar could not be opened. Keep the event in your Wishkeep calendar and try again."); }
            });
        }
        @JavascriptInterface public void saveAiSettings(String endpoint, String token) { assistant.saveSettings(endpoint, token); }
        @JavascriptInterface public void sendAiMessage(String question, String context) { assistant.send(question, context); }
        @JavascriptInterface public void clearAiChat() { assistant.clearChat(); }
        @JavascriptInterface public void disconnectAi() { assistant.disconnect(); }
        @JavascriptInterface public String getReminderState() { return reminders.state(); }
        @JavascriptInterface public void updateReminders(String action) {
            reminders.update(action);
            try {
                JSONObject data = new JSONObject(action);
                if (data.optBoolean("enabled", false)) requestNotificationsIfNeeded();
            } catch (Exception ignored) { }
        }
        @JavascriptInterface public void requestReminderPermission() { requestNotifications(true); }
        @JavascriptInterface public void openSource(String address) {
            try {
                openExternal(CompanionProtocol.safeUrl(address));
            } catch (Exception ignored) { onError("This source link cannot be opened safely."); }
        }
        @JavascriptInterface public void sync() { if (accountReadyForHistory()) account.refreshWishHistory(true, false, null); }
        @JavascriptInterface public void connect(String url) {
            if (!accountReadyForHistory()) return;
            if (url == null || url.length() > 32_768) { onError("Paste a complete Genshin wish-history URL."); return; }
            coordinator.sync(url.trim(), false, retry -> {
                if (!retry) { SyncScheduler.clearNotice(MainActivity.this); requestNotificationsIfNeeded(); }
                account.onWishPreferencesChanged();
            });
        }
        @JavascriptInterface public void setAutoSync(boolean enabled) {
            if (!accountReadyForHistory()) return;
            try {
                new WishRepository(MainActivity.this).setAutoSync(enabled);
                if (!enabled) account.cancelWishRefresh(0);
                coordinator.refreshPreferences();
                account.onWishPreferencesChanged();
                if (enabled) requestNotificationsIfNeeded();
            } catch (RuntimeException failure) {
                onError("The automatic import setting could not be saved. Free device storage and try again.");
                coordinator.refreshPreferences();
                account.onWishPreferencesChanged();
            }
        }
        @JavascriptInterface public void disconnect() {
            coordinator.run("Disconnecting wish history…", false, repo -> { repo.setAutoSync(false); repo.disconnect(); }, retry -> {
                SyncScheduler.clearNotice(MainActivity.this); account.onWishPreferencesChanged();
            });
        }
        @JavascriptInterface public void clearData() {
            if (!accountReadyForHistory()) return;
            coordinator.run("Clearing local history…", false, repo -> repo.clearData(), retry -> {
                SyncScheduler.clearNotice(MainActivity.this); account.onWishPreferencesChanged();
            });
        }
        @JavascriptInterface public void openGuide() { showGuide(); }
        @JavascriptInterface public void importFile() {
            if (!accountReadyForHistory()) return;
            runOnUiThread(() -> {
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
                pick.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
                try { startActivityForResult(pick, IMPORT_REQUEST); }
                catch (ActivityNotFoundException ignored) { onError("No document picker is available on this device."); }
            });
        }
        @JavascriptInterface public void exportFile() {
            runOnUiThread(() -> {
                String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);
                save.putExtra(Intent.EXTRA_TITLE, "Wishkeep-" + date + ".json");
                try { startActivityForResult(save, EXPORT_REQUEST); }
                catch (ActivityNotFoundException ignored) { onError("No document picker is available on this device."); }
            });
        }
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == COMPANION_IMPORT_REQUEST) {
            final long revision = pendingCompanionImportRevision;
            pendingCompanionImportRevision = -1;
            if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
            if (revision < 0) { companionToast("Reopen the companion import from Wishkeep before choosing a backup."); return; }
            final Uri source = data.getData();
            new Thread(() -> {
                try {
                    if (!"content".equals(source.getScheme())) throw new IllegalArgumentException();
                    try (InputStream input = getContentResolver().openInputStream(source)) {
                        if (input == null) throw new IllegalArgumentException();
                        ByteArrayOutputStream output = new ByteArrayOutputStream();
                        byte[] buffer = new byte[8192];
                        int count;
                        while ((count = input.read(buffer)) != -1) {
                            if (output.size() + count > CompanionProtocol.MAX_IMPORT_BYTES) {
                                companionFileError("This companion backup exceeds 1 MiB. Choose a smaller Wishkeep companion backup."); return;
                            }
                            output.write(buffer, 0, count);
                        }
                        String json = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(output.toByteArray())).toString();
                        onCompanionState(companion.importBackup(json, revision), true);
                    }
                } catch (Exception invalid) { companionFileError("This companion backup could not be read. Choose a valid UTF-8 JSON backup; your saved workspace was kept."); }
            }, "wishkeep-companion-import").start();
            return;
        }
        if (requestCode == COMPANION_EXPORT_REQUEST) {
            boolean expected = pendingCompanionExport;
            pendingCompanionExport = false;
            if (!expected || resultCode != RESULT_OK || data == null || data.getData() == null) return;
            final Uri destination = data.getData();
            new Thread(() -> {
                try {
                    if (!"content".equals(destination.getScheme())) throw new IllegalArgumentException();
                    String backup = companion.exportBackup();
                    try (OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                        if (output == null) throw new IllegalArgumentException();
                        output.write(backup.getBytes(StandardCharsets.UTF_8));
                        output.flush();
                    }
                    companionToast("Companion backup saved. It contains your personal workspace, separate from wish history and account access.");
                } catch (Exception unavailable) { companionToast("The companion backup could not be saved. Choose another destination and try again."); }
            }, "wishkeep-companion-export").start();
            return;
        }
        if (requestCode == DIAGNOSTIC_EXPORT_REQUEST) {
            String report = pendingDiagnosticReport;
            pendingDiagnosticReport = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && report != null) {
                Uri destination = data.getData();
                if (!"content".equals(destination.getScheme())) {
                    onError("Choose a document provider to save the phone test report."); return;
                }
                new Thread(() -> {
                    String message;
                    try (OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                        if (output == null) throw new Exception();
                        output.write(report.getBytes(StandardCharsets.UTF_8));
                        output.flush();
                        message = "Phone test report saved. Attach it to this chat for review.";
                    } catch (Exception ignored) { message = "The phone test report could not be saved. Use Copy report instead."; }
                    final String result = message;
                    runOnUiThread(() -> Toast.makeText(getApplicationContext(), result, Toast.LENGTH_LONG).show());
                }, "wishkeep-diagnostic-export").start();
            }
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if ((requestCode == IMPORT_REQUEST || requestCode == EXPORT_REQUEST) && !"content".equals(uri.getScheme())) {
            onError("Choose a file through Android's document picker."); return;
        }
        if (requestCode == IMPORT_REQUEST) {
            coordinator.run("Reading wish-history backup…", false, repo -> {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new Exception("The selected file could not be opened.");
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                        if (output.size() + count > 30 * 1024 * 1024) throw new Exception("This backup is larger than 30 MB. Export a smaller single-account file.");
                        output.write(buffer,0,count);
                    }
                    String json;
                    try {
                        json = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(output.toByteArray())).toString();
                    } catch (java.nio.charset.CharacterCodingException invalid) {
                        throw new Exception("This backup contains invalid UTF-8 text. Export a fresh JSON file and try again.");
                    }
                    repo.importJson(json);
                }
            }, retry -> { if (!retry) Toast.makeText(this,"History imported. Duplicate wishes were skipped.",Toast.LENGTH_LONG).show(); });
        } else if (requestCode == EXPORT_REQUEST) {
            coordinator.run("Creating your history backup…", false, repo -> {
                byte[] bytes = repo.exportJson().getBytes(StandardCharsets.UTF_8);
                try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                    if (output == null) throw new Exception("The backup destination could not be opened.");
                    output.write(bytes);
                    output.flush();
                }
            }, retry -> { if (!retry) Toast.makeText(this,"History backup saved. It contains no connection token.",Toast.LENGTH_LONG).show(); });
        }
    }
}
