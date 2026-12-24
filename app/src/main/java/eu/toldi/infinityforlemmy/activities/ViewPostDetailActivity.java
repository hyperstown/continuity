package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.inputmethod.EditorInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.evernote.android.state.State;
import com.github.piasy.biv.BigImageViewer;
import com.github.piasy.biv.loader.glide.GlideImageLoader;
import com.google.android.material.snackbar.Snackbar;
import com.livefront.bridge.Bridge;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.SaveComment;
import eu.toldi.infinityforlemmy.SaveThing;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.asynctasks.SwitchAccount;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ActivityViewPostDetailBinding;
import eu.toldi.infinityforlemmy.events.PostListRequestEvent;
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent;
import eu.toldi.infinityforlemmy.fragments.MorePostsFragment;
import eu.toldi.infinityforlemmy.fragments.ViewPostDetailFragment;
import eu.toldi.infinityforlemmy.post.FeedLoaders;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.post.PostPagerViewModel;
import eu.toldi.infinityforlemmy.postfilter.PostFilter;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import okhttp3.OkHttpClient;

/** A post with its comments. If the user wants it, a swipe leads to the next post of the list that it was opened from. */
public class ViewPostDetailActivity extends BaseActivity implements ActivityToolbarInterface {

    public static final String EXTRA_POST_DATA = "EPD";
    /** The id of the post, if {@link #EXTRA_POST_DATA} is missing. */
    public static final String EXTRA_POST_ID = "EPI";
    public static final String EXTRA_SINGLE_COMMENT_ID = "ESCI";
    public static final String EXTRA_SINGLE_COMMENT_PARENT_ID = "ESCPI";
    public static final String EXTRA_COMMENT_REPLY_ID = "comment_reply_id";
    public static final String EXTRA_NEW_ACCOUNT_NAME = "ENAN";
    /** The number of the list that the post was opened from. */
    public static final String EXTRA_POST_FRAGMENT_ID = "EPFI";
    public static final String EXTRA_IS_NSFW_SUBREDDIT = "EINS";
    public static final int EDIT_COMMENT_REQUEST_CODE = 3;

    /** With so few posts left, the next ones are loaded. */
    private static final int LOAD_MORE_BEFORE_END = 5;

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
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    @Named("glide")
    OkHttpClient okHttpClient;
    @Inject
    FeedLoaders feedLoaders;

    /** The account to change to first; a notification may be for another one than the current. */
    @State
    String newAccountName;
    // The list that the post was opened from. This is only needed if Android ends the app in the background.
    @State
    ArrayList<Post> posts;
    @State
    PostFeed feed;
    @State
    PostFilter filter;
    @State
    SortType.Type sortType;

    private ActivityViewPostDetailBinding binding;
    private PostPagerViewModel pager;
    /** The post that the user opened; null if it has to be loaded first. */
    @Nullable
    private Post post;
    private String accessToken;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        BigImageViewer.initialize(GlideImageLoader.with(getApplicationContext(), okHttpClient));
        Bridge.restoreInstanceState(this, savedInstanceState);
        EventBus.getDefault().register(this);

        accessToken = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        post = getIntent().getParcelableExtra(EXTRA_POST_DATA);
        pager = PostPagerViewModel.of(this, feedLoaders);
        if (savedInstanceState == null) {
            newAccountName = getIntent().getStringExtra(EXTRA_NEW_ACCOUNT_NAME);
            if (canSwipeBetweenPages()) {
                // The list answers right away, if it is still there.
                EventBus.getDefault().post(new PostListRequestEvent(getIntent().getLongExtra(EXTRA_POST_FRAGMENT_ID, -1), pager));
            }
        } else if (feed != null && pager.getFeed() == null) {
            pager.start(posts, feed, filter, new SortType(sortType), null);
        }

