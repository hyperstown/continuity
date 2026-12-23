package eu.toldi.infinityforlemmy.multireddit;

import android.os.Handler;

import java.util.List;
import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.subreddit.SubredditWithSelection;

public class CreateMultiReddit {
    public interface CreateMultiRedditListener {
        void success();
        void failed(int errorType);
    }

    public static void anonymousCreateMultiReddit(Executor executor, Handler handler,
                                                  RedditDataRoomDatabase redditDataRoomDatabase,
                                                  String accountName,
                                                  String multipath, String name, String description,
                                                  List<SubredditWithSelection> subreddits,
                                                  CreateMultiRedditListener createMultiRedditListener) {
        executor.execute(() -> {
            if (!redditDataRoomDatabase.accountDao().isAnonymousAccountInserted()) {
                redditDataRoomDatabase.accountDao().insert(Account.getAnonymousAccount());
            }
            redditDataRoomDatabase.multiRedditDao().insert(new MultiReddit(multipath, name, name, description,
                    null, null, "private", accountName, 0, System.currentTimeMillis(), true, false, false));
            /*List<AnonymousMultiredditSubreddit> anonymousMultiredditSubreddits = new ArrayList<>();
            for (SubredditWithSelection s : subreddits) {
                anonymousMultiredditSubreddits.add(new AnonymousMultiredditSubreddit(multipath, s.getQualifiedName()));
            }
            redditDataRoomDatabase.anonymousMultiredditSubredditDao().insertAll(anonymousMultiredditSubreddits);
*/
            handler.post(createMultiRedditListener::success);
        });
    }
}
