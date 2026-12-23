package eu.toldi.infinityforlemmy.multireddit;

import android.os.Handler;

import java.util.ArrayList;
import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.subreddit.SubredditWithSelection;

public class EditMultiReddit {
    public interface EditMultiRedditListener {
        void success();
        void failed();
    }

    public static void anonymousEditMultiReddit(Executor executor, Handler handler,
                                                RedditDataRoomDatabase redditDataRoomDatabase,
                                                MultiReddit multiReddit, String oldPath,
                                                EditMultiRedditListener editMultiRedditListener) {
        executor.execute(() -> {
            ArrayList<AnonymousMultiredditSubreddit> anonymousMultiredditSubreddits = new ArrayList<>();
            ArrayList<SubredditWithSelection> subreddits = multiReddit.getSubreddits();
            redditDataRoomDatabase.multiRedditDao().anonymousDeleteMultiReddit(oldPath);
            redditDataRoomDatabase.multiRedditDao().insert(multiReddit);

            handler.post(editMultiRedditListener::success);
        });
    }
}
