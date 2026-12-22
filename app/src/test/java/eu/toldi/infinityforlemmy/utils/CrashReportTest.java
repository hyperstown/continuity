package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.URLDecoder;

public class CrashReportTest {
    private static String log(String stackTrace) {
        return "`` Stacktrace ``\n\n" + stackTrace + "\n\n\n`` END of stacktrace ``\n\n`` Device info ``\n\n"
                + "Report ID: 8e65e9c6-2b24-44f3-9c30-0b2c84791f1e\nDevice ID: dc1515a77d1d4a16\nTimezone ID: Europe/Warsaw\n"
                + "Version release: 15\nVersion incremental : 12368160\nVersion SDK: 35\n\n`` END of Device info ``\n\n"
                + "`` Application info ``\n\nVersion code: 11\nVersion name: 0.2.0-alpha4\n";
    }

    private static CrashReport report(String stackTrace) {
        return CrashReport.parse("22-12-2026 20:48:02.txt", log(stackTrace), "Google Pixel 8");
    }

    @Test
    public void onlyWhatHelpsIsKept() {
        assertEquals("22-12-2026 20:48:02\nContinuity 0.2.0-alpha4 on Google Pixel 8, Android 15 (API 35)\n\n"
                + "java.lang.IllegalStateException: No TableEntryPlugin is found\n\tat a.b.C.d(C.java:1)\n",
                report("java.lang.IllegalStateException: No TableEntryPlugin is found\n\tat a.b.C.d(C.java:1)").toString());
    }

    @Test
    public void tokensAreRemoved() {
        String text = report("java.io.IOException: https://lemmy.example/api/v3/site?auth=abc.def&x=1 "
                + "Authorization: Bearer eyJ0eXAiOiJKV1Qi.eyJzdWIiOiIxIn0.sig\nCaused by: eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2ln").toString();
        assertTrue(text, text.contains("https://lemmy.example/api/v3/site?auth=[removed]&x=1 "));
        assertFalse(text, text.contains("eyJ"));
        assertFalse(text, text.contains("abc.def"));
    }

    @Test
    public void theIssueIsFilledIn() throws Exception {
        String url = report("java.lang.IllegalStateException: No TableEntryPlugin is found\n\tat a.b.C.d(C.java:1)").issueUrl();
        assertTrue(url, url.startsWith("https://github.com/hyperstown/continuity/issues/new?title=Crash%3A+java.lang.IllegalStateException"));
        String text = URLDecoder.decode(url, "UTF-8");
        assertTrue(text, text.contains("Continuity 0.2.0-alpha4 on Google Pixel 8, Android 15 (API 35)"));
        assertTrue(text, text.contains("\tat a.b.C.d(C.java:1)\n```\n"));
        assertFalse(text, text.contains("dc1515a77d1d4a16"));
        assertFalse(text, text.contains("Warsaw"));
    }

    @Test
    public void longStackTracesFitIntoTheAddress() throws Exception {
        StringBuilder stackTrace = new StringBuilder("java.lang.StackOverflowError: stack size 8192KB");
        for (int i = 0; i < 1000; i++) stackTrace.append("\n\tat a.b.C$1.recurse(C.java:").append(i).append(')');
        String url = report(stackTrace.toString()).issueUrl();
        assertTrue("" + url.length(), url.length() <= 7000);
        assertTrue(URLDecoder.decode(url, "UTF-8").endsWith("(cut here; the exported report has the rest)\n```\n"));
    }

    @Test
    public void aLogWithoutAStackTraceStillWorks() {
        assertTrue(CrashReport.parse("x.txt", "Version name: 1.0\n", "Pixel").toString().contains("The log has no stack trace."));
    }
}
