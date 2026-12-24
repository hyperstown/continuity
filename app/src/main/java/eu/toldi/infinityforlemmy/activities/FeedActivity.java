package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.MenuRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.bottomsheetfragments.PostTypeBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.RandomBottomSheetFragment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.GoToDialog;
import eu.toldi.infinityforlemmy.events.ChangeInboxCountEvent;
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent;
import eu.toldi.infinityforlemmy.fragments.ListPage;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.navigation.FeedAction;
import eu.toldi.infinityforlemmy.navigation.FeedActionListener;
import eu.toldi.infinityforlemmy.navigation.FeedNavigation;
import eu.toldi.infinityforlemmy.navigation.NavigationSettings;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;

/**
 * A screen with posts: one list or several pages with lists, a toolbar, the round button and, if the user wants it, a
 * bar with more buttons. This class knows what the buttons do, its subclasses know which lists there are.
 */
public abstract class FeedActivity extends BaseActivity implements ActivityToolbarInterface, FeedActionListener,
        PostTypeBottomSheetFragment.PostTypeSelectionCallback, RecyclerViewContentScrollingInterface {

    /** Makes the page at a position. */
    protected interface PageFactory {
        Fragment create(int position);
    }

    @Inject
    @Named("no_oauth")
    RetrofitHolder mRetrofit;
    @Inject
    RedditDataRoomDatabase mRedditDataRoomDatabase;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    @Named("nsfw_and_spoiler")
    SharedPreferences mNsfwAndSpoilerSharedPreferences;
    @Inject
    @Named("bottom_app_bar")
    SharedPreferences mBottomAppBarSharedPreference;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    Executor mExecutor;

    /** Null when signed out. */
    @Nullable
    String mAccessToken;
    /** The full name of the account; null when signed out. */
    @Nullable
    String mAccountName;

    private View root;
    private Toolbar toolbar;
    TabLayout tabs;
    private FeedNavigation navigation;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mAccessToken = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        mAccountName = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        EventBus.getDefault().register(this);
    }

    /** @param root of activity_feed, or of another layout with the same ids and the feed_pages in it */
    protected void showScreen(@NonNull View root) {
        setContentView(root);
        this.root = root;
        toolbar = findViewById(R.id.toolbar);
        tabs = findViewById(R.id.tab_layout);
        navigation = new FeedNavigation(this, findViewById(R.id.fab), mSharedPreferences,
                new NavigationSettings(mBottomAppBarSharedPreference, isMainPage(), mAccessToken != null),
                getButtonActions(), mCustomThemeWrapper, this);
        applyCustomTheme();
        if (!isMainPage()) {
            enableSwipeRightToGoBack();
        }
        setPages(findViewById(R.id.page_container));
        fixViewPager2Sensitivity(pages);
        if (isChangeStatusBarIconColor()) {
            addOnOffsetChangedListener(findViewById(R.id.appbar_layout));
        }
        drawBehindSystemBars(root, false, this::applyInsets);
        setSupportActionBar(toolbar);
        setToolbarGoToTop(toolbar);
    }

    /** @param titles one for each page; they are only visible if there are several */
    protected void showPages(@NonNull PageFactory factory, @StringRes int... titles) {
        pages.setAdapter(new FragmentStateAdapter(this) {
            @NonNull
            @Override
            public Fragment createFragment(int position) {
                return factory.create(position);
            }

            @Override
            public int getItemCount() {
                return titles.length;
            }
        });
        tabs.setVisibility(titles.length > 1 ? View.VISIBLE : View.GONE);
        new TabLayoutMediator(tabs, pages, (tab, position) ->
                Utils.setTitleWithCustomFontToTab(typeface, tab, getString(titles[position]))).attach();
    }

    /** Keeps the views clear of the system's bars and the cutout. */
    protected void applyInsets(@NonNull Insets insets) {
        navigation.applyInsets(insets, pages);
        setMargins(toolbar, insets.left, insets.top, insets.right, IGNORE_MARGIN);
        tabs.setPadding(insets.left, 0, insets.right, 0);
    }

    @Override
    protected void applyCustomTheme() {
        root.setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(findViewById(R.id.appbar_layout),
                findViewById(R.id.collapsing_toolbar_layout), toolbar, !hasHeader());
        applyTabLayoutTheme(tabs);
    }

    /** Whether the settings of the main page apply to the buttons. That page is also not closed by a swipe. */
    protected boolean isMainPage() {
        return false;
    }

    /** Whether there is more than the toolbar above the lists, such as a picture that shows behind it. */
    protected boolean hasHeader() {
        return false;
    }

    /** Whether all posts are from one community that is not safe for work. */
    public boolean isNsfwCommunity() {
        return false;
    }

    /** What the round button does if that is not up to the user: the first of these. The others are in its menu. */
    @NonNull
    protected List<FeedAction> getButtonActions() {
        return Collections.emptyList();
    }

    /** The community that a new post is meant for, null if the user has to choose one. */
    @Nullable
    protected String getCommunityForNewPosts() {
        return null;
    }

    @NonNull
    protected Intent getSearchIntent() {
        return new Intent(this, SearchActivity.class);
    }

    /** Whether the user can choose the order of the posts here. */
    protected boolean canSort() {
        return true;
    }

    /** The menu with what only this screen offers; 0 if there is nothing like that. */
    @MenuRes
    protected int getMenu() {
        return 0;
    }

    @Override
    protected void onStart() {
        super.onStart();
        navigation.update(SharedPreferencesUtils.inboxCount(mCurrentAccountSharedPreferences));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        EventBus.getDefault().unregister(this);
    }

    @Override
    protected SharedPreferences getDefaultSharedPreferences() {
        return mSharedPreferences;
    }

    @Override
    protected CustomThemeWrapper getCustomThemeWrapper() {
        return mCustomThemeWrapper;
    }

    protected boolean isNsfwAllowed() {
        return SharedPreferencesUtils.isNsfwAllowed(mSharedPreferences, mNsfwAndSpoilerSharedPreferences, mAccountName);
    }

    // Pages

    /** The page in front; null while the screen has not made it. */
    @Nullable
    protected ListPage getPage() {
        return getPage(pages.getCurrentItem());
    }

    @Nullable
    protected ListPage getPage(int position) {
        FragmentStateAdapter adapter = (FragmentStateAdapter) pages.getAdapter();
        return adapter == null ? null : (ListPage) getSupportFragmentManager().findFragmentByTag("f" + adapter.getItemId(position));
    }

    @Override
    protected boolean canSwipeBetweenPages() {
        return pages.getAdapter() != null && pages.getAdapter().getItemCount() > 1 && super.canSwipeBetweenPages();
    }

    @Override
    protected void onPageSelected(int position) {
        super.onPageSelected(position);
        navigation.show();
        displaySortType();
    }

    @Override
    public void displaySortType() {
        ListPage page = getPage();
        Utils.displaySortTypeInToolbar(page == null ? null : page.getSortType(), toolbar);
    }

    @Override
    public void contentScrollUp() {
        navigation.show();
    }

    @Override
    public void contentScrollDown() {
        navigation.hide();
    }

    @Override
    public void onLongPress() {
        run(FeedAction.TOP);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        ListPage page = getPage();
        return page != null && page.handleKeyDown(keyCode) || super.onKeyDown(keyCode, event);
    }

    /** Loads the list in front again, and whatever else this screen shows. */
    protected void refresh() {
        ListPage page = getPage();
        if (page != null) {
            page.refresh();
        }
    }

    // What the buttons do

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.feed, menu);
        menu.findItem(R.id.action_sort).setVisible(canSort());
        if (getMenu() != 0) {
            getMenuInflater().inflate(getMenu(), menu);
        }
        applyMenuItemTheme(menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == android.R.id.home) {
            finish();
        } else if (itemId == R.id.action_search) {
            run(FeedAction.SEARCH);
        } else if (itemId == R.id.action_sort) {
            run(FeedAction.SORT);
        } else if (itemId == R.id.action_refresh) {
            run(FeedAction.REFRESH);
        } else if (itemId == R.id.action_change_post_layout) {
            run(FeedAction.LAYOUT);
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    @Override
    public void run(@NonNull FeedAction action) {
        ListPage page = getPage();
        if (action == FeedAction.SORT && (!canSort() || page instanceof PostFragment && page.getSortType() == null)) {
            Toast.makeText(this, R.string.posts_cannot_be_sorted, Toast.LENGTH_SHORT).show();
            return;
        }
        boolean isForPosts = action == FeedAction.LAYOUT || action == FeedAction.HIDE_READ || action == FeedAction.FILTER
                || action == FeedAction.SORT && page != null && page.getSortType() == null;
        if (isForPosts && page != null && !(page instanceof PostFragment)) {
            // The posts are on the first page, which gets its list in the next layout.
            pages.setCurrentItem(0, false);
            pages.post(() -> run(action, getPage()));
        } else {
            run(action, page);
        }
    }

    private void run(FeedAction action, @Nullable ListPage page) {
        PostFragment posts = page instanceof PostFragment ? (PostFragment) page : null;
        switch (action) {
            case HOME:
                // Closes the screens above the main page, or opens it if this screen was opened from a link.
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                break;
            case SUBSCRIPTIONS:
                startActivity(new Intent(this, SubscribedThingListingActivity.class));
                break;
            case GROUPS:
                startActivity(new Intent(this, SubscribedThingListingActivity.class)
                        .putExtra(SubscribedThingListingActivity.EXTRA_SHOW_MULTIREDDITS, true));
                break;
            case INBOX:
                startActivity(new Intent(this, InboxActivity.class));
                break;
            case PROFILE:
                startActivity(ViewUserDetailActivity.intent(this, mAccountName));
                break;
            case UPVOTED:
                startActivity(AccountListActivity.intent(this, PostFeed.UPVOTED));
                break;
            case DOWNVOTED:
                startActivity(AccountListActivity.intent(this, PostFeed.DOWNVOTED));
                break;
            case SAVED:
                startActivity(AccountListActivity.intent(this, PostFeed.SAVED));
                break;
            case HIDDEN:
                startActivity(AccountListActivity.intent(this, PostFeed.HIDDEN));
                break;
            case SUBMIT:
                new PostTypeBottomSheetFragment().show(getSupportFragmentManager(), null);
                break;
            case SEARCH:
                startActivity(getSearchIntent());
                break;
            case GO_TO_COMMUNITY:
                GoToDialog.community(this, mCustomThemeWrapper, mRetrofit, mAccessToken, isNsfwAllowed());
                break;
            case GO_TO_USER:
                GoToDialog.user(this);
                break;
            case RANDOM:
                RandomBottomSheetFragment.show(this, isNsfwAllowed());
                break;
            case REFRESH:
                refresh();
                break;
            case SORT:
                if (page != null) {
                    page.chooseSortType();
                }
                break;
            case TOP:
                if (page != null) {
                    page.goBackToTop();
                }
                break;
            case LAYOUT:
                if (posts != null) {
                    posts.choosePostLayout();
                }
                break;
            case HIDE_READ:
                if (posts != null) {
                    posts.hideReadPosts();
                }
                break;
            case FILTER:
                if (posts != null) {
                    posts.filterPosts();
                }
                break;
        }
    }

    @Override
    public void postTypeSelected(int postType) {
        Intent intent = new Intent(this, postType == PostTypeBottomSheetFragment.TYPE_TEXT ? PostTextActivity.class
                : postType == PostTypeBottomSheetFragment.TYPE_LINK ? PostLinkActivity.class : PostImageActivity.class);
        String community = getCommunityForNewPosts();
        if (community != null) {
            intent.putExtra(PostTextActivity.EXTRA_SUBREDDIT_NAME, community);
        }
        startActivity(intent);
    }

    // Events

    protected void showInboxCount(int count) {
        navigation.showInboxCount(count);
    }

    @Subscribe
    public void onInboxCountChanged(ChangeInboxCountEvent event) {
        // Whoever posts this has already stored the new count.
        showInboxCount(SharedPreferencesUtils.inboxCount(mCurrentAccountSharedPreferences));
    }

    @Subscribe
    public void onAccountSwitched(SwitchAccountEvent event) {
        finish();
    }
}
