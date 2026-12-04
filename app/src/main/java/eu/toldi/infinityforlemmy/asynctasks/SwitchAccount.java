package eu.toldi.infinityforlemmy.asynctasks;

import android.content.SharedPreferences;
import android.os.Handler;
import android.util.Log;

import java.util.Objects;
import java.util.concurrent.Executor;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.site.FetchSiteInfo;
import eu.toldi.infinityforlemmy.site.SiteInfo;
import eu.toldi.infinityforlemmy.user.MyUserInfo;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public class SwitchAccount {
    public static void switchAccount(RedditDataRoomDatabase redditDataRoomDatabase,RetrofitHolder retrofitHolder,
                                     SharedPreferences currentAccountSharedPreferences, Executor executor,
                                     Handler handler, String newAccountName,
                                     SwitchAccountListener switchAccountListener) {
        executor.execute(() -> {
            Account account = redditDataRoomDatabase.runInTransaction(() -> {
                Account selected = redditDataRoomDatabase.accountDao().getAccountData(newAccountName);
                if (selected != null) {
                    redditDataRoomDatabase.accountDao().markAllAccountsNonCurrent();
                    redditDataRoomDatabase.accountDao().markAccountCurrent(selected.getAccountName());
                }
                return selected;
            });
            if (account == null) {
                handler.post(() -> switchAccountListener.switched(null));
                return;
            }
            currentAccountSharedPreferences.edit()
                    .putString(SharedPreferencesUtils.ACCESS_TOKEN, account.getAccessToken())
                    .putString(SharedPreferencesUtils.ACCOUNT_NAME, account.getDisplay_name())
                    .putString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, account.getAccountName())
                    .putString(SharedPreferencesUtils.ACCOUNT_INSTANCE, account.getInstance_url())
                    .putBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, false)
                    .putBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, account.canDownvote())
                    .putString(SharedPreferencesUtils.ACCOUNT_IMAGE_URL, account.getProfileImageUrl()).apply();
            retrofitHolder.setAccount(account.getInstance_url(), null);
            FetchSiteInfo.fetchSiteInfo(retrofitHolder.forAccount(account.getInstance_url(), account.getAccessToken()),
                    account.getAccessToken(), new FetchSiteInfo.FetchSiteInfoListener() {
                @Override
                public void onFetchSiteInfoSuccess(SiteInfo siteInfo, MyUserInfo myUserInfo) {
                    String selected = currentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
                    String token = currentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
                    if (!account.getAccountName().equals(selected) || !Objects.equals(account.getAccessToken(), token)) {
                        return;
                    }
                    boolean bearerAuth = siteInfo.supportsBearerAuth();
                    retrofitHolder.setAccount(account.getInstance_url(), bearerAuth ? token : null);
                    currentAccountSharedPreferences.edit()
                            .putBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, siteInfo.isEnable_downvotes())
                            .putBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, bearerAuth)
                            .apply();
                }

                @Override
                public void onFetchSiteInfoFailed(boolean parseFailed) {
                    Log.e("SwitchAccount", "Failed to fetch site info");
                }
            });
            handler.post(() -> switchAccountListener.switched(account));
        });

    }

    public interface SwitchAccountListener {
        void switched(Account account);
    }
}
