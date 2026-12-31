package com.timefreak7.checkin;

import android.content.Context;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.Date;
import java.util.Locale;
import org.json.JSONObject;

/** One line that says whether the ticks reached GitHub. */
public final class Widgets {
    static final Class<?>[] ALL = { Sent.class };
    static final String[][] SHORTCUTS = {
        { "job", "I applied", "job", "checkin://log/application" },
        { "learn", "I learned", "learn", "checkin://log/learning" },
        { "mic", "Say it", "mic", "checkin://log/speak" },
        { "send", "Send now", "send", "checkin://log/send" } };

    public static class Sent extends WidgetKit {
        public Sent() { super(330, 72); }
        @Override void draw(Pen p, JSONObject data, Context c) {
            if (!data.has("from")) {
                p.ground(330, 72, 26, p.col("#a63d2b", "#64261b"));
                p.empty(330, 72, "Check-in", 0xffffffff);
                return;
            }
            long at = data.optLong("at"), age = System.currentTimeMillis() - at;
            String why = data.optString("why");
            boolean bad = age > 26 * 3600_000L || !why.isEmpty(); // a missed hour is no news, a missed day is
            int ink = bad ? p.col("#8f2415", "#ffb9aa") : 0xffffffff, soft = bad ? p.col("#7a3a2e", "#e0a79b") : 0xfffbe0d8;
            p.ground(330, 72, 26, bad ? p.col("#fff1ec", "#2a2220") : p.col("#a63d2b", "#64261b"));

            JSONObject days = data.optJSONObject("days");
            int now = LocalDate.now().getDayOfWeek().getValue() - 1;
            for (int i = 0; i < 7; i++) {
                int x = 22 + i * 13;
                String day = day(i - now);
                if (days != null && days.has(day)) p.line("M" + x + " 18V54", ink, 6);
                else if (i > now || day.compareTo(data.optString("from")) < 0) p.circle(x, 36, 2, soft);
                else if (i == now) p.line("M" + x + " 18V54", soft & 0x73ffffff, 6);
                else p.line("M" + x + " 18V30M" + (x + 2) + " 41V53", ink, 6);
            }
            if (bad) {
                String title = at == 0 ? "Not sent yet" : "Not sent since " + when(at, "EEE", "d MMM");
                p.fit(120, 33, title, 16, 13, 800, ink, -1, 146);
                p.fit(120, 52, why.isEmpty() ? "Open the app to send" : why, 12.5f, 11, 600, soft, -1, 146);
                p.rect(274, 18, 44, 36, 18, ink);
                p.text(296, 41, "Fix", 14, 800, p.col("#ffffff", "#2a1410"), 0, 40);
                p.tap(266, 0, 64, 72, "checkin://open", "Open Check-in to fix it");
                p.says = "Check-in. " + title;
                return;
            }
            p.text(120, 33, "All sent", 18, 800, ink, -1, 96);
            String then = when(at, "EEEE", "d MMM") + " at " + new SimpleDateFormat("HH:mm", Locale.UK).format(new Date(at));
            p.fit(120, 52, then, 12.5f, 10.5f, 600, soft, -1, 94);
            button(p, "job", 240, "Applied", "checkin://log/application", "Log an application");
            button(p, "learn", 291, "Learned", "checkin://log/learning", "Log a lesson");
            p.says = "Check-in, all sent, " + then;
        }
        private static void button(Pen p, String icon, int x, String label, String go, String says) {
            p.circle(x, 28, 19, 0x2effffff);
            p.icon(icon, x - 10, 18, 20, 0xffffffff);
            p.text(x, 62, label, 11, 700, 0xffffffff, 0, 50);
            p.tap(x - 25, 0, 50, 72, go, says);
        }
        private static String when(long at, String near, String far) {
            String then = new SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(new Date(at));
            if (near.equals("EEEE") && then.equals(day(0))) return "today";
            if (near.equals("EEEE") && then.equals(day(-1))) return "yesterday";
            return new SimpleDateFormat(then.compareTo(day(-6)) >= 0 ? near : far, Locale.UK).format(new Date(at));
        }
    }
}
