package eu.toldi.infinityforlemmy.subreddit;

import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import retrofit2.Retrofit;

/** Loads a community for its screen; the copy on this device and the list of subscriptions follow the answer. */
public final class CommunitySource implements LoadingViewModel.Source<SubredditData> {

    private final RedditDataRoomDatabase database;
    private final Retrofit retrofit;
    @Nullable
    private final String accessToken;
    @Nullable
    private final String accountName;
    private final String fullName;

    public CommunitySource(RedditDataRoomDatabase database, Retrofit retrofit, @Nullable String accessToken,
                           @Nullable String accountName, String fullName) {
        this.database = database;
        this.retrofit = retrofit;
        this.accessToken = accessToken;
        this.accountName = accountName;
        this.fullName = fullName;
    }

    /** The copy has no state of the subscription, no moderators and no statistics. */
    @Override
    public SubredditData stored() {
        String[] nameAndHost = LemmyUtils.splitFullName(fullName);
        return database.subredditDao().getSubredditData(nameAndHost[0], nameAndHost[1]);
    }

    @Override
    public void load(ApiCall.Listener<SubredditData> listener) {
        ApiCall.start(retrofit.create(LemmyAPI.class).communityInfo(fullName, accessToken), body -> {
            SubredditData community = ParseSubredditData.readCommunity(body);
            CommunitySubscription.settle(database, accountName, community);
            database.subredditDao().insert(community);
            return community;
        }, listener);
    }
}
