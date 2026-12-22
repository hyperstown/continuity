package eu.toldi.infinityforlemmy.user;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

/** What the database knows about one user. */
public class UserViewModel extends AndroidViewModel {
    private final LiveData<UserData> mUserLiveData;

    public UserViewModel(Application application, RedditDataRoomDatabase redditDataRoomDatabase, String fullName) {
        super(application);
        String[] nameAndHost = LemmyUtils.splitFullName(fullName);
        mUserLiveData = redditDataRoomDatabase.userDao().getUserLiveData(nameAndHost[0], nameAndHost[1]);
    }

    public LiveData<UserData> getUserLiveData() {
        return mUserLiveData;
    }

    public static class Factory extends ViewModelProvider.NewInstanceFactory {

        @NonNull
        private final Application mApplication;
        private final RedditDataRoomDatabase mRedditDataRoomDatabase;
        private final String mFullName;

        /** @param fullName for example name@lemmy.world */
        public Factory(@NonNull Application application, RedditDataRoomDatabase redditDataRoomDatabase, String fullName) {
            mApplication = application;
            mRedditDataRoomDatabase = redditDataRoomDatabase;
            mFullName = fullName;
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            //noinspection unchecked
            return (T) new UserViewModel(mApplication, mRedditDataRoomDatabase, mFullName);
        }
    }
}
