package eu.toldi.infinityforlemmy.asynctasks;

import android.os.Handler;

import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.user.UserData;
import eu.toldi.infinityforlemmy.user.UserSource;
import retrofit2.Retrofit;

public class LoadUserData {

    public static void loadUserData(Executor executor, Handler handler, RedditDataRoomDatabase redditDataRoomDatabase, String userName,
                                    Retrofit retrofit, LoadUserDataAsyncTaskListener loadUserDataAsyncTaskListener) {
        UserSource source = new UserSource(redditDataRoomDatabase, retrofit, null, userName);
        executor.execute(() -> {
            UserData stored = source.stored();
            handler.post(() -> {
                if (stored != null) {
                    loadUserDataAsyncTaskListener.loadUserDataSuccess(stored.getIconUrl());
                    return;
                }
                source.load(new ApiCall.Listener<>() {
                    @Override
                    public void onSuccess(UserData userData) {
                        loadUserDataAsyncTaskListener.loadUserDataSuccess(userData.getIconUrl());
                    }

                    @Override
                    public void onFailure(LoadFailure failure) {
                        loadUserDataAsyncTaskListener.loadUserDataSuccess(null);
                    }
                });
            });
        });
    }

    public interface LoadUserDataAsyncTaskListener {
        void loadUserDataSuccess(String iconImageUrl);
    }
}
