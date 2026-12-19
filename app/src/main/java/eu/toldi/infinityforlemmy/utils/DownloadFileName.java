package eu.toldi.infinityforlemmy.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

import okhttp3.HttpUrl;
import okhttp3.MediaType;

/**
 * The name and type a downloaded file is saved under.
 *
 * <p>Names come from the post or the link, but the server knows what it sent: a pict-rs image asked for with
 * {@code ?format=webp}, or a PNG behind a post that is named {@code .jpg}. A file saved with the wrong extension, or
 * with only {@code image/*} as its type, is misread by galleries and other apps, and Android adds a second extension
 * when a name and its type disagree.
 */
public final class DownloadFileName {
    /** Extensions and their types; the first extension of a type is the one a renamed file gets. */
    private static final String[][] TYPES = {
            {"jpg", "image/jpeg"}, {"jpeg", "image/jpeg"}, {"png", "image/png"}, {"gif", "image/gif"},
            {"webp", "image/webp"}, {"avif", "image/avif"}, {"heic", "image/heic"}, {"bmp", "image/bmp"},
            {"mp4", "video/mp4"}, {"m4v", "video/mp4"}, {"webm", "video/webm"}, {"mkv", "video/x-matroska"},
            {"mov", "video/quicktime"}, {"3gp", "video/3gpp"},
    };

    public final String name;
    public final String mimeType;

    private DownloadFileName(String name, String mimeType) {
        this.name = name;
        this.mimeType = mimeType;
    }

    public boolean isVideo() {
        return mimeType.startsWith("video/");
    }

    /**
     * The file name in a URL's path, without its query. For Lemmy's image proxy ({@code /api/v3/image_proxy} and
     * Lemmy 1.0's {@code /api/v4/image/proxy}), the name in the proxied URL.
     */
    @NonNull
    public static String fromUrl(@Nullable String url, @NonNull String fallback) {
        HttpUrl parsed = url == null ? null : HttpUrl.parse(url);
        if (parsed == null) {
            return fallback;
        }
        String path = parsed.encodedPath();
        String proxied = parsed.queryParameter("url");
        if (proxied != null && (path.endsWith("/image_proxy") || path.endsWith("/image/proxy"))) {
            return fromUrl(proxied, fallback);
        }
        List<String> segments = parsed.pathSegments();
        String last = clean(segments.get(segments.size() - 1));
        return last.isEmpty() ? fallback : last;
    }

    /**
     * @param fileName    the name the caller chose
     * @param defaultType the type to save as when neither the server nor the name says: video/mp4 for videos,
     *                    image/gif for GIFs and image/jpeg for images
     * @param contentType the Content-Type the server sent, if any
     */
    @NonNull
    public static DownloadFileName resolve(@Nullable String fileName, @NonNull String defaultType,
                                           @Nullable String contentType) {
        String name = fileName == null ? "" : clean(fileName);
        while (name.endsWith(".")) {
            name = name.substring(0, name.length() - 1);
        }
        if (name.isEmpty()) {
            name = "download";
        }
        int dot = name.lastIndexOf('.');
        String extension = dot > 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : null;
        String nameType = typeOfExtension(extension);

        String type = sentType(contentType);
        if (type == null) {
            // Without a type from the server, trust the name unless it contradicts the download: a video named
            // after its GIF preview is still saved as a video.
            boolean sameKind = nameType != null
                    && nameType.substring(0, 6).equals(defaultType.substring(0, 6));
            type = sameKind ? nameType : defaultType;
        }

        if (type.equals(nameType)) {
            return new DownloadFileName(name.substring(0, dot + 1) + extension, type);
        }
        // Replace an extension that names another media type; keep anything else, such as a dot in a title.
        String base = nameType != null ? name.substring(0, dot) : name;
        return new DownloadFileName(base + "." + extensionOfType(type), type);
    }

    /** The image or video type in a Content-Type header that this class knows an extension for. */
    @Nullable
    private static String sentType(@Nullable String contentType) {
        MediaType parsed = contentType == null ? null : MediaType.parse(contentType);
        if (parsed == null) {
            return null;
        }
        String type = (parsed.type() + "/" + parsed.subtype()).toLowerCase(Locale.ROOT);
        if (type.equals("image/jpg") || type.equals("image/pjpeg")) {
            type = "image/jpeg";
        }
        return extensionOfType(type) == null ? null : type;
    }

    @Nullable
    private static String typeOfExtension(@Nullable String extension) {
        for (String[] row : TYPES) {
            if (row[0].equals(extension)) {
                return row[1];
            }
        }
        return null;
    }

    @Nullable
    private static String extensionOfType(String type) {
        for (String[] row : TYPES) {
            if (row[1].equals(type)) {
                return row[0];
            }
        }
        return null;
    }

    /** Replaces the characters FAT file systems, such as SD cards, do not allow in a name. */
    private static String clean(String name) {
        StringBuilder out = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            out.append(c < ' ' || c == 0x7f || "\"*/:<>?\\|".indexOf(c) >= 0 ? '_' : c);
        }
        return out.toString().trim();
    }
}
