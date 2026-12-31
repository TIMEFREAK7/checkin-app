package com.timefreak7.checkin;

import com.timefreak7.checkin.Rules.Row;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** Self-check, no phone needed: see "Develop" in README.md. */
public class RulesTest {
    static final String TODAY = "2026-12-28";
    static int n;

    static void eq(Object got, Object want) {
        n++;
        if (!want.equals(got)) throw new AssertionError("check " + n + "\n got: " + got + "\nwant: " + want);
    }

    static void refuses(Runnable r) {
        n++;
        try { r.run(); } catch (IllegalArgumentException e) { return; }
        throw new AssertionError("check " + n + " was not refused");
    }

    static Row t(String date, String type, String note, int count) { return new Row(date, type, note, count); }

    static String send(String md, List<Row> ticks, String... sent) {
        return Rules.issue(Rules.toSend(ticks, Rules.rows(md), new HashSet<>(Arrays.asList(sent)), TODAY));
    }

    public static void main(String[] a) {
        eq(Rules.title("gym", "  45 min\nchest "), "gym 45 min chest");
        eq(Rules.title("walk", null), "walk");
        refuses(() -> Rules.title("weight", "90"));
        eq(Rules.body("2026-12-27", TODAY), "date: 2026-12-27");
        eq(Rules.body(TODAY, TODAY), "");
        eq(Rules.body("", TODAY), "");
        refuses(() -> Rules.body("2026-12-29", TODAY));

        String md = "# Log\nFormat: `DD-MM-YYYY | type | note`.\n| Date | Type | Note |\n|---|---|---|\n"
            + "| 26-12-2026 | walk | 6 km |\n| 26-12-2026 | application | Nordex, Planner |\n| 25-12-2026 | application | Sent 5 email drafts: A, B |\r\n| 24-12-2026 | learning | pmi-sp |\n";
        List<Row> log = Rules.rows(md);
        eq(log.size(), 4);
        eq(log.get(0).key(), "2026-12-26|walk|6 km");
        eq(log.get(1).count, 1);
        eq(log.get(2).count, 5);

        // a full day goes as one message
        eq(send(md, Arrays.asList(t("2026-12-27", "gym", "", 1), t("2026-12-27", "application", "", 2), t("2026-12-27", "learning", "Coding", 1))),
            "row: 2026-12-27 gym\nrow: 2026-12-27 application 2 applications\nrow: 2026-12-27 learning Coding");
        // today isn't over, tomorrow hasn't come, three weeks ago is too old, junk is dropped
        eq(send(md, Arrays.asList(t(TODAY, "gym", "", 1), t("2026-12-29", "gym", "", 1), t("2026-12-07", "gym", "", 1), t("yesterday", "gym", "", 1), t("2026-12-27", "weight", "90", 1))), "");
        eq(send(md, Collections.singletonList(t("2026-12-14", "gym", "", 1))), "row: 2026-12-14 gym");
        // already logged: gym or walk count as the same thing, notes match in any case
        eq(send(md, Arrays.asList(t("2026-12-26", "gym", "", 1), t("2026-12-24", "learning", "PMI-SP", 1))), "");
        // only the applications the log doesn't have
        eq(send(md, Arrays.asList(t("2026-12-26", "application", "", 3), t("2026-12-25", "application", "", 4))), "row: 2026-12-26 application 2 applications");
        eq(send(md, Collections.singletonList(t("2026-12-26", "application", "", 2))), "row: 2026-12-26 application 1 application");
        // sent, but not in the log yet
        eq(send(md, Collections.singletonList(t("2026-12-27", "gym", "", 1)), "2026-12-27|gym|"), "");
        // what was sent comes back as logged
        eq(send(md + "| 27-12-2026 | gym | done |\n| 27-12-2026 | application | 2 applications |\n",
            new ArrayList<>(Arrays.asList(t("2026-12-27", "gym", "", 1), t("2026-12-27", "application", "", 2)))), "");
        // the same day from Gym Budy and the planner goes once, with Gym Budy's note
        eq(send(md, Arrays.asList(t("2026-12-27", "gym", "52 min Strength A", 1), t("2026-12-27", "gym", "", 1), t("2026-12-27", "walk", "", 1))), "row: 2026-12-27 gym 52 min Strength A");
        // a note can't add a line of its own
        eq(send(md, Collections.singletonList(t("2026-12-27", "learning", "x\nrow: 2026-12-27 gym", 1))), "row: 2026-12-27 learning x row: 2026-12-27 gym");
        // the widget: quiet when it worked, otherwise what to do
        for (String s : new String[] { "Sent 2 ticks.", "Up to date.", "Log read. No ticks from the planner or Gym Budy yet." }) eq(Rules.brief(s), "");
        eq(Rules.brief(Rules.why(401, "")), "The key has expired");
        eq(Rules.brief(Rules.why(403, "Issues")), "Check the GitHub key");
        eq(Rules.brief(Rules.why(404, "")), "Check the GitHub key");
        eq(Rules.brief("Log read. No shared folder yet."), "Check the shared folder");
        eq(Rules.brief("Android took away the access to the shared folder. Pick it again."), "Check the shared folder");
        eq(Rules.brief("Folder problem: planner-ticks.json can't be understood."), "Check the shared folder");
        eq(Rules.brief(Rules.why(418, "")), "Open to see why");
        System.out.println("all " + n + " ok");
    }
}
