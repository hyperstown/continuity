package eu.toldi.infinityforlemmy.account;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.ViewModelStoreOwner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.site.FetchSiteInfo;
import eu.toldi.infinityforlemmy.site.SiteInfo;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditDao;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.user.MyUserInfo;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/**
 * Brings what this device knows about an account in line with its instance: profile, role, subscriptions and blocks.
 * One request answers all of it.
 */
@Singleton
public class AccountSync {

    /** Called on the main thread, exactly once. */
    public interface Listener {
        default void onSynced() {
        }

        /** The instance no longer accepts the account's token. */
        default void onSignedOut() {
        }

        default void onFailed(LoadFailure failure) {
        }
    }

    private static final long FRESH_FOR_MILLIS = 15 * 60 * 1000;
    private static final String SYNC_TIME = "account_sync_time:";
    private static final String SORT_TYPE = "account_sort_type:";
    private static final String CREATES_COMMUNITIES = "account_creates_communities:";
    /** How Lemmy explains that a token does not work, or that its owner may not sign in. */
    private static final Set<String> TOKEN_REJECTED = new HashSet<>(Arrays.asList("not_logged_in", "incorrect_login",
            "couldnt_find_local_user", "couldnt_find_person", "site_ban", "deleted"));

    private final RedditDataRoomDatabase database;
    private final RetrofitHolder retrofit;
    private final SharedPreferences currentAccount;
    private final SharedPreferences internal;
    private final Executor executor;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Inject
    AccountSync(RedditDataRoomDatabase database, @Named("no_oauth") RetrofitHolder retrofit,
                @Named("current_account") SharedPreferences currentAccount,
                @Named("internal") SharedPreferences internal, Executor executor) {
        this.database = database;
        this.retrofit = retrofit;
        this.currentAccount = currentAccount;
        this.internal = internal;
        this.executor = executor;
    }

    /** Whether the last sync of an account was long enough ago for another one. */
    public boolean isDue(@Nullable String accountName) {
        long age = System.currentTimeMillis() - internal.getLong(SYNC_TIME + accountName, 0);
        return accountName != null && (age < 0 || age > FRESH_FOR_MILLIS);
    }

    /** The order that the account has chosen on its instance, as Lemmy names it, or null if that is not known. */
    @Nullable
    public String getDefaultSortType(@Nullable String accountName) {
        return internal.getString(SORT_TYPE + accountName, null);
    }

    /** Whether the account can create communities, as far as that is known. Some instances leave it to their administrators. */
    public boolean mayCreateCommunities(String accountName) {
        return internal.getBoolean(CREATES_COMMUNITIES + accountName, true);
    }

    /** A sync that a screen shows. It starts at once if one is due, and again whenever the user refreshes the screen. */
    public LoadingViewModel<Boolean> forScreen(ViewModelStoreOwner screen, String accountName) {
        return LoadingViewModel.of(screen, executor, new LoadingViewModel.Source<Boolean>() {
            @Override
            public boolean isDue() {
                return AccountSync.this.isDue(accountName);
            }

            @Override
            public void load(ApiCall.Listener<Boolean> listener) {
                sync(accountName, new Listener() {
                    @Override
                    public void onSynced() {
                        listener.onSuccess(true);
                    }

                    @Override
                    public void onSignedOut() {
                        listener.onFailure(new LoadFailure(401, "not_logged_in"));
                    }

                    @Override
                    public void onFailed(LoadFailure failure) {
                        listener.onFailure(failure);
                    }
                });
            }
        });
    }

    public void sync(String accountName, Listener listener) {
        executor.execute(() -> {
            Account account = database.accountDao().getAccountData(accountName);
            if (account == null) {
                main.post(() -> listener.onFailed(new LoadFailure(0, "couldnt_find_local_user")));
                return;
            }
            FetchSiteInfo.fetchSiteInfo(retrofit, account.getInstance_url(), account.getAccessToken(), new ApiCall.Listener<>() {
                @Override
                public void onSuccess(SiteInfo site) {
                    if (site.getUser() == null) {
                        findOutWhy(account, site, listener);
                        return;
                    }
                    storeSettings(account, site);
                    executor.execute(() -> {
                        store(account, site);
                        main.post(listener::onSynced);
                    });
                }

                @Override
                public void onFailure(LoadFailure failure) {
                    listener.onFailed(failure);
                }
            });
        });
    }

