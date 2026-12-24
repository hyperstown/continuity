package eu.toldi.infinityforlemmy.post;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.dto.ReadPostDTO;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Tells the instance which posts the user has read. Scrolling can mark many of them within a short time, so they are
 * collected for a moment and sent together. All methods belong to the main thread.
 */
@Singleton
public final class MarkPostAsRead {
    private static final long DELAY_MILLIS = 1000;

    private final RetrofitHolder retrofit;
    private final SharedPreferences currentAccount;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable sender = this::send;
    private final Set<Integer> waiting = new LinkedHashSet<>();
    // To whom the waiting posts belong. The user may switch to another account before they are sent.
    private LemmyAPI api;
    private String accessToken;
    /** Before Lemmy 0.19, every post took a request of its own. */
    private boolean oneByOne;

    @Inject
    MarkPostAsRead(@Named("no_oauth") RetrofitHolder retrofit, @Named("current_account") SharedPreferences currentAccount) {
        this.retrofit = retrofit;
        this.currentAccount = currentAccount;
    }

    /** Does nothing for someone without an account. */
    public void mark(Post post) {
        String token = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        if (!Objects.equals(token, accessToken)) {
            send();
            accessToken = token;
            api = retrofit.getRetrofit().create(LemmyAPI.class);
            oneByOne = !currentAccount.getBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, true);
        }
        if (accessToken == null) {
            return;
        }
        if (waiting.isEmpty()) {
            handler.postDelayed(sender, DELAY_MILLIS);
        }
        waiting.add(post.getId());
    }

    /** To be called when the user marks the post by hand, so that this does not come afterwards. */
    public void forget(Post post) {
        waiting.remove(post.getId());
    }

    private void send() {
        handler.removeCallbacks(sender);
        if (waiting.isEmpty()) {
            return;
        }
        List<Integer> ids = new ArrayList<>(waiting);
        waiting.clear();
        if (!oneByOne) {
            send(ids);
            return;
        }
        for (int id : ids) {
            send(Collections.singletonList(id));
        }
    }

    private void send(List<Integer> ids) {
        api.postRead(new ReadPostDTO(ids, true, accessToken)).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                if (response.errorBody() != null) {
                    response.errorBody().close();
                }
            }

            @Override
            public void onFailure(@NonNull Call<String> call, @NonNull Throwable t) {
                // The post stays unread on the instance. That is not worth interrupting the user.
            }
        });
    }
}
