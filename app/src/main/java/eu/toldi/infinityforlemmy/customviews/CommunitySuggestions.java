package eu.toldi.infinityforlemmy.customviews;

import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.subreddit.ParseSubredditData;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;
import retrofit2.Call;

/** Searches communities for the text of a field, once typing pauses: Lemmy allows only a few searches a minute. */
public final class CommunitySuggestions implements TextWatcher {

    private static final long TYPING_PAUSE_MILLIS = 500;

    public interface Listener {
        /** The communities for the present text; none when it is empty. */
        void onSuggestions(List<SubredditData> communities);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final RetrofitHolder retrofit;
    private final String accessToken;
    private final boolean nsfw;
    private final Listener listener;
    private Call<String> search;

    private CommunitySuggestions(RetrofitHolder retrofit, String accessToken, boolean nsfw, Listener listener) {
        this.retrofit = retrofit;
        this.accessToken = accessToken;
        this.nsfw = nsfw;
        this.listener = listener;
    }

    public static void attach(EditText field, RetrofitHolder retrofit, String accessToken, boolean nsfw, Listener listener) {
        field.addTextChangedListener(new CommunitySuggestions(retrofit, accessToken, nsfw, listener));
    }

    @Override
    public void beforeTextChanged(CharSequence text, int start, int count, int after) {
    }

    @Override
    public void onTextChanged(CharSequence text, int start, int before, int count) {
    }

    @Override
    public void afterTextChanged(Editable text) {
        handler.removeCallbacksAndMessages(null);
        if (search != null) {
            search.cancel();
            search = null;
        }
        String typed = text.toString().trim().toLowerCase(Locale.ROOT);
        String name = typed.startsWith("!") ? typed.substring(1) : typed;
        if (name.isEmpty()) {
            listener.onSuggestions(Collections.emptyList());
        } else {
            handler.postDelayed(() -> search(name), TYPING_PAUSE_MILLIS);
        }
    }

    private void search(String name) {
        // The search knows only names and titles, so a host in name@host narrows its results here.
        int at = name.indexOf('@');
        Call<String> call = retrofit.getRetrofit().create(LemmyAPI.class).search(at > 0 ? name.substring(0, at) : name,
                null, null, null, "Communities", "TopAll", "All", 1, at > 0 ? 50 : 10, accessToken);
        search = call;
        ApiCall.start(call, body -> {
            List<SubredditData> communities = new ArrayList<>();
            for (SubredditData community : ParseSubredditData.readCommunities(body, nsfw)) {
                if (at <= 0 || community.getFullName().toLowerCase(Locale.ROOT).startsWith(name)) {
                    communities.add(community);
                }
            }
            return communities;
        }, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(List<SubredditData> communities) {
                if (search == call) {
                    listener.onSuggestions(communities);
                }
            }

            @Override
            public void onFailure(LoadFailure failure) {
                // The text can still be opened or searched without suggestions.
            }
        });
    }
}
