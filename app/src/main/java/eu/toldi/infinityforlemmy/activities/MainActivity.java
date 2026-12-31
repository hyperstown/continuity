package eu.toldi.infinityforlemmy.activities;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewGroupCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.android.material.textfield.TextInputEditText;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.PullNotificationWorker;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.account.AccountSync;
import eu.toldi.infinityforlemmy.account.AccountSettingsAPI;
import eu.toldi.infinityforlemmy.asynctasks.SwitchAccount;
import eu.toldi.infinityforlemmy.asynctasks.SwitchToAnonymousMode;
import eu.toldi.infinityforlemmy.databinding.ActivityMainBinding;
import eu.toldi.infinityforlemmy.databinding.DialogGoToThingEditTextBinding;
import eu.toldi.infinityforlemmy.events.InboxCountEvent;
import eu.toldi.infinityforlemmy.events.RecreateActivityEvent;
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.navigation.HomeTab;
import eu.toldi.infinityforlemmy.navigation.HomeTabSettings;
import eu.toldi.infinityforlemmy.navigation.HomeViewModel;
import eu.toldi.infinityforlemmy.navigation.NavigationDrawer;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.user.NamePlace;
import eu.toldi.infinityforlemmy.user.NameSettings;
import eu.toldi.infinityforlemmy.utils.APIUtils;
import eu.toldi.infinityforlemmy.utils.FieldErrors;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** The main page: the feeds of the user as tabs, and a drawer that leads to everything else. */
public class MainActivity extends FeedActivity implements NavigationDrawer.Listener {

    private static final String OPEN_TAB_STATE = "OTS";

    @Inject
    AccountSync accountSync;
    @Inject
    @Named("main_activity_tabs")
    SharedPreferences mMainActivityTabsSharedPreferences;
    @Inject
    @Named("navigation_drawer")
    SharedPreferences mNavigationDrawerSharedPreferences;
    @Inject
    @Named("security")
    SharedPreferences mSecuritySharedPreferences;
    @Inject
    @Named("internal")
    SharedPreferences mInternalSharedPreferences;

    private ActivityMainBinding binding;
    private NavigationDrawer drawer;
    private HomeTabSettings tabSettings;
    private HomeViewModel home;
    private TabsAdapter tabsAdapter;
    /** The tab that was open before Android started this screen again; 0 for none. */
    private long tabToRestore;
    /** Whether this screen was just opened, instead of started again by Android, for example after a rotation. */
    private boolean justOpened;
    /** Whether the user has not seen this screen yet and it still waits for the communities. */
    private boolean justCreated;
    private AlertDialog tokenExpiredDialog;

