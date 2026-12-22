package eu.toldi.infinityforlemmy.utils;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class LemmyUtils {
    public static String actorID2FullName(String url) {
        String[] splitURL = url.split("/");
        String userName = splitURL[splitURL.length - 1];
        String domain = splitURL[2];
        return (userName.contains("@")) ? userName : userName + "@" + domain;
    }

    public static String qualifiedCommunityName2ActorId(String qualifiedName) {
        String[] splitQualifiedName = qualifiedName.split("@");
        String userName = splitQualifiedName[0];
        String domain = splitQualifiedName[1];
        return "https://" + domain + "/c/" + userName;
    }

    public static String qualifiedUserName2ActorId(String qualifiedName) {
        String[] splitQualifiedName = qualifiedName.split("@");
        String userName = splitQualifiedName[0];
        String domain = splitQualifiedName[1];
        return "https://" + domain + "/u/" + userName;
    }

    /** Splits a full name such as android@lemmy.world into the name and the host, which is empty when it is missing. */
    public static String[] splitFullName(String fullName) {
        int at = fullName.indexOf('@');
        return at < 0 ? new String[]{fullName, ""} : new String[]{fullName.substring(0, at), fullName.substring(at + 1)};
    }

    public static Long dateStringToMills(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) return 0L;
        try {
            return ZonedDateTime.parse(dateStr, DateTimeFormatter.ISO_DATE_TIME.withZone(ZoneId.of("Z")))
                    .toInstant().toEpochMilli();
        } catch (DateTimeParseException e) {
            return 0L;
        }
    }
}
