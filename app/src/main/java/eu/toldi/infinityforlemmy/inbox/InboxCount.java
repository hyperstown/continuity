package eu.toldi.infinityforlemmy.inbox;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.util.Consumer;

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
import eu.toldi.infinityforlemmy.moderation.ModerationAPI;
import eu.toldi.infinityforlemmy.moderation.OpenCases;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/**
 * What waits for the current account, as its instance has said last: replies, mentions and private messages that it has not
 * read, and what it has to decide as a moderator.
 */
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
    // The app only remembers these until it ends.
    private OpenCases cases = OpenCases.NONE;
    /** Whom the open cases are for. */
    @Nullable
    private String moderator;

    @Inject
    InboxCount(@Named("no_oauth") RetrofitHolder retrofit, @Named("current_account") SharedPreferences currentAccount) {
        this.retrofit = retrofit;
        this.currentAccount = currentAccount;
    }

    @Nullable
    private String getAccountName() {
        return currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
    }

    /** How much the current account has not read. */
    public int get() {
        String name = getAccountName();
        return name != null && name.equals(currentAccount.getString(OWNER, null)) ? currentAccount.getInt(COUNT, 0) : 0;
    }

    /** What the current account has to decide as a moderator. */
    public OpenCases getCases() {
        return moderator != null && moderator.equals(getAccountName()) ? cases : OpenCases.NONE;
    }

    /** Asks the instance soon. If there is something new then, an {@link InboxCountEvent} says so. */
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
        ApiCall.start(retrofit.getRetrofit().create(LemmyAPI.class).userUnreadCount(token), InboxCount::read, new Answer<>(count -> {
            if (name.equals(getAccountName()) && count != get()) {
                currentAccount.edit().putString(OWNER, name).putInt(COUNT, count).apply();
                EventBus.getDefault().post(new InboxCountEvent());
            }
        }));
        if (SharedPreferencesUtils.isModerator(currentAccount)) {
            askForCases(name);
        }
    }

    private void askForCases(String name) {
        ModerationAPI api = retrofit.getRetrofit().create(ModerationAPI.class);
        boolean isAdmin = currentAccount.getBoolean(SharedPreferencesUtils.ACCOUNT_IS_ADMIN, false);
        ApiCall.start(api.countReports(), OpenCases::readReports, new Answer<>(reports -> {
            if (isAdmin) {
                ApiCall.start(api.countApplications(), reports::withApplications, new Answer<>(all -> keep(name, all)));
            } else {
                keep(name, reports);
            }
        }));
    }

    private void keep(String name, OpenCases newCases) {
        if (name.equals(getAccountName()) && !newCases.equals(getCases())) {
            cases = newCases;
            moderator = name;
            EventBus.getDefault().post(new InboxCountEvent());
        }
    }

    static int read(String body) throws JSONException {
        JSONObject counts = new JSONObject(body);
        return counts.getInt("replies") + counts.getInt("mentions") + counts.getInt("private_messages");
    }

    /** Without an answer, the old numbers stay until the next time. */
    private static final class Answer<T> implements ApiCall.Listener<T> {
        private final Consumer<T> consumer;

        Answer(Consumer<T> consumer) {
            this.consumer = consumer;
        }

        @Override
        public void onSuccess(T result) {
            consumer.accept(result);
        }

        @Override
        public void onFailure(LoadFailure failure) {
        }
    }
}
