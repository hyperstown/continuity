package eu.toldi.infinityforlemmy.user;

import androidx.annotation.NonNull;

import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.message.MessageCount;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;

public final class FetchUserData {

    public interface FetchUserUnreadCountListener {
        void onFetchUserUnreadCountSuccess(int unreadCount);

        void onFetchUserUnreadCountFailed();
    }

    private FetchUserData() {
    }

    public static void fetchUnreadCount(Retrofit retrofit, String accessToken, FetchUserUnreadCountListener listener) {
        retrofit.create(LemmyAPI.class).userUnreadCount(accessToken).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<MessageCount> call, @NonNull Response<MessageCount> response) {
                if (response.isSuccessful() && response.body() != null) {
                    listener.onFetchUserUnreadCountSuccess(response.body().getSum());
                } else {
                    listener.onFetchUserUnreadCountFailed();
                }
            }

            @Override
            public void onFailure(@NonNull Call<MessageCount> call, @NonNull Throwable t) {
                listener.onFetchUserUnreadCountFailed();
            }
        });
    }
}
