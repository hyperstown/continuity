package eu.toldi.infinityforlemmy.subreddit;

import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import retrofit2.Retrofit;

public class FetchSubredditData {

    /** Loads a community by its full name; a name without a host is one of the instance that is asked. */
    public static void fetchSubredditData(Retrofit retrofit, String fullName, String accessToken,
                                          ApiCall.Listener<SubredditData> listener) {
        ApiCall.start(retrofit.create(LemmyAPI.class).communityInfo(fullName, accessToken),
                ParseSubredditData::readCommunity, listener);
    }
}
