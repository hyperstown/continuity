package eu.toldi.infinityforlemmy;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.BuildConfig;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.activities.InboxActivity;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.comment.ParseComment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.NotificationUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import retrofit2.Call;
import retrofit2.Response;

public class PullNotificationWorker extends Worker {
    private static final String UNIQUE_WORKER_NAME = "PNWT";
    private static final int MAX_NOTIFICATIONS = 20;

    @Inject
    @Named("no_oauth")
    RetrofitHolder mRetrofit;
    @Inject
    RedditDataRoomDatabase mRedditDataRoomDatabase;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;

    /**
     * Looks for new messages in the background regularly, or stops that.
     *
     * @param interval  as the settings store it: 15 or 30 minutes, or a number of hours
     * @param isChanged whether the settings have changed; otherwise this only makes sure that the work is planned
     */
    public static void schedule(Context context, boolean isEnabled, String interval, boolean isChanged) {
        WorkManager workManager = WorkManager.getInstance(context);
        if (!isEnabled) {
            workManager.cancelUniqueWork(UNIQUE_WORKER_NAME);
            return;
        }
        long time = Long.parseLong(interval);
        TimeUnit unit = time == 15 || time == 30 ? TimeUnit.MINUTES : TimeUnit.HOURS;
        PeriodicWorkRequest.Builder request = new PeriodicWorkRequest.Builder(PullNotificationWorker.class, time, unit)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build());
        if (isChanged) {
            request.setInitialDelay(time, unit);
        }
        workManager.enqueueUniquePeriodicWork(UNIQUE_WORKER_NAME,
                isChanged ? ExistingPeriodicWorkPolicy.REPLACE : ExistingPeriodicWorkPolicy.KEEP, request.build());
    }

    public PullNotificationWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
        ((Infinity) context.getApplicationContext()).getAppComponent().inject(this);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        NotificationManagerCompat manager = NotificationUtils.getNotificationManager(context);
        if (!manager.areNotificationsEnabled() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)) {
            return Result.success();
        }

        boolean retry = false;
        int color = mCustomThemeWrapper.getColorPrimaryLightTheme();
        for (Account account : mRedditDataRoomDatabase.accountDao().getAllAccounts()) {
            retry |= pollAccount(manager, account, color);
        }
        return retry ? Result.retry() : Result.success();
    }

    private boolean pollAccount(NotificationManagerCompat manager, Account account, int color) {
        String token = account.getAccessToken();
        if (token == null || token.isEmpty()) return false;

        String name = account.getAccountName();
        LemmyAPI api = mRetrofit.forAccount(account.getInstance_url(), token).create(LemmyAPI.class);
        NotificationCompat.InboxStyle inbox = new NotificationCompat.InboxStyle();
        int count = 0;
        int firstTab = InboxActivity.TAB_REPLIES;
        boolean retry = false;
        for (Mailbox box : Mailbox.values()) {
            try {
                int added = pollMailbox(manager, api, name, color, inbox, box);
                if (count == 0 && added > 0) firstTab = box.tab;
                count += added;
            } catch (IOException | JSONException failure) {
                retry = true;
            }
        }
        if (count > 0) notifySummary(manager, name, color, inbox, firstTab, count);
        return retry;
    }

    private int pollMailbox(NotificationManagerCompat manager, LemmyAPI api, String accountName,
                            int color, NotificationCompat.InboxStyle inbox, Mailbox box)
            throws IOException, JSONException {
        Response<String> response = box.unread(api).execute();
        if (!response.isSuccessful()) {
            if (response.errorBody() != null) response.errorBody().close();
            if (response.code() == 401 || response.code() == 403) return 0;
            throw new IOException("Could not check the inbox.");
        }
        String body = response.body();
        if (body == null) throw new IOException("The inbox response was empty.");

        String watermark = SharedPreferencesUtils.PULL_NOTIFICATION_TIME + ":" + accountName;
        if (box != Mailbox.REPLIES) watermark += ":" + box.resultKey;
        long lastSeen = mSharedPreferences.getLong(watermark, -1L);
        long latest = lastSeen;
        JSONArray items = new JSONObject(body).getJSONArray(box.resultKey);
        int count = 0;
        for (int i = Math.min(items.length(), MAX_NOTIFICATIONS) - 1; i >= 0; i--) {
            JSONObject item = items.getJSONObject(i);
            JSONObject metadata = item.getJSONObject(box.itemKey);
            long published = LemmyUtils.dateStringToMills(metadata.optString("published"));
            if (metadata.optBoolean("read") || published <= lastSeen) continue;

            int id = metadata.getInt("id");
            JSONObject person = item.getJSONObject("creator");
            String from = LemmyUtils.actorID2FullName(person.getString("actor_id"));
            String message = box == Mailbox.MESSAGES ? metadata.getString("content")
                    : item.getJSONObject("comment").getString("content");
            Intent intent = inboxIntent(accountName, box.tab);
            String detail = accountName;
            if (box == Mailbox.REPLIES) {
                Comment comment = ParseComment.parseSingleComment(item);
                intent = new Intent(getApplicationContext(), ViewPostDetailActivity.class)
                        .putExtra(ViewPostDetailActivity.EXTRA_NEW_ACCOUNT_NAME, accountName)
                        .putExtra(ViewPostDetailActivity.EXTRA_POST_ID, comment.getPostId())
                        .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID, comment.getId())
                        .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_PARENT_ID, comment.getParentId())
                        .putExtra(ViewPostDetailActivity.EXTRA_COMMENT_REPLY_ID, id);
                detail = comment.getCommunityQualifiedName();
            }
            String tag = accountName + ":" + box.resultKey;
            intent.setAction(BuildConfig.APPLICATION_ID + ".inbox." + tag + "." + id);
            NotificationCompat.Builder notification = NotificationUtils.buildNotification(manager,
                    getApplicationContext(), from, message, detail, NotificationUtils.CHANNEL_ID_NEW_MESSAGES,
                    NotificationUtils.CHANNEL_NEW_MESSAGES, NotificationUtils.getAccountGroupName(accountName), color);
            notification.setContentIntent(openOnTap(intent)).setOnlyAlertOnce(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE);
            manager.notify(tag, id, notification.build());
            inbox.addLine(from + " " + message);
            latest = Math.max(latest, published);
            count++;
        }
        if (latest > lastSeen) mSharedPreferences.edit().putLong(watermark, latest).apply();
        return count;
    }

    private Intent inboxIntent(String accountName, int tab) {
        return new Intent(getApplicationContext(), InboxActivity.class)
                .putExtra(InboxActivity.EXTRA_NEW_ACCOUNT_NAME, accountName)
                .putExtra(InboxActivity.EXTRA_INITIAL_TAB, tab);
    }

    private enum Mailbox {
        REPLIES("replies", "comment_reply", InboxActivity.TAB_REPLIES),
        MENTIONS("mentions", "person_mention", InboxActivity.TAB_MENTIONS),
        MESSAGES("private_messages", "private_message", InboxActivity.TAB_MESSAGES);

        final String resultKey;
        final String itemKey;
        final int tab;

        Mailbox(String resultKey, String itemKey, int tab) {
            this.resultKey = resultKey;
            this.itemKey = itemKey;
            this.tab = tab;
        }

        Call<String> unread(LemmyAPI api) {
            switch (this) {
                case REPLIES:
                    return api.userReplies("New", 1, 25, true, null);
                case MENTIONS:
                    return api.userMentions("New", 1, 25, true, null);
                default:
                    return api.privateMessageList(1, 25, true, null, null);
            }
        }
    }

    private void notifySummary(NotificationManagerCompat manager, String accountName, int color,
                               NotificationCompat.InboxStyle inbox, int tab, int count) {
        Context context = getApplicationContext();
        String title = context.getString(R.string.notification_new_messages, count);
        Intent intent = inboxIntent(accountName, tab)
                .setAction(BuildConfig.APPLICATION_ID + ".inbox." + accountName);
        NotificationCompat.Builder notification = NotificationUtils.buildSummaryNotification(context,
                manager, accountName, title, NotificationUtils.CHANNEL_ID_NEW_MESSAGES,
                NotificationUtils.CHANNEL_NEW_MESSAGES, NotificationUtils.getAccountGroupName(accountName), color);
        notification.setStyle(inbox.setBigContentTitle(title).setSummaryText(accountName))
                .setContentIntent(openOnTap(intent)).setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE);
        manager.notify(accountName, 0, notification.build());
    }

    private PendingIntent openOnTap(Intent intent) {
        return PendingIntent.getActivity(getApplicationContext(), 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
