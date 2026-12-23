package eu.toldi.infinityforlemmy.asynctasks;

import android.content.SharedPreferences;
import android.os.Handler;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.site.FetchSiteInfo;
import eu.toldi.infinityforlemmy.site.SiteInfo;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public class SwitchAccount {
    public static void switchAccount(RedditDataRoomDatabase redditDataRoomDatabase, RetrofitHolder retrofitHolder,
                                     SharedPreferences currentAccountSharedPreferences,
                                     Handler handler, String newAccountName,
                                     SwitchAccountListener switchAccountListener) {
        redditDataRoomDatabase.getTransactionExecutor().execute(() -> {
            Account account = redditDataRoomDatabase.runInTransaction(() -> {
                Account selected = redditDataRoomDatabase.accountDao().getAccountData(newAccountName);
                if (selected != null) {
                    redditDataRoomDatabase.accountDao().markAllAccountsNonCurrent();
                    redditDataRoomDatabase.accountDao().markAccountCurrent(selected.getAccountName());
                }
                return selected;
            });
            handler.post(() -> {
                if (account == null) {
                    switchAccountListener.switched(null);
                } else {
                    selectAccount(account, retrofitHolder, currentAccountSharedPreferences, switchAccountListener);
                }
            });
        });
    }

    private static void selectAccount(Account account, RetrofitHolder holder, SharedPreferences prefs,
                                      SwitchAccountListener listener) {
        String instance = account.getInstance_url();
        String token = account.getAccessToken();
        String modeKey = SharedPreferencesUtils.instanceBearerAuthKey(instance);
        boolean knownMode = prefs.contains(modeKey);
        // Existing installations learn the instance mode on their first switch after upgrading.
        boolean bearer = prefs.getBoolean(modeKey, true);
        holder.setAccount(instance, bearer ? token : null);
        prefs.edit()
                .putString(SharedPreferencesUtils.ACCESS_TOKEN, token)
                .putString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, account.getAccountName())
                .putString(SharedPreferencesUtils.ACCOUNT_INSTANCE, instance)
                .putBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, bearer)
                .putBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, account.canDownvote())
                // The home screen restores the role after it fetches the new account's site.
                .putBoolean(SharedPreferencesUtils.ACCOUNT_IS_ADMIN, false)
                .putString(SharedPreferencesUtils.ACCOUNT_IMAGE_URL, account.getProfileImageUrl()).apply();
        if (knownMode) {
            listener.switched(account);
            return;
        }

        FetchSiteInfo.fetchSiteInfo(holder, instance, token, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(SiteInfo site) {
                if (!SharedPreferencesUtils.isCurrentAccount(prefs, account.getAccountName(), instance, token)) return;
                boolean useBearer = site.supportsBearerAuth();
                holder.setAccount(instance, useBearer ? token : null);
                prefs.edit().putBoolean(modeKey, useBearer)
                        .putBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, useBearer)
                        .putBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, site.isEnable_downvotes())
                        .putBoolean(SharedPreferencesUtils.ACCOUNT_IS_ADMIN, site.getUser() != null && site.getUser().isAdmin()).apply();
                listener.switched(account);
            }

            @Override
            public void onFailure(LoadFailure failure) {
                if (SharedPreferencesUtils.isCurrentAccount(prefs, account.getAccountName(), instance, token)) {
                    listener.switched(account);
                }
            }
        });
    }

    public interface SwitchAccountListener {
        void switched(Account account);
    }
}
