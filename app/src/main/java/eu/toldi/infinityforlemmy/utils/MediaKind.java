package eu.toldi.infinityforlemmy.utils;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** What an address shows, as far as its content type or its file name tells. */
public enum MediaKind {
    IMAGE, GIF, VIDEO,
    /** A page, or something the app has no viewer for */
    NONE;

    private static final List<String> IMAGES = Arrays.asList("jpg", "jpeg", "png", "webp", "avif");
    // Imgur calls its videos .gifv.
    private static final List<String> VIDEOS = Arrays.asList("mp4", "webm", "gifv", "mov", "m4v");
    private static final List<String> SOUNDS = Arrays.asList("aac", "m4a", "mp3", "oga", "ogg", "wav");

    public static MediaKind of(@Nullable String contentType, @Nullable String url) {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (type.startsWith("video/")) {
            return VIDEO;
        } else if (type.startsWith("image/gif")) {
            return GIF;
        } else if (type.startsWith("image/") && !type.startsWith("image/svg")) {
            return IMAGE;
        }
        // Not every instance sends the type, and some websites answer Lemmy with a page instead of the picture.
        String ending = getEnding(url);
        if (VIDEOS.contains(ending)) {
            return VIDEO;
        } else if (ending.equals("gif")) {
            return GIF;
        }
        return IMAGES.contains(ending) ? IMAGE : NONE;
    }

    /** Whether it is something to listen to, which the app leaves to browsers. */
    public static boolean isSound(@Nullable String url) {
        return SOUNDS.contains(getEnding(url));
    }

    private static String getEnding(@Nullable String url) {
        String name = DownloadFileName.fromUrl(url, "").toLowerCase(Locale.ROOT);
        return name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : "";
    }
}
