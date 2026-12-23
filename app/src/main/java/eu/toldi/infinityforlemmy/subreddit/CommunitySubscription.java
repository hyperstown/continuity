package eu.toldi.infinityforlemmy.subreddit;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import org.json.JSONObject;

import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.dto.FollowCommunityDTO;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditDao;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import retrofit2.Retrofit;

/** Follows and leaves communities: on the instance while signed in, otherwise only in the list on this device. */
public final class CommunitySubscription {

    private static final String ANONYMOUS_ACCOUNT = "-";

    public enum State {
        NOT_SUBSCRIBED,
        /** The community's instance has not confirmed the subscription yet. */
        PENDING,
        SUBSCRIBED;

        /** Reads the "subscribed" field of a community view. */
        public static State read(JSONObject communityView) {
            switch (communityView.optString("subscribed")) {
                case "Subscribed":
                    return SUBSCRIBED;
                case "Pending":
                    return PENDING;
                default:
                    return NOT_SUBSCRIBED;
            }
        }
    }

    public interface Listener {
        void onChanged(State state);

        void onFailed(LoadFailure failure);
    }

    private CommunitySubscription() {
    }

    /** Follows or leaves a community, for the device's own list when there is no access token. */
    public static void change(Executor executor, RedditDataRoomDatabase database, Retrofit retrofit,
                              @Nullable String accessToken, @Nullable String accountName, SubredditData community,
                              boolean follow, Listener listener) {
        if (accessToken == null) {
            State state = follow ? State.SUBSCRIBED : State.NOT_SUBSCRIBED;
            executor.execute(() -> {
                store(database, null, community, state);
                new Handler(Looper.getMainLooper()).post(() -> listener.onChanged(state));
            });
            return;
        }

        ApiCall.start(retrofit.create(LemmyAPI.class)
                .communityFollow(new FollowCommunityDTO(community.getId(), follow, accessToken)), body -> {
            State state = State.read(new JSONObject(body).getJSONObject("community_view"));
            store(database, accountName, community, state);
            return state;
        }, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(State state) {
                listener.onChanged(state);
            }

            @Override
            public void onFailure(LoadFailure failure) {
                listener.onFailed(failure);
            }
        });
    }

    /**
     * Settles the state of a community that was just loaded: the instance knows it for an account, whose list here
     * follows; without an account only the list on this device knows it.
     */
    @WorkerThread
    public static void settle(RedditDataRoomDatabase database, @Nullable String accountName, SubredditData community) {
        if (accountName != null) {
            store(database, accountName, community, community.getSubscription());
        } else {
            community.setSubscription(database.subscribedSubredditDao().getSubscribedSubredditByQualifiedName(
                    community.getFullName(), ANONYMOUS_ACCOUNT) == null ? State.NOT_SUBSCRIBED : State.SUBSCRIBED);
        }
    }

    /** Brings the list on this device in line with the state of one community; favorites stay favorites. */
    @WorkerThread
    public static void store(RedditDataRoomDatabase database, @Nullable String accountName, @NonNull SubredditData community,
                             State state) {
        String account = accountName == null ? ANONYMOUS_ACCOUNT : accountName;
        SubscribedSubredditDao subscriptions = database.subscribedSubredditDao();
        database.runInTransaction(() -> {
            if (state == State.NOT_SUBSCRIBED) {
                subscriptions.deleteSubscribedSubreddit(community.getFullName(), account);
                return;
            }
            if (accountName == null && !database.accountDao().isAnonymousAccountInserted()) {
                database.accountDao().insert(Account.getAnonymousAccount());
            }
            if (database.accountDao().getAccountData(account) != null) {
                SubscribedSubredditData known = subscriptions.getSubscribedSubredditByQualifiedName(community.getFullName(), account);
                subscriptions.insert(new SubscribedSubredditData(community.getId(), community.getTitle(), community.getFullName(),
                        community.getIconUrl(), account, known != null && known.isFavorite()));
            }
        });
    }
}
