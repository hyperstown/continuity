package eu.toldi.infinityforlemmy.activities;

import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.inputmethod.EditorInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentPagerAdapter;
import androidx.viewpager.widget.ViewPager;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.ToolbarSearch;
import eu.toldi.infinityforlemmy.customviews.slidr.Slidr;
import eu.toldi.infinityforlemmy.databinding.ActivitySubscribedThingListingBinding;
import eu.toldi.infinityforlemmy.events.GoBackToMainPageEvent;
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent;
import eu.toldi.infinityforlemmy.fragments.ThingListFragment;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;

/** A screen with lists of things that this device stores, as tabs if there are more than one, and a search field for them. */
public abstract class ThingListActivity extends BaseActivity implements ActivityToolbarInterface {
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;

    /** The full name of the current account; null while signed out. */
    @Nullable
    String accountName;
    ActivitySubscribedThingListingBinding binding;
    private ToolbarSearch search;
    private Lists lists;

    abstract void inject(AppComponent component);

    /** The names of the lists. */
    abstract int[] getListTitles();

    abstract ThingListFragment<?> createList(int position);

    int getMenu() {
        return R.menu.thing_list_activity;
    }

    void onListSelected(int position) {
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        inject(((Infinity) getApplication()).getAppComponent());
        super.onCreate(savedInstanceState);
        accountName = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        binding = ActivitySubscribedThingListingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        EventBus.getDefault().register(this);
        applyCustomTheme();

        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.SWIPE_RIGHT_TO_GO_BACK, true)) {
            mSliderPanel = Slidr.attach(this);
        }
        if (isChangeStatusBarIconColor()) {
            addOnOffsetChangedListener(binding.appbarLayoutSubscribedThingListingActivity);
        }
        if (isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            drawBehindSystemBars();
        }

        setSupportActionBar(binding.toolbarSubscribedThingListingActivity);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        setToolbarGoToTop(binding.toolbarSubscribedThingListingActivity);

        EditText searchField = binding.searchEditTextSubscribedThingListingActivity;
        if (accountName == null) {
            searchField.setImeOptions(searchField.getImeOptions() | EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
        search = new ToolbarSearch(this, searchField);
        showLists();
    }

    private void drawBehindSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        }
        int margin = (int) Utils.convertDpToPixel(16, this);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets allInsets = Utils.getInsets(insets, true, isForcedImmersiveInterface());
            setMargins(binding.toolbarSubscribedThingListingActivity, allInsets.left, allInsets.top, allInsets.right, IGNORE_MARGIN);
            setMargins(binding.tabLayoutSubscribedThingListingActivity, allInsets.left, IGNORE_MARGIN, allInsets.right, IGNORE_MARGIN);
            setMargins(binding.fabSubscribedThingListingActivity, IGNORE_MARGIN, IGNORE_MARGIN, margin + allInsets.right,
                    margin + allInsets.bottom);
            binding.viewPagerSubscribedThingListingActivity.setPadding(allInsets.left, 0, allInsets.right, 0);
            return insets;
        });
    }

    private void showLists() {
        lists = new Lists();
        ViewPager pager = binding.viewPagerSubscribedThingListingActivity;
        pager.setAdapter(lists);
        pager.setOffscreenPageLimit(Math.max(1, lists.getCount() - 1));
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                selectList(position);
            }
        });
        binding.tabLayoutSubscribedThingListingActivity.setupWithViewPager(pager);
        binding.tabLayoutSubscribedThingListingActivity.setVisibility(lists.getCount() > 1 ? View.VISIBLE : View.GONE);
        binding.fabSubscribedThingListingActivity.setVisibility(View.GONE);
        selectList(pager.getCurrentItem());
    }

    /** A swipe to the right closes the screen only from the first list. From the others it leads to the list before. */
    private void selectList(int position) {
        if (position == 0) {
            unlockSwipeRightToGoBack();
        } else {
            lockSwipeRightToGoBack();
        }
        onListSelected(position);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(getMenu(), menu);
        applyMenuItemTheme(menu);
        search.setMenuItem(menu.findItem(R.id.action_search_thing_list_activity));
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            if (!search.close()) {
                finish();
            }
            return true;
        } else if (item.getItemId() == R.id.action_search_thing_list_activity) {
            search.open();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected SharedPreferences getDefaultSharedPreferences() {
        return mSharedPreferences;
    }

    @Override
    protected CustomThemeWrapper getCustomThemeWrapper() {
        return mCustomThemeWrapper;
    }

    @Override
    protected void applyCustomTheme() {
        binding.getRoot().setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbarLayoutSubscribedThingListingActivity,
                binding.collapsingToolbarLayoutSubscribedThingListingActivity, binding.toolbarSubscribedThingListingActivity);
        applyTabLayoutTheme(binding.tabLayoutSubscribedThingListingActivity);
        applyFABTheme(binding.fabSubscribedThingListingActivity, mSharedPreferences.getBoolean(SharedPreferencesUtils.USE_CIRCULAR_FAB, false));
        binding.searchEditTextSubscribedThingListingActivity.setTextColor(mCustomThemeWrapper.getToolbarPrimaryTextAndIconColor());
        binding.searchEditTextSubscribedThingListingActivity.setHintTextColor(mCustomThemeWrapper.getToolbarSecondaryTextColor());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        EventBus.getDefault().unregister(this);
    }

    @Subscribe
    public void onAccountSwitchEvent(SwitchAccountEvent event) {
        finish();
    }

    @Subscribe
    public void goBackToMainPageEvent(GoBackToMainPageEvent event) {
        finish();
    }

    @Override
    public void onLongPress() {
        if (lists != null && lists.current != null) {
            lists.current.goBackToTop();
        }
    }

    @Override
    public void lockSwipeRightToGoBack() {
        if (mSliderPanel != null) {
            mSliderPanel.lock();
        }
    }

    @Override
    public void unlockSwipeRightToGoBack() {
        if (mSliderPanel != null) {
            mSliderPanel.unlock();
        }
    }

    private final class Lists extends FragmentPagerAdapter {
        @Nullable
        private ThingListFragment<?> current;

        private Lists() {
            super(getSupportFragmentManager(), BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT);
        }

        @NonNull
        @Override
        public Fragment getItem(int position) {
            return createList(position);
        }

        @Override
        public int getCount() {
            return getListTitles().length;
        }

        @Override
        public CharSequence getPageTitle(int position) {
            return Utils.getTabTextWithCustomFont(typeface, getString(getListTitles()[position]));
        }

        @Override
        public void setPrimaryItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
            super.setPrimaryItem(container, position, object);
            current = (ThingListFragment<?>) object;
        }
    }
}
