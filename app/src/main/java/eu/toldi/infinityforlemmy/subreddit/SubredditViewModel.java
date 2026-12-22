package eu.toldi.infinityforlemmy.subreddit;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

/** What the database knows about one community. */
public class SubredditViewModel extends AndroidViewModel {
    private final LiveData<SubredditData> mSubredditLiveData;

    public SubredditViewModel(Application application, RedditDataRoomDatabase redditDataRoomDatabase, String fullName) {
        super(application);
        String[] nameAndHost = LemmyUtils.splitFullName(fullName);
        mSubredditLiveData = redditDataRoomDatabase.subredditDao().getSubredditLiveData(nameAndHost[0], nameAndHost[1]);
    }

    public LiveData<SubredditData> getSubredditLiveData() {
        return mSubredditLiveData;
    }

    public static class Factory extends ViewModelProvider.NewInstanceFactory {

        @NonNull
        private final Application mApplication;
        private final RedditDataRoomDatabase mRedditDataRoomDatabase;
        private final String mFullName;

        /** @param fullName for example android@lemmy.world */
        public Factory(@NonNull Application application, RedditDataRoomDatabase redditDataRoomDatabase, String fullName) {
            mApplication = application;
            mRedditDataRoomDatabase = redditDataRoomDatabase;
            mFullName = fullName;
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            //noinspection unchecked
            return (T) new SubredditViewModel(mApplication, mRedditDataRoomDatabase, mFullName);
        }
    }
}
