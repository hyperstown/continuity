package eu.toldi.infinityforlemmy.readpost;

import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;

public class InsertReadPost {
    public static void insertReadPost(RedditDataRoomDatabase redditDataRoomDatabase, Executor executor,
                                      String username, int postId) {
        if (username == null || username.isEmpty()) return;
        executor.execute(() -> redditDataRoomDatabase.runInTransaction(() -> {
            ReadPostDao readPostDao = redditDataRoomDatabase.readPostDao();
            readPostDao.insert(new ReadPost(username, String.valueOf(postId)));
            if (readPostDao.getReadPostsCount(username) > 500) {
                readPostDao.deleteOldestReadPosts(username);
            }
        }));
    }
}
