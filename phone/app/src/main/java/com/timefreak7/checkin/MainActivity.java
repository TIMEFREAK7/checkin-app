package com.timefreak7.checkin;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/** One screen, drawn by assets/index.html. The page itself has no internet: everything goes through Phone below. */
public class MainActivity extends Activity {
    private static final int PICK = 1, SPEAK = 2;
    private WebView web;
    private String want; // what a widget or a shortcut asked for, until the page is there

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.page));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; } // never leaves the page
            @Override
            public void onPageFinished(WebView v, String url) { if (want != null) js("go(" + JSONObject.quote(want) + ")"); want = null; }
        });
        web.addJavascriptInterface(new Phone(), "Phone");
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(getColor(R.color.page));
        f.addView(web);
        if (Build.VERSION.SDK_INT >= 30) f.setOnApplyWindowInsetsListener((v, i) -> {
            android.graphics.Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(s.left, s.top, s.right, s.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(f);
        // not again when Android restores the app, or when it is picked from the recent apps
        if (b == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) want = asked(getIntent());
        web.loadUrl("file:///android_asset/index.html");
        WidgetKit.shortcuts(this, "#a63d2b", Widgets.SHORTCUTS);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String w = asked(i);
        if (w == null) return;
        if (web.getProgress() < 100) want = w;
        else js("go(" + JSONObject.quote(w) + ")");
    }

    /** checkin://log/learning gives "learning". The page knows which words it takes. */
    private static String asked(Intent i) {
        Uri u = i.getData();
        return u != null && "checkin".equals(u.getScheme()) && "log".equals(u.getHost()) ? u.getLastPathSegment() : null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        Sync.job(this);
        Sync.morning(this, false); // again after a settings screen: one set before the permission isn't exact
        sync("Opened", false);
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        web = null;
        super.onDestroy();
    }

    private void js(String call) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window.refresh && " + call, null); });
    }

    private void sync(String way, boolean tell) {
        js("refresh()");
        new Thread(() -> {
            String said = Sync.run(getApplicationContext(), way);
            js("refresh()");
            if (tell) say(!Sync.trouble(said), said);
        }).start();
    }

    private void say(boolean ok, String text) { js("say(" + JSONObject.quote(text) + "," + !ok + ")"); }

    private void open(Intent i, int code) {
        runOnUiThread(() -> {
            try { startActivityForResult(i, code); } catch (ActivityNotFoundException e) { say(false, "This phone can't open that."); }
        });
    }

    @Override
    protected void onActivityResult(int code, int ok, Intent data) {
        if (ok != RESULT_OK || data == null) return;
        if (code == PICK && data.getData() != null) {
            String wrong = Folder.pick(this, data.getData());
            say(wrong == null, wrong == null ? "Folder saved." : wrong);
        } else if (code == SPEAK) {
            ArrayList<String> heard = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (heard != null && !heard.isEmpty()) js("heard(" + JSONObject.quote(heard.get(0)) + ")");
        }
    }

    /** What the page may ask for. Runs off the main thread. */
    public final class Phone {
        @JavascriptInterface
        public String state() throws Exception {
            Uri t = Folder.tree(MainActivity.this);
            String id = t == null ? "" : DocumentsContract.getTreeDocumentId(t);
            return new JSONObject().put("today", Sync.today())
                .put("token", Sync.prefs(MainActivity.this).contains("token"))
                .put("folder", t == null || !Folder.allowed(MainActivity.this, t) ? "" : id.substring(id.indexOf(':') + 1))
                .put("alarms", Sync.exact(MainActivity.this))
                .put("battery", getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()))
                .put("runs", Sync.prefs(MainActivity.this).getString("runs", ""))
                .put("recent", new JSONArray(Sync.prefs(MainActivity.this).getString("recent", "[]"))).toString();
        }

        /** The answer comes back as logged(ok, text). */
        @JavascriptInterface
        public void log(String type, String note, String day) {
            new Thread(() -> {
                boolean ok = false;
                String text;
                try {
                    String title = Rules.title(type, note), body = Rules.body(day, Sync.today()), key = Sync.token(MainActivity.this);
                    if (key == null) text = "Add your GitHub key first.";
                    else {
                        Sync.post(key, title, body);
                        ok = true;
                        text = "Sent. It shows in Recent within a minute.";
                    }
                } catch (IllegalArgumentException | Sync.Refused e) {
                    text = e.getMessage();
                } catch (Exception e) {
                    text = "Not sent: no internet. Your note is still in the box.";
                }
                js("logged(" + ok + "," + JSONObject.quote(text) + ")");
            }).start();
        }

        @JavascriptInterface
        public void saveToken(String key) {
            String k = key == null ? "" : key.trim();
            if (!k.matches("[A-Za-z0-9_]{20,}")) { say(false, "That doesn't look like a GitHub key."); return; }
            try { Sync.saveToken(MainActivity.this, k); } catch (Exception e) { say(false, "The key couldn't be saved on this phone."); return; }
            say(true, "Key saved. Checking it now.");
            MainActivity.this.sync("Key check", true);
        }

        @JavascriptInterface
        public void forgetToken() throws Exception { Sync.saveToken(MainActivity.this, null); say(true, "Key removed from this phone."); js("refresh()"); }

        @JavascriptInterface
        public void sync(boolean tell) { MainActivity.this.sync("By hand", tell); }

        @JavascriptInterface
        public void pickFolder() { open(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Folder.RW | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), PICK); }

        @JavascriptInterface
        public void allowAlarms() { if (Build.VERSION.SDK_INT >= 31) open(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())), 0); }

        @JavascriptInterface
        public void battery() { open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())), 0); }

        @JavascriptInterface
        public void speak() {
            open(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN"), SPEAK);
        }
    }
}
