package eu.toldi.infinityforlemmy.network;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Helps out when an instance's image proxy fails.
 *
 * <p>Many Lemmy instances load images from other sites for their users, through {@code /api/v3/image_proxy?url=...}
 * (Lemmy 1.0: {@code /api/v4/image/proxy}), so that those sites do not learn who looks at them. A failure can stick:
 * Lemmy lets caches keep its error answers for a week. So when a cache answers with an error, the request is repeated
 * with an address that no cache has seen. That only involves the same instance and is always done.
 *
 * <p>If the instance still cannot get the image, it can only come from the address the proxy was asked for. The server
 * there sees the user's IP address, which is what the proxy prevents, and somebody can host an image that only fails
 * for instances. So that is up to the user: see {@link Mode}. An address can contain another instance's proxy, and is
 * then followed one server at a time.
 */
public final class ImageProxyFallback implements Interceptor {
    public enum Mode {
        /** Offer it where the image would be, and load it once the user agrees. */
        ASK("ask"),
        ALWAYS("always"),
        NEVER("never");

        public final String value;

        Mode(String value) {
            this.value = value;
        }

        @NonNull
        public static Mode fromValue(@Nullable String value) {
            for (Mode mode : values()) {
                if (mode.value.equals(value)) {
                    return mode;
                }
            }
            return ASK;
        }
    }

    private static final long DAY = 24 * 60 * 60 * 1000L;
    private static volatile Mode mode = Mode.ASK;
    // Both are by an image's address and are forgotten when the app stops. An image that loaded stays in the image cache.
    /** How many of an image's sources the user agreed to. */
    private static final Map<String, Integer> agreed = new ConcurrentHashMap<>();
    /** Images for which every server that was asked answered with an error. */
    private static final Set<String> failed = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public static void setMode(@NonNull Mode mode) {
        ImageProxyFallback.mode = mode;
    }

    /**
     * The server the user can be asked about, for an image that did not load: the next one that has it. Null if the
     * image does not come through a proxy, no server answered (the phone may be offline), every server has been asked,
     * or the user does not want to be asked.
     */
    @Nullable
    public static String nextServer(@Nullable String imageUrl) {
        HttpUrl url = imageUrl == null ? null : HttpUrl.parse(imageUrl);
        if (url == null || mode != Mode.ASK || !failed.contains(url.toString())) {
            return null;
        }
        List<HttpUrl> sources = sources(url);
        int next = agreedSources(url);
        return next < sources.size() ? sources.get(next).host() : null;
    }

    /** The user agreed to load this image from {@link #nextServer}. */
    public static void agree(@NonNull String imageUrl) {
        HttpUrl url = HttpUrl.parse(imageUrl);
        if (url != null) {
            synchronized (agreed) {
                agreed.put(url.toString(), agreedSources(url) + 1);
            }
        }
    }

    private static int agreedSources(HttpUrl url) {
        Integer sources = agreed.get(url.toString());
        return sources == null ? 0 : sources;
    }

    /** The address a proxied image comes from, or null if this is not a proxied image. */
    @Nullable
    public static HttpUrl source(@NonNull HttpUrl url) {
        String path = url.encodedPath();
        String source = path.endsWith("/image_proxy") || path.endsWith("/image/proxy") ? url.queryParameter("url") : null;
        return source == null ? null : HttpUrl.parse(source);
    }

    /** Where a proxied image comes from, from the proxy's own source to the site that has it. */
    @NonNull
    static List<HttpUrl> sources(@NonNull HttpUrl url) {
        List<HttpUrl> sources = new ArrayList<>();
        // Nobody nests proxies this deep in good faith.
        for (HttpUrl source = source(url); source != null && sources.size() < 5; source = source(source)) {
            sources.add(source);
        }
        return sources;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        List<HttpUrl> sources = sources(request.url());
        if (sources.isEmpty()) {
            return chain.proceed(request);
        }
        Response response = proceedPastCaches(chain, request);
        Mode mode = ImageProxyFallback.mode;
        int allowed = mode == Mode.NEVER ? 0 : mode == Mode.ALWAYS ? sources.size() : Math.min(sources.size(), agreedSources(request.url()));
        for (int i = 0; i < allowed && !response.isSuccessful(); i++) {
            response.close();
            // Anything meant for the instance is none of another server's business.
            response = proceedPastCaches(chain, request.newBuilder().url(sources.get(i))
                    .removeHeader("Authorization").removeHeader("Cookie").build());
        }
        if (response.isSuccessful()) {
            failed.remove(request.url().toString());
        } else {
            failed.add(request.url().toString());
        }
        return response;
    }

    /** Repeats a request to an image proxy that a cache answered with an error, with an address no cache has seen. */
    private static Response proceedPastCaches(Chain chain, Request request) throws IOException {
        Response response = chain.proceed(request);
        // Only caches add an Age. Without one the server has just failed by itself, and asking again would not help.
        if (response.isSuccessful() || response.header("Age") == null || source(request.url()) == null) {
            return response;
        }
        response.close();
        // Lemmy ignores the parameter. It changes once a day, so that caches can still help with these requests.
        HttpUrl uncached = request.url().newBuilder()
                .setQueryParameter("retry", String.valueOf(System.currentTimeMillis() / DAY)).build();
        return chain.proceed(request.newBuilder().url(uncached).build());
    }
}
