package eu.toldi.infinityforlemmy.utils;
import eu.toldi.infinityforlemmy.BuildConfig;
import android.util.Base64;

import java.util.HashMap;
import java.util.Map;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;

/**
 * Created by alex on 2/23/18.
 */

public class APIUtils {
    public static final String API_BASE_URI = "https://lemmy.world";
    public static final String REDGIFS_API_BASE_URI = "https://api.redgifs.com";
    public static final String IMGUR_API_BASE_URI = "https://api.imgur.com/3/";
    public static final String STREAMABLE_API_BASE_URI = "https://api.streamable.com";

    public static final String CLIENT_ID = "NOe2iKrPPzwscA";
    public static final String IMGUR_CLIENT_ID = "Client-ID cc671794e0ab397";
    public static final String STATE_KEY = "state";

    public static final String AUTHORIZATION_KEY = "Authorization";
    public static final String AUTHORIZATION_BASE = "bearer ";
    public static final String USER_AGENT_KEY = "User-Agent";
    public static final String USER_AGENT = "Continuity/" + BuildConfig.VERSION_NAME + " (+" + ProjectLinks.REPOSITORY + ")";

    public static final String ID_KEY = "id";
    public static final String DIR_UPVOTE = "1";
    public static final String DIR_UNVOTE = "0";
    public static final String DIR_DOWNVOTE = "-1";

    public static final String TEXT_KEY = "text";
    public static final String URL_KEY = "url";

    public static final String TITLE_KEY = "title";
    public static final String SPOILER_KEY = "spoiler";
    public static final String NSFW_KEY = "nsfw";
    public static final String KIND_KEY = "kind";
    public static final String KIND_SELF = "self";
    public static final String KIND_LINK = "link";
    public static final String KIND_IMAGE = "image";
    public static final String KIND_VIDEO = "video";
    public static final String KIND_CROSSPOST = "crosspost";

    public static final String LINK_KEY = "link";

    public static final String SUBJECT_KEY = "subject";

    public static final String NAME_KEY = "name";

    public static final String ORIGIN_KEY = "Origin";
    public static final String REVEDDIT_ORIGIN = "https://www.reveddit.com";
    public static final String REFERER_KEY = "Referer";
    public static final String REVEDDIT_REFERER = "https://www.reveddit.com/";
    public static final String LEMMYVERSE_API_BASE_URI = "https://data.lemmyverse.net";

    public static Map<String, String> getHttpBasicAuthHeader() {
        Map<String, String> params = new HashMap<>();
        String credentials = String.format("%s:%s", APIUtils.CLIENT_ID, "");
        String auth = "Basic " + Base64.encodeToString(credentials.getBytes(), Base64.NO_WRAP);
        params.put(APIUtils.AUTHORIZATION_KEY, auth);
        return params;
    }

    public static Map<String, String> getHttpJsonHeader() {
        Map<String, String> params = new HashMap<>();
        params.put("accept", "application/json");
        params.put("Content-Type","application/json");
        return params;
    }

    public static Map<String, String> getOAuthHeader(String accessToken) {
        Map<String, String> params = new HashMap<>();
        params.put(APIUtils.AUTHORIZATION_KEY, APIUtils.AUTHORIZATION_BASE + accessToken);
        params.put(APIUtils.USER_AGENT_KEY, APIUtils.USER_AGENT);
        return params;
    }

    public static RequestBody getRequestBody(String s) {
        return RequestBody.create(s, MediaType.parse("text/plain"));
    }

    public static Map<String, String> getRevedditHeader() {
        Map<String, String> params = new HashMap<>();
        params.put(APIUtils.ORIGIN_KEY, APIUtils.REVEDDIT_ORIGIN);
        params.put(APIUtils.REFERER_KEY, APIUtils.REVEDDIT_REFERER);
        params.put(APIUtils.USER_AGENT_KEY, APIUtils.USER_AGENT);
        return params;
    }

    public static Interceptor getOAuthInterceptor(okhttp3.HttpUrl origin, String accessToken) {
        return chain -> {
            okhttp3.HttpUrl url = chain.request().url();
            if (!url.scheme().equals(origin.scheme()) || !url.host().equals(origin.host()) ||
                    url.port() != origin.port() || chain.request().header("Authorization") != null) {
                return chain.proceed(chain.request());
            }
            // The header is enough for Lemmy 0.19 and later; a token in the address would end up in the server's logs.
            Request newRequest = chain.request().newBuilder()
                    .url(url.newBuilder().removeAllQueryParameters("auth").build())
                    .header("Authorization", "Bearer " + accessToken)
                    .build();
            return chain.proceed(newRequest);
        };
    }
}
