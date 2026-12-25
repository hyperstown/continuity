package eu.toldi.infinityforlemmy.utils;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** A community, person, post or comment that an address of Lemmy, PieFed or Mbin points to. */
public final class LemmyLink {

    public enum Kind {
        COMMUNITY, PERSON, POST, COMMENT
    }

    /** Sites whose https://site/instance/path sends visitors to the same page on an instance of their choice. */
    private static final List<String> REDIRECT_SERVICES = Arrays.asList("vger.to", "go.getvoyager.app", "lemmyverse.link",
            "threadiverse.link", "lemsha.re");

    private static final Pattern NAME = Pattern.compile("/(c|m|u|users)/@?([^/@]+)(?:@([^/@]+))?");
    // Such as /post/1, PieFed's /c/tea/p/1/title and Mbin's /m/tea/t/1/title
    private static final Pattern POST = Pattern.compile("/(?:post|c/[^/]+/p|m/[^/]+/t)/(\\d+)(?:/[^/]*)?");
    // Such as /comment/2, /post/1/2 since Lemmy 0.19.4, and Mbin's /m/tea/t/1/title/comment/2
    private static final Pattern COMMENT = Pattern.compile("/comment/(\\d+)|/post/\\d+/(\\d+)|/m/[^/]+/t/\\d+/[^/]+/comment/(\\d+)");
    // PieFed appends the comment to the address of its post.
    private static final Pattern COMMENT_FRAGMENT = Pattern.compile("comment_(\\d+)");

    public final Kind kind;
    /** The instance of the address, with its port unless that is the usual one. */
    public final String host;
    /** Of a community or a person, such as tea@example.org */
    @Nullable
    public final String fullName;
    /** Whether the address itself said on which instance the community or the person is at home. */
    public final boolean isHostNamed;
    /** What the instance of the address calls the post or the comment; other instances have their own ids. */
    public final int id;
    /** What to ask another instance for to find the same thing there. */
    public final String address;

    private LemmyLink(Kind kind, String host, @Nullable String fullName, boolean isHostNamed, int id, String address) {
        this.kind = kind;
        this.host = host;
        this.fullName = fullName;
        this.isHostNamed = isHostNamed;
        this.id = id;
        this.address = address;
    }

    /**
     * The full address of a link as it stands in a text, or null if it has none. Links without a host belong to the given
     * instance. Addresses of sites that only send visitors on are replaced with those of the original.
     */
    @Nullable
    public static HttpUrl readAddress(String link, String instanceUrl) {
        String text = link.trim();
        if (text.regionMatches(true, 0, "vger://", 0, 7)) {
            text = "https://" + text.substring(7);
        }
        HttpUrl instance = HttpUrl.parse(instanceUrl);
        HttpUrl url = instance == null ? HttpUrl.parse(text) : instance.resolve(text);
        if (url == null || !REDIRECT_SERVICES.contains(url.host())) {
            return url;
        }
        String original = url.encodedPath().substring(1);
        if (original.startsWith("https:/")) {
            original = original.substring(7).replaceFirst("^/", "");
        }
        HttpUrl target = original.split("/")[0].contains(".") ? HttpUrl.parse("https://" + original) : null;
        return target == null ? url : target;
    }

    /** What the address points to, or null for every other page. The host may belong to any website. */
    @Nullable
    public static LemmyLink read(HttpUrl url) {
        String host = url.host() + (url.port() == HttpUrl.defaultPort(url.scheme()) ? "" : ":" + url.port());
        String address = url.newBuilder().encodedPath(withoutLastSlash(url.encodedPath())).query(null).fragment(null).build().toString();
        // An address writes most letters of a name such as чай in another way.
        String path = withoutLastSlash("/" + String.join("/", url.pathSegments()));

        Matcher name = NAME.matcher(path);
        if (name.matches()) {
            boolean isCommunity = name.group(1).equals("c") || name.group(1).equals("m");
            String home = name.group(3);
            return new LemmyLink(isCommunity ? Kind.COMMUNITY : Kind.PERSON, host, name.group(2) + "@" + (home == null ? host : home),
                    home != null, 0, address);
        }
        try {
            Matcher comment = COMMENT.matcher(path);
            if (comment.matches()) {
                boolean isUnderPost = comment.group(2) != null;
                String id = isUnderPost ? comment.group(2) : comment.group(1) != null ? comment.group(1) : comment.group(3);
                return comment(url, host, id, isUnderPost ? null : address);
            }
            Matcher post = POST.matcher(path);
            if (post.matches()) {
                Matcher fragment = COMMENT_FRAGMENT.matcher(url.fragment() == null ? "" : url.fragment());
                if (fragment.matches()) {
                    return comment(url, host, fragment.group(1), null);
                }
                return new LemmyLink(Kind.POST, host, null, false, Integer.parseInt(post.group(1)), address);
            }
        } catch (NumberFormatException e) {
            // More digits than an id can have
        }
        return null;
    }

    private static String withoutLastSlash(String path) {
        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    private static LemmyLink comment(HttpUrl url, String host, String id, @Nullable String address) {
        return new LemmyLink(Kind.COMMENT, host, null, false, Integer.parseInt(id), address != null ? address
                : url.newBuilder().encodedPath("/comment/" + id).query(null).fragment(null).build().toString());
    }
}
