package com.timefreak7.checkin;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What to send and what is already logged. No Android in here, so test/RulesTest.java runs on the laptop. */
final class Rules {
    static final List<String> TYPES = Arrays.asList("gym", "walk", "application", "learning", "pcc", "other");
    static final int DAYS = 14;

    /** date is YYYY-MM-DD. count only matters for applications: one row can stand for several. */
    static final class Row {
        final String date, type, note;
        final int count;
        Row(String date, String type, String note, int count) { this.date = date; this.type = type; this.note = note; this.count = count; }
        String key() { return date + "|" + type + "|" + note; }
    }

    static String clean(String s) { return s == null ? "" : s.replaceAll("\\s+", " ").trim(); }

    /** The check-in job reads an issue's title: first word is the type, the rest is the note. */
    static String title(String type, String note) {
        if (!TYPES.contains(type)) throw new IllegalArgumentException("Pick a type first.");
        return (type + " " + clean(note)).trim();
    }

    /** A "date:" line only for an earlier day. */
    static String body(String day, String today) {
        if (day == null || !day.matches("\\d{4}-\\d\\d-\\d\\d") || day.equals(today)) return "";
        if (day.compareTo(today) > 0) throw new IllegalArgumentException("That date is in the future.");
        return "date: " + day;
    }

    private static final Pattern LINE = Pattern.compile("^\\|\\s*(\\d\\d)-(\\d\\d)-(\\d{4})\\s*\\|\\s*([^|]*?)\\s*\\|\\s*([^|]*?)\\s*\\|$");
    private static final Pattern SEVERAL = Pattern.compile("^(?:sent )?(\\d{1,2}) (?:email|application)", Pattern.CASE_INSENSITIVE);

    /** The rows of checkin.md, in its order. */
    static List<Row> rows(String md) {
        List<Row> all = new ArrayList<>();
        for (String l : md.split("\n")) {
            Matcher m = LINE.matcher(l.trim());
            if (!m.matches()) continue;
            Matcher n = SEVERAL.matcher(m.group(5));
            all.add(new Row(m.group(3) + "-" + m.group(2) + "-" + m.group(1), m.group(4), m.group(5), n.find() ? Integer.parseInt(n.group(1)) : 1));
        }
        return all;
    }

    /** Ticks of finished days, at most two weeks back, that the log doesn't have yet. */
    static List<Row> toSend(List<Row> ticks, List<Row> log, Set<String> sent, String today) {
        String oldest = LocalDate.parse(today).minusDays(DAYS).toString();
        List<Row> out = new ArrayList<>();
        for (Row t : ticks) {
            if (!t.date.matches("\\d{4}-\\d\\d-\\d\\d") || !TYPES.contains(t.type)) continue;
            if (t.date.compareTo(today) >= 0 || t.date.compareTo(oldest) < 0) continue;
            // The planner and Gym Budy can both hold the same day's gym or walk: the first one goes.
            if (moved(t) && out.stream().anyMatch(o -> moved(o) && o.date.equals(t.date))) continue;
            Row r = missing(t, log);
            if (r != null && !sent.contains(r.key())) out.add(r);
        }
        return out;
    }

    private static Row missing(Row t, List<Row> log) {
        String note = clean(t.note);
        int apps = 0;
        for (Row l : log) {
            if (!l.date.equals(t.date)) continue;
            // Gym or walk: either one makes the day, so one row is enough.
            if (moved(t) && moved(l)) return null;
            if (!l.type.equals(t.type)) continue;
            if (t.type.equals("application")) apps += l.count;
            else if (l.note.equalsIgnoreCase(note.isEmpty() ? "done" : note)) return null;
        }
        if (!t.type.equals("application")) return new Row(t.date, t.type, note, 1);
        int left = t.count - apps; // some may be logged already, with the company's name
        return left < 1 ? null : new Row(t.date, t.type, left + (left == 1 ? " application" : " applications"), left);
    }

    private static boolean moved(Row r) { return r.type.equals("gym") || r.type.equals("walk"); }

    /** One issue for all rows, so one job on GitHub logs them together. */
    static String issue(List<Row> rows) {
        StringBuilder b = new StringBuilder();
        for (Row r : rows) b.append("row: ").append(r.date).append(' ').append(title(r.type, r.note)).append('\n');
        return b.toString().trim();
    }

    /** Plain-English reason for a refused call, naming the setting to fix. */
    /** What stopped a run, short enough for the widget. "" when the ticks got through. */
    static String brief(String said) {
        if (said.startsWith("Sent") || said.startsWith("Up to date") || said.startsWith("Log read. No ticks")) return "";
        if (said.equals("No GitHub key yet.")) return "Add the GitHub key";
        if (said.contains("expired")) return "The key has expired";
        if (said.contains(" key ") || said.contains("key.")) return "Check the GitHub key";
        return said.toLowerCase(Locale.UK).contains("folder") ? "Check the shared folder" : "Open to see why";
    }

    static String why(int status, String permission) {
        if (status == 401) return "GitHub doesn't accept the key. It has expired or was deleted.";
        if (status == 403) return "The key is missing \"" + permission + "\" for akuma-briefs.";
        if (status == 404) return "The key can't see akuma-briefs. Add it under Repository access.";
        return String.format(Locale.UK, "GitHub answered %d.", status);
    }
}
