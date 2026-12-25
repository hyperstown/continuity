package eu.toldi.infinityforlemmy.moderation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ModerationEntryTest {
    private static String person(String key, String name) {
        return ",\"" + key + "\":{\"id\":7,\"name\":\"" + name + "\",\"actor_id\":\"https://a.test/u/" + name + "\"}";
    }

    @Test
    public void aReportShowsWhatItIsAbout() throws JSONException {
        String view = "{\"comment_report\":{\"id\":90,\"original_comment_text\":\"Before\",\"reason\":\"Spam\","
                + "\"published\":\"2026-01-01T00:00:00Z\",\"resolved\":false},\"comment\":{\"id\":71},\"post\":{\"id\":32},"
                + "\"community\":{\"id\":3,\"name\":\"tea\",\"actor_id\":\"https://b.test/c/tea\"}"
                + person("comment_creator", "bob") + person("creator", "ann") + "}";
        Report report = Report.read("comment", new JSONObject(view));
        assertEquals(90, report.getId());
        assertEquals("Before", report.getText());
        assertEquals("bob@a.test", report.getAuthor());
        assertEquals("tea@b.test", report.getCommunity());
        assertEquals("ann@a.test", report.getReporter());
        assertEquals(32, report.getPostId());
        assertEquals(71, report.getCommentId());
        assertFalse(report.isResolved());

        JSONObject answer = new JSONObject(view.replace("\"resolved\":false}", "\"resolved\":true}" + person("resolver", "mod")));
        report.takeAnswer(new JSONObject().put("comment_report_view", answer).toString());
        assertTrue(report.isResolved());
        assertEquals("mod@a.test", report.getResolver());
    }

    @Test
    public void aReportOfAMessageIsAboutNoPost() throws JSONException {
        Report report = Report.read("private_message", new JSONObject("{\"private_message_report\":{\"id\":4,\"original_pm_text\":\"Buy\","
                + "\"reason\":\"Spam\",\"published\":\"2026-01-01T00:00:00Z\",\"resolved\":true},\"private_message\":{\"id\":2}"
                + person("private_message_creator", "bob") + person("creator", "ann") + "}"));
        assertEquals("Buy", report.getText());
        assertEquals("", report.getCommunity());
        assertEquals(0, report.getPostId());
    }

    private static String application(String more, String accepted) {
        return "{\"registration_application\":{\"id\":5,\"answer\":\"I like tea\",\"published\":\"2026-12-01T10:00:00Z\"" + more + "},"
                + "\"creator_local_user\":{\"email\":\"new@example.org\",\"accepted_application\":" + accepted + "}" + person("creator", "newbie");
    }

    @Test
    public void anApplicationKeepsTheDecision() throws JSONException {
        Application application = Application.read(new JSONObject(application("", "false") + "}"));
        assertEquals("newbie@a.test", application.getApplicant());
        assertEquals("I like tea", application.getAnswer());
        assertEquals("new@example.org", application.getEmail());
        assertFalse(application.isDecided());
        assertEquals(Map.of("id", 5, "approve", true), application.write(true, new Decision("Welcome")));
        assertEquals(Map.of("id", 5, "approve", false, "deny_reason", "Too short"), application.write(false, new Decision("Too short")));

        application.takeAnswer("{\"registration_application\":" + application(",\"deny_reason\":\"Too short\"", "false")
                + person("admin", "boss") + "}}");
        assertTrue(application.isDecided());
        assertFalse(application.isAccepted());
        assertEquals("boss@a.test", application.getAdmin());
        assertEquals("Too short", application.getDenial());
    }

    @Test
    public void aBanCanHaveAnEnd() throws JSONException {
        List<BannedPerson> banned = BannedPerson.readAll("{\"banned\":["
                + "{\"person\":{\"id\":7,\"name\":\"troll\",\"actor_id\":\"https://a.test/u/troll\",\"ban_expires\":null}},"
                + "{\"person\":{\"id\":8,\"name\":\"spam\",\"actor_id\":\"https://b.test/u/spam\",\"ban_expires\":\"2027-01-01T00:00:00Z\"}}]}");
        assertEquals("troll@a.test", banned.get(0).getName());
        assertEquals(0, banned.get(0).getEnd());
        assertEquals(1798761600000L, banned.get(1).getEnd());
    }

    @Test
    public void onlyAdministratorsKnowOfApplications() {
        OpenCases reports = OpenCases.readReports("{\"comment_reports\":2,\"post_reports\":1,\"private_message_reports\":null}");
        assertEquals(new OpenCases(1, 2, 0, 0), reports);
        OpenCases all = reports.withApplications("{\"registration_applications\":4}");
        assertEquals(7, all.getAll());
        assertEquals(4, ModerationList.APPLICATIONS.count(all));
        assertEquals(0, ModerationList.LOG.count(all));
    }

    // The log

    private static String entry(String key, int id, String flag, int day, String more) {
        return "{\"" + key + "\":{\"id\":" + id + "," + flag + ",\"when_\":\"2026-01-" + (day < 10 ? "0" : "") + day + "T00:00:00Z\"}" + more + "}";
    }

    @Test
    public void theLogNamesWhomAnEntryIsAbout() {
        List<List<LogEntry>> lists = LogEntry.Companion.readLists("{\"banned\":[" + entry("mod_ban", 1, "\"banned\":false", 3,
                person("banned_person", "bob") + person("moderator", "mod")) + "],\"added\":["
                + entry("mod_add", 1, "\"removed\":true", 2, person("modded_person", "ann")) + "],\"removed_comments\":["
                + entry("mod_remove_comment", 1, "\"removed\":true,\"reason\":\"Rude\"", 1, ",\"comment\":{\"id\":9,\"content\":\"Hi\"},"
                + "\"post\":{\"id\":4,\"name\":\"Tea\"}" + person("commenter", "eve")) + "]}");
        LogEntry unban = lists.get(LogAction.BAN.ordinal()).get(0);
        assertEquals("bob@a.test", unban.getPerson());
        assertEquals("mod@a.test", unban.getModerator());
        assertTrue(unban.isUndoing());
        LogEntry dismissal = lists.get(LogAction.APPOINT_ADMIN.ordinal()).get(0);
        assertEquals("ann@a.test", dismissal.getPerson());
        assertEquals("", dismissal.getModerator());
        assertTrue(dismissal.isUndoing());
        LogEntry removal = lists.get(LogAction.REMOVE_COMMENT.ordinal()).get(0);
        assertEquals("Hi", removal.getText());
        assertEquals("eve@a.test", removal.getPerson());
        assertEquals("Rude", removal.getReason());
        assertEquals(4, removal.getPostId());
        assertEquals(9, removal.getCommentId());
        assertFalse(removal.isUndoing());
    }

    private static String page(int[] locks, int[] bans) {
        List<String> locked = new ArrayList<>();
        for (int day : locks) {
            locked.add(entry("mod_lock_post", day, "\"locked\":true", day, ",\"post\":{\"id\":1,\"name\":\"Tea\"}"));
        }
        List<String> banned = new ArrayList<>();
        for (int day : bans) {
            banned.add(entry("mod_ban", day, "\"banned\":true", day, person("banned_person", "bob")));
        }
        return "{\"locked_posts\":[" + String.join(",", locked) + "],\"banned\":[" + String.join(",", banned) + "]}";
    }

    private static List<Integer> take(LogPages pages, String page) {
        List<Integer> days = new ArrayList<>();
        for (ModerationEntry entry : pages.take(page).items) {
            days.add(entry.getId());
        }
        return days;
    }

    @Test
    public void theListsOfTheLogBecomeOne() {
        LogPages pages = new LogPages(page -> null);
        // The next locks can be from the 7th or older, so older bans have to wait.
        assertEquals(List.of(9, 8, 7), take(pages, page(new int[]{9, 7}, new int[]{8, 2})));
        assertEquals(List.of(6, 5), take(pages, page(new int[]{6, 5}, new int[]{})));
        assertEquals(List.of(4, 2, 1), take(pages, page(new int[]{4, 1}, new int[]{})));
    }

    @Test
    public void theLogEndsWithAnEmptyPage() {
        LogPages pages = new LogPages(page -> null);
        assertFalse(pages.take(page(new int[]{9}, new int[]{3})).isLast);
        var last = pages.take(page(new int[]{}, new int[]{}));
        assertTrue(last.isLast);
        assertEquals(1, last.items.size());
        assertEquals(3, last.items.get(0).getId());
    }
}
