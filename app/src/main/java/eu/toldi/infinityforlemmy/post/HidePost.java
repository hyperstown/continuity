package eu.toldi.infinityforlemmy.post;

import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import retrofit2.Retrofit;

public final class HidePost {
    private HidePost() { }

    public static Set<String> getHiddenIds(SharedPreferences preferences, String account, String instance) {
        return preferences.getStringSet(preferenceKey(account, instance), Collections.emptySet());
    }

    /** Without an account, only this device remembers it. The listener gets no post. */
    public static void setHidden(Retrofit retrofit, SharedPreferences preferences, String account, String token,
                                 int postId, boolean hidden, ApiCall.Listener<Post> listener) {
        String instance = retrofit.baseUrl().toString();
        if (token == null || token.isEmpty()) {
            remember(preferences, account, instance, postId, hidden);
            listener.onSuccess(null);
            return;
        }
        Map<String, Object> request = Map.of("post_ids", Collections.singletonList(postId), "hide", hidden);
        ApiCall.start(retrofit.create(LemmyAPI.class).setPostsHidden("Bearer " + token, request), body -> {
            remember(preferences, account, instance, postId, hidden);
            return null;
        }, listener);
    }

    private static synchronized void remember(SharedPreferences preferences, String account, String instance,
                                              int postId, boolean hidden) {
        Set<String> ids = new HashSet<>(getHiddenIds(preferences, account, instance));
        if (hidden) {
            ids.add(Integer.toString(postId));
        } else {
            ids.remove(Integer.toString(postId));
        }
        preferences.edit().putStringSet(preferenceKey(account, instance), ids).apply();
    }

    private static String preferenceKey(String account, String instance) {
        String origin = instance.endsWith("/") ? instance.substring(0, instance.length() - 1) : instance;
        return "hidden_post_ids:" + origin + "|" + (account == null ? "-" : account);
    }
}
