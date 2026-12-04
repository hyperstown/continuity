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
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.activities.InboxActivity;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.comment.ParseComment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.utils.NotificationUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import retrofit2.Response;

public class PullNotificationWorker extends Worker {
    public static final String UNIQUE_WORKER_NAME = "PNWT";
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
            try {
                pollAccount(manager, account, color);
            } catch (IOException | JSONException failure) {
                retry = true;
            }
        }
        return retry ? Result.retry() : Result.success();
    }

    private void pollAccount(NotificationManagerCompat manager, Account account, int color)
            throws IOException, JSONException {
        String token = account.getAccessToken();
        if (token == null || token.isEmpty()) {
            return;
        }
        long startedAt = System.currentTimeMillis();
        LemmyAPI api = mRetrofit.forAccount(account.getInstance_url(), token).create(LemmyAPI.class);
        Response<String> response = api.userReplies("New", 1, 25, true, null).execute();
        if (response.code() == 401 || response.code() == 403) {
            return;
        }
        String body = response.body();
        if (!response.isSuccessful() || body == null) {
            throw new IOException("Could not check for replies.");
        }

        String accountName = account.getAccountName();
        String watermark = SharedPreferencesUtils.PULL_NOTIFICATION_TIME + ":" + accountName;
        long lastSeen = mSharedPreferences.getLong(watermark, -1L);
        long latest = Math.max(lastSeen, startedAt);
        JSONArray replies = new JSONObject(body).getJSONArray("replies");
        NotificationCompat.InboxStyle inbox = new NotificationCompat.InboxStyle();
        int count = 0;
        for (int i = Math.min(replies.length(), MAX_NOTIFICATIONS) - 1; i >= 0; i--) {
            JSONObject reply = replies.getJSONObject(i);
            JSONObject metadata = reply.getJSONObject("comment_reply");
            Comment comment = ParseComment.parseSingleComment(reply);
            if (comment == null || metadata.getBoolean("read") || comment.getCommentTimeMillis() <= lastSeen) {
                continue;
            }
            int replyId = metadata.getInt("id");
            inbox.addLine(comment.getAuthorQualifiedName() + " " + comment.getCommentMarkdown());
            notifyReply(manager, accountName, color, replyId, comment);
            latest = Math.max(latest, comment.getCommentTimeMillis());
            count++;
        }
        if (count > 0) {
            notifySummary(manager, accountName, color, inbox, count);
        }
        mSharedPreferences.edit().putLong(watermark, latest).apply();
    }

    private void notifyReply(NotificationManagerCompat manager, String accountName, int color,
                             int replyId, Comment comment) {
        Context context = getApplicationContext();
        Intent intent = new Intent(context, ViewPostDetailActivity.class)
                .setAction(BuildConfig.APPLICATION_ID + ".reply." + accountName + "." + replyId)
                .putExtra(ViewPostDetailActivity.EXTRA_NEW_ACCOUNT_NAME, accountName)
                .putExtra(ViewPostDetailActivity.EXTRA_POST_ID, comment.getPostId())
                .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID, comment.getId())
                .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_PARENT_ID, comment.getParentId())
                .putExtra(ViewPostDetailActivity.EXTRA_COMMENT_REPLY_ID, replyId);
        NotificationCompat.Builder notification = NotificationUtils.buildNotification(manager, context,
                comment.getAuthorQualifiedName(), comment.getCommentMarkdown(),
                comment.getCommunityQualifiedName(), NotificationUtils.CHANNEL_ID_NEW_MESSAGES,
                NotificationUtils.CHANNEL_NEW_MESSAGES, NotificationUtils.getAccountGroupName(accountName), color);
        notification.setContentIntent(openOnTap(intent)).setOnlyAlertOnce(true);
        manager.notify(accountName, replyId, notification.build());
    }

    private void notifySummary(NotificationManagerCompat manager, String accountName, int color,
                               NotificationCompat.InboxStyle inbox, int count) {
        Context context = getApplicationContext();
        String title = context.getString(R.string.notification_new_messages, count);
        Intent intent = new Intent(context, InboxActivity.class)
                .setAction(BuildConfig.APPLICATION_ID + ".inbox." + accountName)
                .putExtra(InboxActivity.EXTRA_NEW_ACCOUNT_NAME, accountName);
        NotificationCompat.Builder notification = NotificationUtils.buildSummaryNotification(context,
                manager, accountName, title, NotificationUtils.CHANNEL_ID_NEW_MESSAGES,
                NotificationUtils.CHANNEL_NEW_MESSAGES, NotificationUtils.getAccountGroupName(accountName), color);
        notification.setStyle(inbox.setBigContentTitle(title).setSummaryText(accountName))
                .setContentIntent(openOnTap(intent)).setOnlyAlertOnce(true);
        manager.notify(accountName, 0, notification.build());
    }

    private PendingIntent openOnTap(Intent intent) {
        return PendingIntent.getActivity(getApplicationContext(), 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
