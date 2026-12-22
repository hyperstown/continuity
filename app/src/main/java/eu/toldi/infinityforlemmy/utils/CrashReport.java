package eu.toldi.infinityforlemmy.utils;

import androidx.annotation.NonNull;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One crash from CrashyReporter's logs, reduced to what helps to fix it: when it happened, the app version, the device
 * and the stack trace. The logs also hold a device ID, the time zone, the launcher and the like, which nobody should
 * have to publish to report a crash, and an error message can quote an address or header with a login token.
 */
public final class CrashReport {
    // GitHub answers 414 to addresses above about 8 kB.
    private static final int MAX_ISSUE_URL_LENGTH = 7000;
    private static final Pattern STACK_TRACE = Pattern.compile("`` Stacktrace ``(.*?)`` END of stacktrace ``", Pattern.DOTALL);
    private static final Pattern SECRET_PARAMETER = Pattern.compile("(?i)\\b(auth|jwt|token|password)=[^&\\s\"']+");
    private static final Pattern BEARER_TOKEN = Pattern.compile("(?i)\\bbearer\\s+[a-z0-9._~+/=-]+");
    private static final Pattern JSON_WEB_TOKEN = Pattern.compile("\\beyJ[A-Za-z0-9_-]{6,}\\.[A-Za-z0-9_-]+\\.?[A-Za-z0-9_-]*");

    private final String time;
    private final String environment;
    private final String stackTrace;

    private CrashReport(String time, String environment, String stackTrace) {
        this.time = time;
        this.environment = environment;
        this.stackTrace = stackTrace;
    }

    /**
     * @param fileName the log's file name, which is the time of the crash
     * @param device   the device's maker and model
     */
    @NonNull
    public static CrashReport parse(@NonNull String fileName, @NonNull String log, @NonNull String device) {
        Matcher stackTrace = STACK_TRACE.matcher(log);
        String environment = "Continuity " + value(log, "Version name") + " on " + device
                + ", Android " + value(log, "Version release") + " (API " + value(log, "Version SDK") + ")";
        return new CrashReport(fileName.replaceFirst("\\.txt$", ""), environment,
                withoutSecrets(stackTrace.find() ? stackTrace.group(1).trim() : "The log has no stack trace."));
    }

    /** The report as text, for the list, a file or a message. */
    @NonNull
    @Override
    public String toString() {
        return time + "\n" + environment + "\n\n" + stackTrace + "\n";
    }

    /** The address of a new issue in Continuity's tracker with the report filled in, for the user to review and send. */
    @NonNull
    public String issueUrl() {
        String exception = stackTrace.split("\n", 2)[0];
        String title = "Crash: " + (exception.length() > 120 ? exception.substring(0, 120) + "…" : exception);
        String start = ProjectLinks.NEW_ISSUE + "?title=" + encode(title) + "&body=" + encode(
                "**What were you doing when it crashed?**\n\n\n\n**App and device**\n\n" + environment
                        + "\n\n**Stack trace**\n\n```\n");
        String end = encode("```\n");
        String cut = encode("… (cut here; the exported report has the rest)\n");
        StringBuilder lines = new StringBuilder();
        int room = MAX_ISSUE_URL_LENGTH - start.length() - end.length() - cut.length();
        for (String line : stackTrace.split("\n")) {
            String encoded = encode(line + "\n");
            if (lines.length() + encoded.length() > room) {
                lines.append(cut);
                break;
            }
            lines.append(encoded);
        }
        return start + lines + end;
    }

    private static String value(String log, String name) {
        Matcher value = Pattern.compile("^" + Pattern.quote(name) + "\\s*: *(.+)$", Pattern.MULTILINE).matcher(log);
        return value.find() ? value.group(1).trim() : "?";
    }

    private static String withoutSecrets(String text) {
        text = SECRET_PARAMETER.matcher(text).replaceAll("$1=[removed]");
        text = BEARER_TOKEN.matcher(text).replaceAll("Bearer [removed]");
        return JSON_WEB_TOKEN.matcher(text).replaceAll("[removed]");
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            // Every Java runtime supports UTF-8.
            throw new AssertionError(e);
        }
    }
}