    /** Stores an account that has just signed in, with all that its instance said about it, and makes it the current one. */
    public void signIn(Account account, SiteInfo site, Runnable done) {
        executor.execute(() -> {
            database.runInTransaction(() -> {
                database.accountDao().markAllAccountsNonCurrent();
                database.accountDao().insert(account);
                store(account, site);
            });
            main.post(done);
        });
    }

    /** Lemmy answers a request with a bad token as if there was none. Only one endpoint tells what is wrong with it. */
    private void findOutWhy(Account account, SiteInfo site, Listener listener) {
        if (!site.supportsBearerAuth()) {
            listener.onSignedOut();
            return;
        }
        LemmyAPI api = retrofit.forAccount(account.getInstance_url(), account.getAccessToken()).create(LemmyAPI.class);
        ApiCall.start(api.userValidateAuth(), body -> body, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(String result) {
                listener.onFailed(new LoadFailure(200, null));
            }

            @Override
            public void onFailure(LoadFailure failure) {
                if (failure.getStatus() == 401 || TOKEN_REJECTED.contains(failure.getReason())) {
                    listener.onSignedOut();
                } else {
                    listener.onFailed(failure);
                }
            }
        });
    }

    /** The settings that belong to the account in use, if it still is the one that was asked for. */
    private void storeSettings(Account account, SiteInfo site) {
        String instance = account.getInstance_url();
        String token = account.getAccessToken();
        boolean bearer = site.supportsBearerAuth();
        SharedPreferences.Editor editor = currentAccount.edit()
                .putBoolean(SharedPreferencesUtils.instanceBearerAuthKey(instance), bearer);
        if (SharedPreferencesUtils.isCurrentAccount(currentAccount, account.getAccountName(), instance, token)) {
            if (bearer != currentAccount.getBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, true)) {
                retrofit.setAccount(instance, bearer ? token : null);
            }
            SharedPreferencesUtils.putRoles(editor, site.getUser())
                    .putBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, bearer)
                    .putBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, site.isEnable_downvotes())
                    .putString(SharedPreferencesUtils.ACCOUNT_IMAGE_URL, site.getUser().getProfileImageUrl());
        }
        editor.apply();
    }

    @WorkerThread
    private void store(Account account, SiteInfo site) {
        String name = account.getAccountName();
        MyUserInfo user = site.getUser();
        database.runInTransaction(() -> {
            if (database.accountDao().getAccountData(name) == null) {
                // Removed while the instance was answering.
                return;
            }
            database.accountDao().updateProfile(name, user.getDisplayName(), user.getProfileImageUrl(),
                    user.getBannerImageUrl(), site.isEnable_downvotes());
            storeSubscriptions(name, user.getSubscriptions(name));
            database.blockDao().deleteAll(name);
            database.blockDao().insertAll(user.getBlocks(name));
        });
        internal.edit()
                .putLong(SYNC_TIME + name, System.currentTimeMillis())
                .putString(SORT_TYPE + name, user.getDefaultSortType())
                .putBoolean(CREATES_COMMUNITIES + name, user.isAdmin() || !site.isCommunity_creation_admin_only())
                .apply();
    }

    /** Writes only what differs, because every change rebuilds the navigation drawer and the tabs of the home screen. */
    private void storeSubscriptions(String accountName, List<SubscribedSubredditData> subscriptions) {
        SubscribedSubredditDao dao = database.subscribedSubredditDao();
        Map<Integer, SubscribedSubredditData> stored = new HashMap<>();
        for (SubscribedSubredditData subscription : dao.getAllSubscribedSubredditsList(accountName)) {
            stored.put(subscription.getId(), subscription);
        }
        List<SubscribedSubredditData> changed = new ArrayList<>();
        for (SubscribedSubredditData subscription : subscriptions) {
            SubscribedSubredditData old = stored.remove(subscription.getId());
            if (old != null) {
                subscription.setFavorite(old.isFavorite());
            }
            if (old == null || !Objects.equals(old.getName(), subscription.getName())
                    || !Objects.equals(old.getQualified_name(), subscription.getQualified_name())
                    || !Objects.equals(old.getIconUrl(), subscription.getIconUrl())) {
                changed.add(subscription);
            }
        }
        // What is left is no longer subscribed to.
        for (SubscribedSubredditData gone : stored.values()) {
            dao.delete(gone);
        }
        if (!changed.isEmpty()) {
            dao.insertAll(changed);
        }
    }
}
