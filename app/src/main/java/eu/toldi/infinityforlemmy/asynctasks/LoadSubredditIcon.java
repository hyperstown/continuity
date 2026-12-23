package eu.toldi.infinityforlemmy.asynctasks;

import android.os.Handler;

import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.subreddit.ParseSubredditData;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import retrofit2.Retrofit;

public class LoadSubredditIcon {

    public static void loadSubredditIcon(Executor executor, Handler handler, RedditDataRoomDatabase redditDataRoomDatabase,
                                         String subredditName, String accessToken, Retrofit retrofit,
                                         LoadSubredditIconAsyncTaskListener loadSubredditIconAsyncTaskListener) {
        executor.execute(() -> {
            String[] nameAndHost = LemmyUtils.splitFullName(subredditName);
            SubredditData stored = redditDataRoomDatabase.subredditDao().getSubredditData(nameAndHost[0], nameAndHost[1]);
            handler.post(() -> {
                if (stored != null) {
                    loadSubredditIconAsyncTaskListener.loadIconSuccess(stored.getIconUrl());
                    return;
                }
                ApiCall.start(retrofit.create(LemmyAPI.class).communityInfo(subredditName, accessToken), body -> {
                    SubredditData community = ParseSubredditData.readCommunity(body);
                    redditDataRoomDatabase.subredditDao().insert(community);
                    return community.getIconUrl();
                }, new ApiCall.Listener<>() {
                    @Override
                    public void onSuccess(String iconUrl) {
                        loadSubredditIconAsyncTaskListener.loadIconSuccess(iconUrl);
                    }

                    @Override
                    public void onFailure(LoadFailure failure) {
                        loadSubredditIconAsyncTaskListener.loadIconSuccess(null);
                    }
                });
            });
        });
    }

    public interface LoadSubredditIconAsyncTaskListener {
        void loadIconSuccess(String iconImageUrl);
    }
}