    private final ActivityResultLauncher<Intent> signIn = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    restart();
                }
            });
    private final ActivityResultLauncher<String> askForPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), isGranted -> mInternalSharedPreferences.edit()
                    .putBoolean(SharedPreferencesUtils.HAS_REQUESTED_NOTIFICATION_PERMISSION, true).apply());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        ((Infinity) getApplication()).getAppComponent().inject(this);
        setTheme(R.style.AppTheme_NoActionBarWithTransparentStatusBar);
        setHasDrawerLayout();
        super.onCreate(savedInstanceState);
        getOnBackPressedDispatcher().addCallback(this, backCallback);
        // This page starts again whenever the user has changed the account or the instance.
        mRetrofit.useCurrentAccount(mSharedPreferences, mCurrentAccountSharedPreferences);
        justOpened = savedInstanceState == null;
        justCreated = justOpened;
        tabToRestore = justOpened ? 0 : savedInstanceState.getLong(OPEN_TAB_STATE);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        prepareStatusBar();
        showScreen(binding.getRoot());
        drawer = new NavigationDrawer(this, binding, mCustomThemeWrapper, mSharedPreferences,
                mNsfwAndSpoilerSharedPreferences, mNavigationDrawerSharedPreferences, mSecuritySharedPreferences,
                mAccountName, this);
        tabSettings = new HomeTabSettings(mMainActivityTabsSharedPreferences, mAccountName);
        tabsAdapter = new TabsAdapter();
        pages.setAdapter(tabsAdapter);
        new TabLayoutMediator(tabs, pages, (tab, position) ->
                Utils.setTitleWithCustomFontToTab(typeface, tab, tabsAdapter.tabs.get(position).getTitle())).attach();
        showDatabase();
        showTabs();
        setUpNotifications();
    }

    /** The drawer covers the status bar, so it is the drawer that colors it. */
    private void prepareStatusBar() {
        if (!isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            binding.drawerLayout.setStatusBarBackgroundColor(mCustomThemeWrapper.getColorPrimaryDark());
            return;
        }
        binding.drawerLayout.setStatusBarBackgroundColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            binding.drawerLayout.setFitsSystemWindows(false);
        }
        ViewGroupCompat.installCompatInsetsDispatch(binding.drawerLayout);
    }

    private void showDatabase() {
        home = HomeViewModel.of(this, mRedditDataRoomDatabase, mAccountName == null ? "-" : mAccountName);
        home.getAccount().observe(this, drawer::showAccount);
        home.getOtherAccounts().observe(this, drawer::showOtherAccounts);
        home.getGroups().observe(this, groups -> showTabs());
        home.getCommunities().observe(this, communities -> {
            drawer.showCommunities(communities);
            showTabs();
            if (justCreated && communities.isEmpty()) {
                tabsAdapter.leaveEmptyFeed();
            }
            justCreated = false;
        });
    }

    private void showTabs() {
        List<HomeTab> newTabs = tabSettings.list(this, home.getGroups().getValue(), home.getCommunities().getValue(),
                NameSettings.read(mSharedPreferences, mAccountName, NamePlace.LIST));
        tabs.setVisibility(tabSettings.getShowNames() ? View.VISIBLE : View.GONE);
        tabsAdapter.show(newTabs);
    }

    private void setUpNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !mInternalSharedPreferences.getBoolean(SharedPreferencesUtils.HAS_REQUESTED_NOTIFICATION_PERMISSION, false)) {
            askForPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
        PullNotificationWorker.schedule(this, mSharedPreferences.getBoolean(SharedPreferencesUtils.ENABLE_NOTIFICATION_KEY, true),
                mSharedPreferences.getString(SharedPreferencesUtils.NOTIFICATION_INTERVAL_KEY, "1"), false);
    }

    @Override
    protected void onStart() {
        super.onStart();
        // The user may come back from the settings.
        showTabs();
        updateDrawer();
    }

    private void updateDrawer() {
        boolean isModerator = SharedPreferencesUtils.isModerator(mCurrentAccountSharedPreferences);
        drawer.update(inboxCount.get(), isModerator ? inboxCount.getCases().getAll() : null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (belongsToOtherAccount()) {
            restart();
        } else if (mAccessToken != null && (justOpened || accountSync.isDue(mAccountName))) {
            justOpened = false;
            syncAccount();
        }
    }

    /** Whether the account, or the instance to read without one, was changed on another screen. */
    private boolean belongsToOtherAccount() {
        if (!Objects.equals(mAccountName, mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null))) {
            return true;
        }
        String instance = mSharedPreferences.getString(SharedPreferencesUtils.ANONYMOUS_ACCOUNT_INSTANCE, APIUtils.API_BASE_URI);
        return mAccountName == null && !Objects.equals(LemmyUtils.host(instance), LemmyUtils.host(mRetrofit.getBaseURL()));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(OPEN_TAB_STATE, tabToRestore == 0 ? tabsAdapter.getItemId(pages.getCurrentItem()) : tabToRestore);
    }

    @Override
    protected boolean isMainPage() {
        return true;
    }

    @NonNull
    @Override
    protected Insets applyInsets(@NonNull Insets insets) {
        drawer.applyInsets(insets);
        return super.applyInsets(insets);
    }

    @Override
    public void onInboxCountChanged(InboxCountEvent event) {
        super.onInboxCountChanged(event);
        updateDrawer();
    }

    @Override
    protected void refresh() {
        super.refresh();
        syncAccount();
    }

    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            if (drawer.isOpen()) {
                drawer.close();
                return;
            }
            switch (Integer.parseInt(mSharedPreferences.getString(SharedPreferencesUtils.MAIN_PAGE_BACK_BUTTON_ACTION, "0"))) {
                case SharedPreferencesUtils.MAIN_PAGE_BACK_BUTTON_ACTION_CONFIRM_EXIT:
                    new MaterialAlertDialogBuilder(MainActivity.this, R.style.MaterialAlertDialogTheme)
                            .setTitle(R.string.exit_app)
                            .setPositiveButton(R.string.yes, (dialog, which) -> finish())
                            .setNegativeButton(R.string.no, null)
                            .show();
                    break;
                case SharedPreferencesUtils.MAIN_PAGE_BACK_BUTTON_ACTION_OPEN_NAVIGATION_DRAWER:
                    drawer.open();
                    break;
                default:
                    // What Android does by itself, which usually closes this screen.
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
            }
        }
    };

    // The account

    /** Brings the account, its subscriptions and blocks, and the number of unread messages up to date. */
    private void syncAccount() {
        if (mAccessToken == null) {
            return;
        }
        accountSync.sync(mAccountName, new AccountSync.Listener() {
            @Override
            public void onSignedOut() {
                showTokenExpired();
            }
        });
        inboxCount.renew();
    }

    private void showTokenExpired() {
        if (isFinishing() || isDestroyed() || tokenExpiredDialog != null && tokenExpiredDialog.isShowing()) {
            return;
        }
        tokenExpiredDialog = new MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.token_expired)
                .setMessage(R.string.token_expired_message)
                .setPositiveButton(R.string.sign_in_again, (dialog, which) -> signIn.launch(new Intent(this, LoginActivity.class)
                        .putExtra(LoginActivity.EXTRA_INPUT_USERNAME, LemmyUtils.splitFullName(mAccountName)[0])
                        .putExtra(LoginActivity.EXTRA_INPUT_INSTANCE, mRetrofit.getBaseURL())))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void addAccount() {
        signIn.launch(new Intent(this, LoginActivity.class));
    }

    @Override
    public void switchTo(@NonNull Account account) {
        SwitchAccount.switchAccount(mRedditDataRoomDatabase, mRetrofit, mCurrentAccountSharedPreferences,
                new Handler(Looper.getMainLooper()), account.getAccountName(), newAccount -> restart());
    }

    @Override
    public void leaveAccount(boolean signOut) {
        if (signOut) {
            invalidateSession(mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null));
        }
        SwitchToAnonymousMode.switchToAnonymousMode(mRedditDataRoomDatabase, mCurrentAccountSharedPreferences,
                mExecutor, new Handler(Looper.getMainLooper()), signOut, this::restart);
    }

    /** Asks the instance to invalidate the token that the app is about to forget. Failures are ignored. */
    private void invalidateSession(@Nullable String instance) {
        if (instance == null || mAccessToken == null) {
            return;
        }
        mRetrofit.forAccount(instance, mAccessToken).create(AccountSettingsAPI.class)
                .logout(Collections.singletonMap("auth", mAccessToken))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                        if (response.errorBody() != null) {
                            response.errorBody().close();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<String> call, @NonNull Throwable t) {
                    }
                });
    }

    @Override
    public void changeInstance() {
        DialogGoToThingEditTextBinding dialogBinding = DialogGoToThingEditTextBinding.inflate(getLayoutInflater());
        TextInputEditText address = dialogBinding.textInputEditTextGoToThingEditText;
        address.setText(mRetrofit.getBaseURL());
        FieldErrors.hideOnChange(dialogBinding.textInputLayoutGoToThingEditText);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.anonymous_account_instance)
                .setView(dialogBinding.getRoot())
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .setOnDismissListener(view -> Utils.hideKeyboard(this))
                .show();
        Runnable confirm = () -> {
            String instance = LemmyUtils.instanceUrl(address.getText().toString());
            if (instance == null) {
                FieldErrors.show(dialogBinding.textInputLayoutGoToThingEditText, R.string.invalid_instance_address);
                return;
            }
            dialog.dismiss();
            mSharedPreferences.edit().putString(SharedPreferencesUtils.ANONYMOUS_ACCOUNT_INSTANCE, instance).apply();
            restart();
        };
        // Set here because a button that the builder sets up closes the dialog, also when the address is wrong.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> confirm.run());
        address.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            confirm.run();
            return true;
        });
        address.requestFocus();
        Utils.showKeyboard(this, new Handler(Looper.getMainLooper()), address);
    }

    /** Starts this page again, for the account and the instance that are in use now. */
    private void restart() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    /** This page starts again as soon as the user comes back to it, see {@link #onResume}. */
    @Subscribe
    @Override
    public void onAccountSwitched(SwitchAccountEvent event) {
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRecreateActivityEvent(RecreateActivityEvent event) {
        ActivityCompat.recreate(this);
    }

    private class TabsAdapter extends FragmentStateAdapter {
        private List<HomeTab> tabs = Collections.emptyList();

        TabsAdapter() {
            super(MainActivity.this);
        }

        void show(List<HomeTab> newTabs) {
            if (newTabs.equals(tabs)) {
                return;
            }
            long openTab = tabToRestore == 0 ? getItemId(pages.getCurrentItem()) : tabToRestore;
            tabs = newTabs;
            notifyDataSetChanged();
            // The open tab may have moved.
            for (int i = 0; i < tabs.size(); i++) {
                if (tabs.get(i).getId() == openTab) {
                    pages.setCurrentItem(i, false);
                    tabToRestore = 0;
                }
            }
            if (home.getGroups().getValue() != null && home.getCommunities().getValue() != null) {
                // All tabs are there, so that one is gone.
                tabToRestore = 0;
            }
        }

        /** Goes on to the local posts if the first tab has nothing, because the user has not subscribed to any community. */
        void leaveEmptyFeed() {
            if (pages.getCurrentItem() != 0 || !tabs.get(0).getFeed().isHome(PostFeed.SUBSCRIBED)) {
                return;
            }
            for (int i = 0; i < tabs.size(); i++) {
                if (tabs.get(i).getFeed().isHome(PostFeed.LOCAL)) {
                    pages.setCurrentItem(i, false);
                    return;
                }
            }
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            return PostFragment.newInstance(tabs.get(position).getFeed());
        }

        @Override
        public int getItemCount() {
            return tabs.size();
        }

        @Override
        public long getItemId(int position) {
            return position < tabs.size() ? tabs.get(position).getId() : RecyclerView.NO_ID;
        }

        @Override
        public boolean containsItem(long itemId) {
            for (HomeTab tab : tabs) {
                if (tab.getId() == itemId) {
                    return true;
                }
            }
            return false;
        }
    }
}
