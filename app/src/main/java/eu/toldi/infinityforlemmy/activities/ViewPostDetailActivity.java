package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.inputmethod.EditorInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.evernote.android.state.State;
import com.livefront.bridge.Bridge;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.text.NumberFormat;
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
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.account.AccountGate;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ActivityViewPostDetailBinding;
import eu.toldi.infinityforlemmy.events.PostListRequestEvent;
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent;
import eu.toldi.infinityforlemmy.filter.PostFilter;
import eu.toldi.infinityforlemmy.fragments.MorePostsFragment;
import eu.toldi.infinityforlemmy.fragments.PostPageFragment;
import eu.toldi.infinityforlemmy.inbox.InboxKind;
import eu.toldi.infinityforlemmy.post.FeedLoaders;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.post.PostPagerViewModel;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;

/** A post with its comments. If the user wants it, a swipe leads to the next post of the list that it was opened from. */
public class ViewPostDetailActivity extends BaseActivity implements ActivityToolbarInterface {

    public static final String EXTRA_POST_DATA = "EPD";
    /** The id of the post, if {@link #EXTRA_POST_DATA} is missing. */
    public static final String EXTRA_POST_ID = "EPI";
    /** The comment to show with everything below it, instead of the whole discussion. */
    public static final String EXTRA_SINGLE_COMMENT_ID = "ESCI";
    /** What in the inbox has led here, and counts as read then: the name of its {@link InboxKind}. */
    public static final String EXTRA_NOTICE_KIND = "notice_kind";
    /** Its id, see {@link #EXTRA_NOTICE_KIND}. */
    public static final String EXTRA_NOTICE_ID = "notice_id";
    /** The number of the list that the post was opened from. */
    public static final String EXTRA_POST_FRAGMENT_ID = "EPFI";

    /** With so few posts left, the next ones are loaded. */
    private static final int LOAD_MORE_BEFORE_END = 5;

    public static Intent intent(Context context, Post post) {
        return new Intent(context, ViewPostDetailActivity.class).putExtra(EXTRA_POST_DATA, post);
    }

    /** Shows a comment with everything below it, and the post that it belongs to. */
    public static Intent intent(Context context, Comment comment) {
        return intent(context, comment.getPostId(), comment.getId());
    }

    /** Shows a post that has to be loaded first. @param commentId the comment to show, or 0 for the whole discussion */
    public static Intent intent(Context context, int postId, int commentId) {
        return new Intent(context, ViewPostDetailActivity.class).putExtra(EXTRA_POST_ID, postId).putExtra(EXTRA_SINGLE_COMMENT_ID, commentId);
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
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    FeedLoaders feedLoaders;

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
    private final OnBackPressedCallback closeSearchOnBack = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            closeSearchPanel();
        }
    };
    /** The post that the user opened; null if it has to be loaded first. */
    @Nullable
    private Post post;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        Bridge.restoreInstanceState(this, savedInstanceState);
        EventBus.getDefault().register(this);

        post = getIntent().getParcelableExtra(EXTRA_POST_DATA);
        pager = PostPagerViewModel.of(this, feedLoaders);
        if (savedInstanceState == null) {
            if (canSwipeBetweenPages()) {
                // The list answers right away, if it is still there.
                EventBus.getDefault().post(new PostListRequestEvent(getIntent().getLongExtra(EXTRA_POST_FRAGMENT_ID, -1), pager));
            }
        } else if (feed != null && pager.getFeed() == null) {
            pager.start(posts, feed, filter, new SortType(sortType), null);
        }

        showScreen();
        AccountGate.of(this).pass(this, () -> showPages(savedInstanceState == null));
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

        binding.fab.setOnClickListener(view -> goToNextThread(true));
        binding.fab.setOnLongClickListener(view -> {
            goToNextThread(false);
            return true;
        });
        binding.previousResult.setOnClickListener(view -> searchComment(false));
        binding.nextResult.setOnClickListener(view -> searchComment(true));
        binding.closeSearchPanel.setOnClickListener(view -> closeSearchPanel());
        binding.searchText.setOnEditorActionListener((view, action, event) -> {
            // A real key calls this when it goes down, and again when it goes up.
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) {
                searchComment(true);
            }
            return true;
        });
        getOnBackPressedDispatcher().addCallback(this, closeSearchOnBack);
        if (mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null) == null) {
            binding.searchText.setImeOptions(binding.searchText.getImeOptions() | EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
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
                return PostPageFragment.newInstance(getIntent().getExtras());
            }
            return position < posts.size() ? PostPageFragment.newInstance(posts.get(position)) : new MorePostsFragment();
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
    private PostPageFragment getPage() {
        PageAdapter adapter = (PageAdapter) pages.getAdapter();
        Fragment page = adapter == null ? null
                : getSupportFragmentManager().findFragmentByTag("f" + adapter.getItemId(pages.getCurrentItem()));
        return page instanceof PostPageFragment ? (PostPageFragment) page : null;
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

    /** The title says how many comments are in front, and how they are sorted. */
    @Override
    public void displaySortType() {
        PostPageFragment page = getPage();
        Integer count = page == null ? null : page.getCommentCount();
        setTitle(count == null ? "" : getResources().getQuantityString(R.plurals.n_comments, count, NumberFormat.getInstance().format(count)));
        getSupportActionBar().setSubtitle(count == null || page.getSortType() == null ? null : page.getSortType().describe(this));
    }

    @Override
    public void onLongPress() {
        PostPageFragment page = getPage();
        if (page != null) {
            page.goToTop();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                && mSharedPreferences.getBoolean(SharedPreferencesUtils.VOLUME_KEYS_NAVIGATE_COMMENTS, false) && getPage() != null) {
            goToNextThread(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN);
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

    public void showFab() {
        binding.fab.show();
    }

    public void hideFab() {
        binding.fab.hide();
    }

    public void toggleSearchPanel() {
        if (binding.searchPanel.getVisibility() == View.VISIBLE) {
            closeSearchPanel();
        } else {
            binding.searchPanel.setVisibility(View.VISIBLE);
            closeSearchOnBack.setEnabled(true);
            binding.searchText.requestFocus();
            Utils.showKeyboard(this, new Handler(Looper.getMainLooper()), binding.searchText);
        }
    }

    private void closeSearchPanel() {
        Utils.hideKeyboard(this);
        closeSearchOnBack.setEnabled(false);
        binding.searchPanel.setVisibility(View.GONE);
        binding.searchText.setText("");
        PostPageFragment page = getPage();
        if (page != null) {
            page.endSearch();
        }
    }

    private void searchComment(boolean next) {
        PostPageFragment page = getPage();
        String query = binding.searchText.getText().toString();
        if (page != null && !query.isEmpty()) {
            // The keyboard would cover a part of the comments, and the toolbar moves the end of the list behind the search.
            Utils.hideKeyboard(this);
            binding.appbarLayout.setExpanded(false);
            page.search(query, next);
        }
    }

    private void goToNextThread(boolean isForward) {
        PostPageFragment page = getPage();
        if (page != null) {
            page.goToNextThread(isForward);
        }
    }

    @Subscribe
    public void onAccountSwitchEvent(SwitchAccountEvent event) {
        if (event.source != AccountGate.of(this)) {
            finish();
        }
    }
}