        showScreen();
        String accountName = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        if (newAccountName == null || newAccountName.equals(accountName)) {
            showPages(savedInstanceState == null);
        } else {
            changeAccount();
        }
    }

    private void showScreen() {
        binding = ActivityViewPostDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyCustomTheme();
        if (!isInList()) {
            enableSwipeRightToGoBack();
        }
        setPages(binding.pageContainer);
        if (isChangeStatusBarIconColor()) {
            addOnOffsetChangedListener(binding.appbarLayout);
        }
        drawBehindSystemBars(binding.getRoot(), false, insets -> {
            setMargins(binding.toolbar, insets.left, insets.top, insets.right, IGNORE_MARGIN);
            binding.pageContainer.setPadding(insets.left, 0, insets.right, 0);
            binding.searchPanel.setContentPadding(0, 0, 0, insets.bottom);
            int margin = (int) Utils.convertDpToPixel(16, this);
            setMargins(binding.fab, IGNORE_MARGIN, IGNORE_MARGIN, margin + insets.right, margin + insets.bottom);
        });
        setSupportActionBar(binding.toolbar);
        setToolbarGoToTop(binding.toolbar);
        setTitle("");

        binding.fab.setOnClickListener(view -> scrollToTopLevelComment(true));
        binding.fab.setOnLongClickListener(view -> {
            scrollToTopLevelComment(false);
            return true;
        });
        binding.previousResult.setOnClickListener(view -> searchComment(false));
        binding.nextResult.setOnClickListener(view -> searchComment(true));
        binding.closeSearchPanel.setOnClickListener(view -> closeSearchPanel());
        if (accessToken == null) {
            binding.searchText.setImeOptions(binding.searchText.getImeOptions() | EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
    }

    private void changeAccount() {
        SwitchAccount.switchAccount(mRedditDataRoomDatabase, mRetrofit, mCurrentAccountSharedPreferences, new Handler(), newAccountName,
                account -> {
                    if (isDestroyed()) {
                        return;
                    }
                    if (account == null) {
                        Toast.makeText(this, R.string.notification_account_removed, Toast.LENGTH_SHORT).show();
                        finish();
                        return;
                    }
                    EventBus.getDefault().post(new SwitchAccountEvent(getClass().getName()));
                    Toast.makeText(this, R.string.account_switched, Toast.LENGTH_SHORT).show();
                    newAccountName = null;
                    accessToken = account.getAccessToken();
                    showPages(true);
                });
    }

    @Override
    protected void applyCustomTheme() {
        binding.getRoot().setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbarLayout, binding.collapsingToolbarLayout, binding.toolbar);
        applyFABTheme(binding.fab, mSharedPreferences.getBoolean(SharedPreferencesUtils.USE_CIRCULAR_FAB, false));
        binding.searchPanel.setBackgroundTintList(ColorStateList.valueOf(mCustomThemeWrapper.getColorPrimary()));
        int color = mCustomThemeWrapper.getToolbarPrimaryTextAndIconColor();
        binding.searchTextLayout.setBoxStrokeColor(color);
        binding.searchTextLayout.setDefaultHintTextColor(ColorStateList.valueOf(color));
        binding.searchText.setTextColor(color);
        for (ImageView button : new ImageView[]{binding.previousResult, binding.nextResult, binding.closeSearchPanel}) {
            button.setImageTintList(ColorStateList.valueOf(color));
        }
        if (typeface != null) {
            binding.searchTextLayout.setTypeface(typeface);
            binding.searchText.setTypeface(typeface);
        }
    }

    @Override
    public SharedPreferences getDefaultSharedPreferences() {
        return mSharedPreferences;
    }

    @Override
    protected CustomThemeWrapper getCustomThemeWrapper() {
        return mCustomThemeWrapper;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        feed = pager.getFeed();
        if (feed != null) {
            posts = new ArrayList<>(pager.getPosts().getValue());
            filter = pager.getFilter();
            sortType = pager.getSortType().getType();
        }
        Bridge.saveInstanceState(this, outState);
    }

    @Override
    protected void onDestroy() {
        EventBus.getDefault().unregister(this);
        super.onDestroy();
        Bridge.clear(this);
        BigImageViewer.imageLoader().cancelAll();
    }

    // Pages

    /** The page of the post, or one for each post of the list and a last one that waits for more posts. */
    private final class PageAdapter extends FragmentStateAdapter {
        /** Empty if there is no list. */
        private List<Post> posts;

        PageAdapter(List<Post> posts) {
            super(ViewPostDetailActivity.this);
            this.posts = posts;
        }

        void show(List<Post> newPosts) {
            int before = posts.size();
            posts = newPosts;
            if (newPosts.size() > before) {
                // The page that waited for them becomes the first of the new posts.
                notifyItemChanged(before);
                notifyItemRangeInserted(before + 1, newPosts.size() - before);
            }
        }

        @Override
        public int getItemCount() {
            return posts.isEmpty() ? 1 : posts.size() + 1;
        }

        @Override
        public long getItemId(int position) {
            return position < posts.size() ? posts.get(position).getId() : posts.isEmpty() ? 0 : -1 - posts.size();
        }

        @Override
        public boolean containsItem(long itemId) {
            for (Post post : posts) {
                if (post.getId() == itemId) {
                    return true;
                }
            }
            return itemId == getItemId(posts.size());
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            if (posts.isEmpty() || position < posts.size() && posts.get(position).equals(post)) {
                return ViewPostDetailFragment.newInstance(getIntent().getExtras());
            }
            return position < posts.size() ? ViewPostDetailFragment.newInstance(posts.get(position)) : new MorePostsFragment();
        }
    }

    private boolean isInList() {
        return pager.getPosts().getValue().contains(post);
    }

    private void showPages(boolean isNew) {
        PageAdapter adapter = new PageAdapter(isInList() ? pager.getPosts().getValue() : Collections.emptyList());
        pages.setAdapter(adapter);
        if (isInList()) {
            if (isNew) {
                pages.setCurrentItem(pager.getPosts().getValue().indexOf(post), false);
            }
            pager.getPosts().observe(this, adapter::show);
        }
    }

    /** The post in front. Null while the screen has not made its page, and on the page that waits for more posts. */
    @Nullable
    private ViewPostDetailFragment getPage() {
        PageAdapter adapter = (PageAdapter) pages.getAdapter();
        Fragment page = adapter == null ? null
                : getSupportFragmentManager().findFragmentByTag("f" + adapter.getItemId(pages.getCurrentItem()));
        return page instanceof ViewPostDetailFragment ? (ViewPostDetailFragment) page : null;
    }

    @Override
    protected boolean canSwipeBetweenPages() {
        return mSharedPreferences.getBoolean(SharedPreferencesUtils.SWIPE_BETWEEN_POSTS, false);
    }

    @Override
    protected void onPageSelected(int position) {
        super.onPageSelected(position);
        displaySortType();
        if (position > pager.getPosts().getValue().size() - LOAD_MORE_BEFORE_END) {
            pager.loadMore();
        }
    }

    /** The title says how the comments in front are sorted. */
    @Override
    public void displaySortType() {
        ViewPostDetailFragment page = getPage();
        setTitle(page == null || page.getSortType() == null ? "" : page.getSortType().describe(this));
    }

    @Override
    public void onLongPress() {
        ViewPostDetailFragment page = getPage();
        if (page != null) {
            page.goToTop();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                && mSharedPreferences.getBoolean(SharedPreferencesUtils.VOLUME_KEYS_NAVIGATE_COMMENTS, false) && getPage() != null) {
            scrollToTopLevelComment(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // For the pages and what they show

    public boolean isNsfwSubreddit() {
        return getIntent().getBooleanExtra(EXTRA_IS_NSFW_SUBREDDIT, false);
    }

    public void showFab() {
        binding.fab.show();
    }

    public void hideFab() {
        binding.fab.hide();
    }

    public void showSnackBar(@StringRes int message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_SHORT).show();
    }

    public void toggleSearchPanel() {
        if (binding.searchPanel.getVisibility() == View.VISIBLE) {
            closeSearchPanel();
        } else {
            binding.searchPanel.setVisibility(View.VISIBLE);
        }
    }

    private void closeSearchPanel() {
        binding.searchPanel.setVisibility(View.GONE);
        binding.searchText.setText("");
        ViewPostDetailFragment page = getPage();
        if (page != null) {
            page.resetSearchCommentIndex();
        }
    }

    private void searchComment(boolean next) {
        ViewPostDetailFragment page = getPage();
        String query = binding.searchText.getText().toString();
        if (page != null && !query.isEmpty()) {
            page.searchComment(query, next);
        }
    }

    private void scrollToTopLevelComment(boolean next) {
        ViewPostDetailFragment page = getPage();
        if (page != null) {
            page.scrollToAdjacentTopLevelComment(next);
        }
    }

    public boolean scrollToComment(int commentId) {
        ViewPostDetailFragment page = getPage();
        return page != null && page.scrollToComment(commentId);
    }

    public void deleteComment(int commentId, int position) {
        ViewPostDetailFragment page = getPage();
        if (page != null) {
            page.deleteComment(commentId, position);
        }
    }

    public void saveComment(@NonNull Comment comment, int position) {
        boolean save = !comment.isSaved();
        comment.setSaved(save);
        SaveThing.SaveThingListener listener = new SaveThing.SaveThingListener() {
            @Override
            public void success() {
                onSaved(save, save ? R.string.comment_saved_success : R.string.comment_unsaved_success);
            }

            @Override
            public void failed() {
                onSaved(!save, save ? R.string.comment_saved_failed : R.string.comment_unsaved_failed);
            }

            private void onSaved(boolean isSaved, @StringRes int message) {
                ViewPostDetailFragment page = isDestroyed() ? null : getPage();
                if (page != null) {
                    page.saveComment(position, isSaved);
                }
                Toast.makeText(ViewPostDetailActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        };
        if (save) {
            new SaveComment().saveThing(mRetrofit.getRetrofit(), accessToken, comment.getId(), listener);
        } else {
            new SaveComment().unsaveThing(mRetrofit.getRetrofit(), accessToken, comment.getId(), listener);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        ViewPostDetailFragment page = getPage();
        if (page == null || data == null || resultCode != RESULT_OK) {
            return;
        }
        if (requestCode == EDIT_COMMENT_REQUEST_CODE) {
            page.editComment(data.getStringExtra(EditCommentActivity.EXTRA_EDITED_COMMENT_CONTENT),
                    data.getIntExtra(EditCommentActivity.EXTRA_EDITED_COMMENT_POSITION, 0));
        } else if (requestCode == CommentActivity.WRITE_COMMENT_REQUEST_CODE) {
            page.onActivityResult(requestCode, resultCode, data);
        }
    }

    @Subscribe
    public void onAccountSwitchEvent(SwitchAccountEvent event) {
        if (!getClass().getName().equals(event.excludeActivityClassName)) {
            finish();
        }
    }
}
