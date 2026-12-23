package eu.toldi.infinityforlemmy.utils;

import androidx.annotation.Nullable;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import okhttp3.HttpUrl;

public class LemmyUtils {
    public static String actorID2FullName(String url) {
        String[] splitURL = url.split("/");
        String userName = splitURL[splitURL.length - 1];
        String domain = splitURL[2];
        return (userName.contains("@")) ? userName : userName + "@" + domain;
    }

    /**
     * The full name of a person or a community, such as android@lemmy.world. Prefer this to actorID2FullName(): the
     * address does not have to end with the name.
     */
    public static String fullName(String name, String actorId) {
        return name.contains("@") ? name : name + "@" + host(actorId);
    }

    /** The host of an address, with its port if it has one. */
    public static String host(String address) {
        int scheme = address.indexOf("://");
        String rest = scheme < 0 ? address : address.substring(scheme + 3);
        int end = 0;
        while (end < rest.length() && "/?#".indexOf(rest.charAt(end)) < 0) {
            end++;
        }
        return rest.substring(0, end);
    }

    /** The instance that someone typed, as an address such as https://lemmy.world/; null when it is not an address. */
    @Nullable
    public static String instanceUrl(String text) {
        String address = text.trim();
        HttpUrl url = HttpUrl.parse(address.contains("://") ? address : "https://" + address);
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()) {
            return null;
        }
        return url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString();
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
