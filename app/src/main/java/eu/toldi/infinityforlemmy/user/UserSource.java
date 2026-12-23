package eu.toldi.infinityforlemmy.user;

import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import retrofit2.Retrofit;

/** Loads a person for their profile, and keeps a copy of the answer on this device. */
public final class UserSource implements LoadingViewModel.Source<UserData> {

    private final RedditDataRoomDatabase database;
    private final Retrofit retrofit;
    @Nullable
    private final String accessToken;
    private final String fullName;

    public UserSource(RedditDataRoomDatabase database, Retrofit retrofit, @Nullable String accessToken, String fullName) {
        this.database = database;
        this.retrofit = retrofit;
        this.accessToken = accessToken;
        this.fullName = fullName;
    }

    /** The copy has no text about the person, no banner and no statistics. */
    @Override
    public UserData stored() {
        String[] nameAndHost = LemmyUtils.splitFullName(fullName);
        return database.userDao().getUserData(nameAndHost[0], nameAndHost[1]);
    }

    @Override
    public void load(ApiCall.Listener<UserData> listener) {
        ApiCall.start(retrofit.create(LemmyAPI.class).userInfo(fullName, accessToken), body -> {
            UserData user = ParseUserData.readUser(body);
            database.userDao().store(user);
            return user;
        }, listener);
    }
}
