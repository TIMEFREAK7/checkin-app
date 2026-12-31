package com.timefreak7.checkin;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONObject;

/** Carries the planner's and Gym Budy's ticks to the log on GitHub and the log back to the shared folder. */
final class Sync {
    private static final String REPO = "https://api.github.com/repos/TIMEFREAK7/akuma-briefs";
    static final String TICKS = "planner-ticks.json", GYM = "gym-budy-ticks.json", LOG = "checkin-log.json";

    /** GitHub said no: trying again won't help until the key or its settings change. */
    static final class Refused extends Exception { Refused(String m) { super(m); } }

    static final class Offline extends Exception {}


    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("checkin", Context.MODE_PRIVATE); }

    static final String NO_NET = "No internet.";

    static String today() { return LocalDate.now().toString(); }

    // ---- one run ----

    /** Not on the main thread. Returns what happened, as shown in the app. */
    static synchronized String run(Context c, String way) {
        String said;
        try {
            said = go(c);
        } catch (Refused e) {
            said = e.getMessage();
        } catch (Offline e) {
            said = NO_NET;
        } catch (Exception e) {
            said = "Folder problem: " + e.getMessage() + ".";
        }
        String line = new SimpleDateFormat("dd-MM HH:mm", Locale.UK).format(new Date()) + "  " + way + ": " + said;
        List<String> lines = new ArrayList<>(Arrays.asList(prefs(c).getString("runs", "").split("\n")));
        lines.add(0, line);
        // commit(), not apply(): the app may be stopped right after.
        prefs(c).edit().putString("runs", String.join("\n", lines.subList(0, Math.min(lines.size(), 40))).trim()).commit();
        try { widget(c, said); } catch (Exception e) { android.util.Log.w("checkin", "The widget was not updated", e); } // never a reason to lose a run
        return said;
    }

    /** What the widget shows. days: the dates with a run that worked. No internet changes nothing: the next run settles it. */
    private static void widget(Context c, String said) throws Exception {
        JSONObject o = WidgetKit.data(c), days = o.optJSONObject("days");
        if (days == null) days = new JSONObject();
        if (!o.has("from")) o.put("from", today());
        if (!said.equals(NO_NET)) {
            o.put("why", Rules.brief(said));
            if (Rules.brief(said).isEmpty()) {
                days.put(today(), 1);
                o.put("at", System.currentTimeMillis());
            }
        }
        String old = LocalDate.now().minusDays(7).toString();
        for (java.util.Iterator<String> i = days.keys(); i.hasNext(); ) if (i.next().compareTo(old) < 0) i.remove();
        WidgetKit.save(c, Widgets.ALL, o.put("days", days).toString());
    }

    static boolean trouble(String said) { return !said.startsWith("Sent") && !said.startsWith("Up to date") && !said.startsWith("Log read"); }

    private static String go(Context c) throws Exception {
        String key = token(c);
        if (key == null) return "No GitHub key yet.";
        String md = call(key, "GET", "/contents/checkin.md", null, "Contents: Read-only");
        List<Rules.Row> log = Rules.rows(md);
        JSONArray recent = new JSONArray();
        String from = LocalDate.now().minusDays(60).toString();
        for (Rules.Row r : log) if (r.date.compareTo(from) >= 0)
            recent.put(new JSONObject().put("date", r.date).put("type", r.type).put("note", r.note).put("count", r.count));
        prefs(c).edit().putString("recent", recent.toString()).commit();

        Uri tree = Folder.tree(c);
        if (tree == null) return "Log read. No shared folder yet.";
        if (!Folder.allowed(c, tree)) return "Android took away the access to the shared folder. Pick it again.";
        // The ticks go first: a folder that can't be written must not hold them back.
        String said = "Up to date.";
        String gym = Folder.read(c, tree, GYM), ticks = Folder.read(c, tree, TICKS);
        if (gym == null && ticks == null) said = "Log read. No ticks from the planner or Gym Budy yet.";
        else {
            // Gym Budy first: its row says what was trained, the planner's is only a tick.
            List<Rules.Row> all = new ArrayList<>();
            if (gym != null) all.addAll(ticks(gym, "gym-budy", GYM));
            if (ticks != null) all.addAll(ticks(ticks, "planner", TICKS));
            Set<String> sent = new HashSet<>(prefs(c).getStringSet("sent", new HashSet<>()));
            List<Rules.Row> rows = Rules.toSend(all, log, sent, today());
            if (!rows.isEmpty()) {
                post(key, "check-ins from the phone", Rules.issue(rows));
                sent.removeIf(k -> k.compareTo(LocalDate.now().minusDays(30).toString()) < 0);
                for (Rules.Row r : rows) sent.add(r.key());
                prefs(c).edit().putStringSet("sent", sent).commit();
                said = "Sent " + rows.size() + (rows.size() == 1 ? " tick." : " ticks.");
            }
        }
        Folder.write(c, tree, LOG, new JSONObject().put("app", "checkin").put("version", 1)
            .put("readAt", System.currentTimeMillis()).put("rows", recent).toString());
        return said;
    }

    /** {"app":"planner","version":1,"rows":[{"date":"2026-12-28","type":"gym","note":"","count":1}]} */
    private static List<Rules.Row> ticks(String text, String app, String file) throws Exception {
        List<Rules.Row> all = new ArrayList<>();
        try {
            JSONObject o = new JSONObject(text);
            if (!app.equals(o.optString("app")) || o.optInt("version") != 1) throw new Exception();
            JSONArray rows = o.getJSONArray("rows");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject r = rows.getJSONObject(i);
                all.add(new Rules.Row(r.getString("date"), r.getString("type"), r.optString("note"), r.optInt("count", 1)));
            }
        } catch (Exception e) {
            throw new Exception(file + " can't be understood");
        }
        return all;
    }

    // ---- GitHub ----

    static void post(String key, String title, String body) throws Exception {
        JSONObject o = new JSONObject().put("title", title);
        if (!body.isEmpty()) o.put("body", body);
        call(key, "POST", "/issues", o.toString(), "Issues: Read and write");
    }

    /** Short waits: an alarm gets little time. */
    private static String call(String key, String method, String path, String json, String permission) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(REPO + path).openConnection();
        try {
            h.setConnectTimeout(5000);
            h.setReadTimeout(8000);
            h.setInstanceFollowRedirects(false); // the key goes to GitHub's own address only
            h.setUseCaches(false);
            h.setRequestMethod(method);
            h.setRequestProperty("Authorization", "Bearer " + key);
            h.setRequestProperty("Accept", json == null ? "application/vnd.github.raw+json" : "application/vnd.github+json");
            h.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            h.setRequestProperty("User-Agent", "checkin-app");
            if (json != null) {
                h.setDoOutput(true);
                try (OutputStream out = h.getOutputStream()) { out.write(json.getBytes(StandardCharsets.UTF_8)); }
            }
            int s = h.getResponseCode();
            if (s >= 500) throw new IOException("GitHub answered " + s);
            if (s / 100 != 2) throw new Refused(Rules.why(s, permission));
            return json == null ? Folder.text(h.getInputStream()) : "";
        } catch (IOException e) {
            throw new Offline();
        } finally {
            h.disconnect();
        }
    }

    // ---- the key, locked with one that never leaves the phone's own key store ----

    private static SecretKey lock() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey k = (SecretKey) ks.getKey("token", null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("token", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    static void saveToken(Context c, String key) throws Exception {
        if (key == null) { prefs(c).edit().remove("token").commit(); return; }
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
        x.init(Cipher.ENCRYPT_MODE, lock());
        prefs(c).edit().putString("token", Base64.encodeToString(x.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(x.doFinal(key.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP)).commit();
    }

    static String token(Context c) throws Refused {
        String s = prefs(c).getString("token", null);
        if (s == null) return null;
        try {
            String[] p = s.split(":");
            Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
            x.init(Cipher.DECRYPT_MODE, lock(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
            return new String(x.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new Refused("The saved key can't be opened. Paste it again.");
        }
    }

    // ---- when to run ----

    /** About every hour, kept after a restart. Setting it again would restart its hour, so only when missing. */
    static void job(Context c) {
        JobScheduler j = c.getSystemService(JobScheduler.class);
        if (j.getPendingJob(1) != null) return;
        j.schedule(new JobInfo.Builder(1, new ComponentName(c, HourlyJob.class)).setPeriodic(60 * 60_000L)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    static boolean exact(Context c) { return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms(); }

    /** The next 6 AM. ColorOS rings a few minutes early, so one that has just rung means tomorrow's. */
    static void morning(Context c, boolean rang) {
        Calendar six = Calendar.getInstance();
        six.set(Calendar.HOUR_OF_DAY, 6); six.set(Calendar.MINUTE, 0); six.set(Calendar.SECOND, 0); six.set(Calendar.MILLISECOND, 0);
        if (six.getTimeInMillis() <= System.currentTimeMillis() + (rang ? 60 * 60_000L : 0)) six.add(Calendar.DATE, 1);
        alarm(c, 1, 0, six.getTimeInMillis());
    }

    /** Some mornings the first try has no internet: up to 3 more, 10 minutes apart. */
    static void again(Context c, int tries) {
        if (tries < 3) alarm(c, 2, tries + 1, System.currentTimeMillis() + 10 * 60_000L);
    }

    private static void alarm(Context c, int code, int tries, long at) {
        PendingIntent p = PendingIntent.getBroadcast(c, code, new Intent(c, Wake.class).putExtra("tries", tries), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager a = c.getSystemService(AlarmManager.class);
        if (exact(c)) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
    }
}
