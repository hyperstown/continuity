package eu.toldi.infinityforlemmy.post;

import java.util.Collections;

import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher;
import retrofit2.Retrofit;

/** Loads one post. For an account, the instance then counts it and its comments as read. */
public final class FetchPost {
    private FetchPost() {
    }

    public static void fetchPost(Retrofit retrofit, int id, String accessToken, PostEnricher enricher, ApiCall.Listener<Post> listener) {
        ApiCall.start(retrofit.create(LemmyAPI.class).postInfo(id, null, accessToken), body -> {
            Post post = ParsePost.readAnswer(body);
            enricher.enrich(Collections.singletonList(post));
            return post;
        }, listener);
    }
}
