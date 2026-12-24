package eu.toldi.infinityforlemmy.inbox;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import org.greenrobot.eventbus.EventBus;
import org.json.JSONException;
import org.json.JSONObject;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.events.InboxCountEvent;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** How many replies, mentions and private messages the current account has not read, as its instance has said last. */
@Singleton
public class InboxCount {
    private static final String COUNT = "inbox_count";
    private static final String OWNER = "inbox_count_account";
    /** For so long, further changes can come before the instance is asked. */
    private static final int DELAY_MILLIS = 500;

    private final RetrofitHolder retrofit;
    private final SharedPreferences currentAccount;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable question = this::ask;

    @Inject
    InboxCount(@Named("no_oauth") RetrofitHolder retrofit, @Named("current_account") SharedPreferences currentAccount) {
        this.retrofit = retrofit;
        this.currentAccount = currentAccount;
    }

    @Nullable
    private String getAccountName() {
        return currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
    }

    public int get() {
        String name = getAccountName();
        return name != null && name.equals(currentAccount.getString(OWNER, null)) ? currentAccount.getInt(COUNT, 0) : 0;
    }

    /** Asks the instance soon. If the number is another one then, an {@link InboxCountEvent} says so. */
    public void renew() {
        handler.removeCallbacks(question);
        handler.postDelayed(question, DELAY_MILLIS);
    }

    private void ask() {
        String name = getAccountName();
        String token = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        if (name == null || token == null) {
            return;
        }
        ApiCall.start(retrofit.getRetrofit().create(LemmyAPI.class).userUnreadCount(token), InboxCount::read, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Integer count) {
                if (name.equals(getAccountName()) && count != get()) {
                    currentAccount.edit().putString(OWNER, name).putInt(COUNT, count).apply();
                    EventBus.getDefault().post(new InboxCountEvent(count));
                }
            }

            @Override
            public void onFailure(LoadFailure failure) {
                // The old number stays until the next time.
            }
        });
    }

    static int read(String body) throws JSONException {
        JSONObject counts = new JSONObject(body);
        return counts.getInt("replies") + counts.getInt("mentions") + counts.getInt("private_messages");
    }
}
