package eu.toldi.infinityforlemmy.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.paging.CombinedLoadStates;
import androidx.paging.LoadState;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.bumptech.glide.Glide;
import com.google.android.material.snackbar.Snackbar;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.util.Random;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.SortTypeSelectionCallback;
import eu.toldi.infinityforlemmy.account.AccountSync;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.CommunityBrowserActivity;
import eu.toldi.infinityforlemmy.activities.FeedActivity;
import eu.toldi.infinityforlemmy.activities.FilteredPostsActivity;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.adapters.Paging3LoadingStateAdapter;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.bottomsheetfragments.FeedActionsBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.PostLayoutBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.PostMenuBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.SortTypeBottomSheetFragment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LazyMode;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.customviews.SwipeAction;
import eu.toldi.infinityforlemmy.customviews.SwipeActions;
import eu.toldi.infinityforlemmy.databinding.FragmentPostBinding;
import eu.toldi.infinityforlemmy.events.BlockChangedEvent;
import eu.toldi.infinityforlemmy.events.ChangeNSFWEvent;
import eu.toldi.infinityforlemmy.events.ChangeNetworkStatusEvent;
import eu.toldi.infinityforlemmy.events.FiltersChangedEvent;
import eu.toldi.infinityforlemmy.filter.PostFilter;
import eu.toldi.infinityforlemmy.events.PostChangedEvent;
import eu.toldi.infinityforlemmy.events.PostListRequestEvent;
import eu.toldi.infinityforlemmy.navigation.NavigationSettings;
import eu.toldi.infinityforlemmy.media.MediaLookup;
import eu.toldi.infinityforlemmy.media.VideoPlayers;
import eu.toldi.infinityforlemmy.post.FeedLoaders;
import eu.toldi.infinityforlemmy.post.FilteredOut;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.post.PostActions;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.post.PostSettings;
import eu.toldi.infinityforlemmy.post.PostViewModel;
import eu.toldi.infinityforlemmy.post.row.Autoplay;
import eu.toldi.infinityforlemmy.post.row.PostListAdapter;
import eu.toldi.infinityforlemmy.post.row.PostRow;
import eu.toldi.infinityforlemmy.post.row.PostRows;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import kotlin.Unit;

/** The posts of a feed. */
public class PostFragment extends Fragment
        implements ListPage, SortTypeSelectionCallback, PostLayoutBottomSheetFragment.Listener, PostMenuBottomSheetFragment.Host {

    private static final String EXTRA_FEED = "EFE";
    private static final String EXTRA_FILTER = "EFI";

    private static final String ID_STATE = "IS";
    private static final String SORT_TYPE_STATE = "STS";
    private static final String FILTER_STATE = "FS";
    private static final String LAZY_MODE_STATE = "LMS";
    private static final String COLUMNS_STATE = "CS";
    private static final String POSITION_STATE = "PS";

    @Inject
    @Named("default")
    SharedPreferences settings;
    @Inject
    @Named("current_account")
    SharedPreferences currentAccount;
    @Inject
    @Named("sort_type")
    SharedPreferences sortTypes;
    @Inject
    @Named("post_layout")
    SharedPreferences layouts;
    @Inject
    @Named("nsfw_and_spoiler")
    SharedPreferences nsfwSettings;
    @Inject
    @Named("post_history")
    SharedPreferences history;
    @Inject
    AccountSync accountSync;
    @Inject
    FeedLoaders loaders;
    @Inject
    MediaLookup videos;
    @Inject
    CustomThemeWrapper theme;
    @Inject
    VideoPlayers players;

    private BaseActivity activity;
    @Nullable
    private String account;
    @Nullable
    private String accessToken;
    private PostFeed feed;
    /** Tells the post screen which list it was opened from. */
    private long id;
    private PostViewModel model;
    private PostActions actions;

    // There as long as there is a view.
    @Nullable
    private FragmentPostBinding binding;
    private RecyclerView list;
    private PostRows rows;
    private PostListAdapter adapter;
    /** The posts and the row below them that shows whether more are loading. */
    private RecyclerView.Adapter<?> listAdapter;
    private PostSettings listSettings;
    private int columns;
    /** The space on both sides of a column, 0 while there is only one. */
    private int columnMargin;
    private SwipeActions swipeActions;
    private LazyMode lazyMode;
    @Nullable
    private MenuItem lazyModeItem;
    @Nullable
    private CombinedLoadStates loadStates;
    private boolean goToTopWhenLoaded;
    /** Whether the user went to find communities to follow, so that there may be posts when they come back. */
    private boolean looksForCommunities;
    /** Where to scroll as soon as there are posts, because the list itself only finds its place with the same columns. */
    private int positionToRestore = RecyclerView.NO_POSITION;

    public static PostFragment newInstance(PostFeed feed) {
        return newInstance(feed, null);
    }

    /** @param filter applies besides the filters that the user saved for this feed */
    public static PostFragment newInstance(PostFeed feed, @Nullable PostFilter filter) {
        Bundle arguments = new Bundle();
        arguments.putParcelable(EXTRA_FEED, feed);
        arguments.putSerializable(EXTRA_FILTER, filter);
        PostFragment fragment = new PostFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        activity = (BaseActivity) context;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ((Infinity) activity.getApplication()).getAppComponent().inject(this);
        setHasOptionsMenu(true);
        account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);

        feed = requireArguments().getParcelable(EXTRA_FEED);
        SortType sortType = feed.readSortType(sortTypes, settings, accountSync.getDefaultSortType(account));
        PostFilter filter = (PostFilter) requireArguments().getSerializable(EXTRA_FILTER);
        if (savedInstanceState == null) {
            id = new Random().nextLong();
        } else {
            id = savedInstanceState.getLong(ID_STATE);
            sortType = new SortType(SortType.Type.read(savedInstanceState.getString(SORT_TYPE_STATE), sortType.getType()));
            filter = (PostFilter) savedInstanceState.getSerializable(FILTER_STATE);
        }
        model = PostViewModel.of(this, loaders, feed, sortType, filter);
        actions = new PostActions(activity, () -> binding == null ? null : binding.getRoot());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentPostBinding.inflate(inflater, container, false);
        list = binding.recyclerViewPostFragment;
        lazyMode = new LazyMode(list, activity.getWindow());
        if (savedInstanceState != null && savedInstanceState.getBoolean(LAZY_MODE_STATE)) {
            lazyMode.start(readLazyModeInterval());
        }

        listSettings = readListSettings();
        Autoplay autoplay = new Autoplay(list, getViewLifecycleOwner(), players);
        rows = new PostRows(activity, Glide.with(this), actions, autoplay, videos,
                feed.kind == PostFeed.Kind.COMMUNITY ? PostRows.Place.COMMUNITY : PostRows.Place.FEED,
                !(activity instanceof FilteredPostsActivity), listSettings, new RowListener());
        adapter = new PostListAdapter(rows);
        autoplay.setPosts(adapter);
        adapter.addLoadStateListener(states -> {
            showLoadStates(states);
            return Unit.INSTANCE;
        });
        listAdapter = adapter.withLoadStateFooter(new Paging3LoadingStateAdapter(activity, theme, view -> adapter.retry()));

        columns = 0;
        arrangeInColumns(listSettings.getColumns());
        list.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect margins, @NonNull View view, @NonNull RecyclerView parent,
                                       @NonNull RecyclerView.State state) {
                // The same on both sides, because a post keeps its margins when it moves to another column.
                margins.set(columnMargin, 0, columnMargin, 0);
            }
        });
        if (savedInstanceState != null && savedInstanceState.getInt(COLUMNS_STATE) != columns) {
            positionToRestore = savedInstanceState.getInt(POSITION_STATE, RecyclerView.NO_POSITION);
        }
        list.setAdapter(listAdapter);
        swipeActions = new SwipeActions(list, settings, theme, true, new SwipeActions.Target() {
            @Override
            public boolean canSwipe(@NonNull RecyclerView.ViewHolder holder) {
                return holder instanceof PostRow && ((PostRow) holder).canSwipe();
            }

            @Override
            public void run(@NonNull RecyclerView.ViewHolder holder, @NonNull SwipeAction action) {
                ((PostRow) holder).runSwipeAction(action);
            }
        });
        binding.swipeRefreshLayoutPostFragment.setOnRefreshListener(this::refresh);
        if (activity.isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
                list.setPadding(columnMargin, 0, columnMargin,
                        Utils.getInsets(insets, false, activity.isForcedImmersiveInterface()).bottom);
                return WindowInsetsCompat.CONSUMED;
            });
        }
        if (activity instanceof RecyclerViewContentScrollingInterface) {
            list.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    if (dy > 0) {
                        ((RecyclerViewContentScrollingInterface) activity).contentScrollDown();
                    } else if (dy < 0) {
                        ((RecyclerViewContentScrollingInterface) activity).contentScrollUp();
                    }
                }
            });
        }
        applyTheme();

        model.getPosts().observe(getViewLifecycleOwner(),
                posts -> adapter.submitData(getViewLifecycleOwner().getLifecycle(), posts));
        EventBus.getDefault().register(this);
        showSortTypeInToolbar();
        return binding.getRoot();
    }

    private void showSortTypeInToolbar() {
        if (activity instanceof ActivityToolbarInterface) {
            ((ActivityToolbarInterface) activity).displaySortType();
        }
    }

    private void applyTheme() {
        binding.swipeRefreshLayoutPostFragment.setProgressBackgroundColorSchemeColor(theme.getCircularProgressBarBackground());
        binding.swipeRefreshLayoutPostFragment.setColorSchemeColors(theme.getColorAccent());
        binding.fetchPostInfoTextViewPostFragment.setTextColor(theme.getSecondaryTextColor());
        if (activity.typeface != null) {
            binding.fetchPostInfoTextViewPostFragment.setTypeface(activity.typeface);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        // The user may come back from the settings.
        updateSettings();
    }

    @Override
    public void onResume() {
        super.onResume();
        rows.onResume();
        lazyMode.resume();
        if (looksForCommunities) {
            looksForCommunities = false;
            refresh();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        lazyMode.pause();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(ID_STATE, id);
        outState.putString(SORT_TYPE_STATE, model.getSortType().getType().value);
        outState.putSerializable(FILTER_STATE, model.getFilter());
        if (binding != null) {
            outState.putBoolean(LAZY_MODE_STATE, lazyMode.isOn());
            outState.putInt(COLUMNS_STATE, columns);
            outState.putInt(POSITION_STATE, LazyMode.firstVisiblePosition(list));
        }
    }

    @Override
    public void onDestroyView() {
        EventBus.getDefault().unregister(this);
        binding = null;
        lazyModeItem = null;
        loadStates = null;
        super.onDestroyView();
    }

    // How the list looks

    private PostSettings readListSettings() {
        PostSettings read = PostSettings.forList(activity, feed, account, settings, layouts, nsfwSettings, history, currentAccount);
        // The list does not wait for videos while it moves on by itself.
        return lazyMode.isOn() ? read.withoutAutoplay() : read;
    }

    private void updateSettings() {
        binding.swipeRefreshLayoutPostFragment.setEnabled(settings.getBoolean(SharedPreferencesUtils.PULL_TO_REFRESH, true));
        PostSettings newSettings = readListSettings();
        if (!newSettings.equals(listSettings)) {
            listSettings = newSettings;
            rows.setSettings(newSettings);
            makeRowsAgain();
        }
        swipeActions.applySettings(columns == 1);
    }

    private void makeRowsAgain() {
        int position = LazyMode.firstVisiblePosition(list);
        Parcelable place = list.getLayoutManager().onSaveInstanceState();
        int oldColumns = columns;
        list.setAdapter(null);
        arrangeInColumns(listSettings.getColumns());
        list.setAdapter(listAdapter);
        if (columns == oldColumns) {
            list.getLayoutManager().onRestoreInstanceState(place);
        } else if (position != RecyclerView.NO_POSITION) {
            list.scrollToPosition(position);
        }
    }

    private void arrangeInColumns(int count) {
        if (count == columns) {
            return;
        }
        columns = count;
        columnMargin = count == 1 ? 0 : getResources().getDimensionPixelSize(R.dimen.post_column_margin);
        // As much space at the edges as between two columns.
        list.setPadding(columnMargin, 0, columnMargin, list.getPaddingBottom());
        list.setLayoutManager(count == 1 ? new LinearLayoutManagerBugFixed(activity)
                : new StaggeredGridLayoutManager(count, StaggeredGridLayoutManager.VERTICAL));
    }

    public void choosePostLayout() {
        if (listSettings != null) {
            PostLayoutBottomSheetFragment.show(this, listSettings.getLayout());
        }
    }

    @Override
    public void postLayoutSelected(int layout) {
        layouts.edit().putInt(feed.layoutKey(), layout).apply();
        if (binding != null) {
            updateSettings();
        }
    }

    // What the list shows

    private void showLoadStates(CombinedLoadStates states) {
        if (binding == null) {
            return;
        }
        LoadState refresh = states.getRefresh();
        boolean isNews = loadStates == null || !refresh.equals(loadStates.getRefresh());
        loadStates = states;
        boolean isEmpty = adapter.getItemCount() == 0;
        binding.swipeRefreshLayoutPostFragment.setRefreshing(refresh instanceof LoadState.Loading);
        if (refresh instanceof LoadState.Error) {
            LoadFailure failure = (LoadFailure) ((LoadState.Error) refresh).getError();
            boolean isFilteredOut = failure instanceof FilteredOut;
            if (isEmpty) {
                showInfo(failure.describe(activity) + "\n"
                        + getString(isFilteredOut ? R.string.load_posts_after_filtered : R.string.load_posts_error), view -> adapter.retry());
            } else {
                hideInfo();
                if (isNews) {
                    Snackbar.make(binding.getRoot(), failure.describe(activity), Snackbar.LENGTH_LONG)
                            .setAction(isFilteredOut ? R.string.load_posts_after_filtered : R.string.retry, view -> adapter.retry()).show();
                }
            }
        } else if (refresh instanceof LoadState.NotLoading) {
            if (isEmpty && states.getAppend().getEndOfPaginationReached()) {
                stopLazyMode();
                showInfo(getEmptyText(), isWithoutCommunities() && feed.kind == PostFeed.Kind.HOME ? view -> {
                    looksForCommunities = true;
                    startActivity(new Intent(activity, CommunityBrowserActivity.class));
                } : null);
            } else {
                hideInfo();
            }
            if (goToTopWhenLoaded && isNews) {
                goToTopWhenLoaded = false;
                goBackToTop();
            } else if (positionToRestore != RecyclerView.NO_POSITION && !isEmpty) {
                list.scrollToPosition(positionToRestore);
            }
            positionToRestore = RecyclerView.NO_POSITION;
        } else {
            hideInfo();
        }
    }

    private boolean isWithoutCommunities() {
        return model.getLoader() != null && model.getLoader().isWithoutCommunities();
    }

    private String getEmptyText() {
        if (isWithoutCommunities()) {
            return getString(feed.kind == PostFeed.Kind.GROUP ? R.string.anonymous_multireddit_no_community : R.string.no_followed_communities);
        }
        boolean isNsfwCommunity = activity instanceof FeedActivity && ((FeedActivity) activity).isNsfwCommunity();
        return getString(isNsfwCommunity && !SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, account)
                ? R.string.nsfw_community_hidden : R.string.no_posts);
    }

    private void showInfo(String text, @Nullable View.OnClickListener listener) {
        binding.fetchPostInfoTextViewPostFragment.setText(text);
        binding.fetchPostInfoLinearLayoutPostFragment.setOnClickListener(listener);
        // Without anything to tap, the list below can still be pulled down.
        binding.fetchPostInfoLinearLayoutPostFragment.setClickable(listener != null);
        binding.fetchPostInfoLinearLayoutPostFragment.setVisibility(View.VISIBLE);
    }

    private void hideInfo() {
        binding.fetchPostInfoLinearLayoutPostFragment.setVisibility(View.GONE);
    }

    /** To be called by the activity when it learns something about the community that explains an empty list. */
    public void updateInfo() {
        if (loadStates != null) {
            showLoadStates(loadStates);
        }
    }

    @Override
    public void refresh() {
        if (binding != null) {
            stopLazyMode();
            goToTopWhenLoaded = true;
            adapter.refresh();
        }
    }

    @Nullable
    @Override
    public SortType getSortType() {
        return model == null || !feed.isSortable() ? null : model.getSortType();
    }

    @Override
    public void chooseSortType() {
        if (model == null || !feed.isSortable()) {
            return;
        }
        SortTypeBottomSheetFragment.Choice choice = SortTypeBottomSheetFragment.Choice.FEED;
        if (feed.kind == PostFeed.Kind.PERSON) {
            choice = SortTypeBottomSheetFragment.Choice.PERSON;
        } else if (feed.kind == PostFeed.Kind.GROUP || accessToken == null && feed.isHome(PostFeed.SUBSCRIBED)) {
            choice = SortTypeBottomSheetFragment.Choice.MIXED_FEED;
        }
        SortTypeBottomSheetFragment.show(this, choice, model.getSortType().getType());
    }

    @Override
    public void sortTypeSelected(SortType sortType) {
        if (binding == null) {
            return;
        }
        if (settings.getBoolean(SharedPreferencesUtils.SAVE_SORT_TYPE, true)) {
            feed.saveSortType(sortTypes, sortType);
        }
        stopLazyMode();
        goToTopWhenLoaded = true;
        model.changeSortType(sortType);
        showSortTypeInToolbar();
    }

    public void filterPosts() {
        startActivity(FilteredPostsActivity.intent(activity, feed, null));
    }

    @Nullable
    public PostFilter getPostFilter() {
        return model == null ? null : model.getFilter();
    }

    /** Can also be called before the list is on the screen, for example when the screen was made again behind the form. */
    public void changePostFilter(PostFilter filter) {
        if (binding != null) {
            stopLazyMode();
        }
        goToTopWhenLoaded = true;
        model.changeFilter(filter);
    }

    public void hideReadPosts() {
        if (model != null) {
            model.leaveOutReadPosts();
        }
    }

    /** Whether this list shows posts that the user has hidden, or those that the user has not hidden. */
    private boolean belongsHere(boolean hidden) {
        return feed.isList(PostFeed.HIDDEN) ? hidden : !hidden || feed.kind == PostFeed.Kind.PERSON;
    }

    @Subscribe
    public void onPostChanged(PostChangedEvent event) {
        adapter.show(event.post);
        model.setLeftOut(event.post.getId(), !belongsHere(event.post.isHidden()));
    }

    @Subscribe
    public void onBlockChanged(BlockChangedEvent event) {
        if (event.isBlocked) {
            model.leaveOutBlocked(event.block);
        }
    }

    @Subscribe
    public void onFiltersChanged(FiltersChangedEvent event) {
        if (event.saved == null || event.saved instanceof PostFilter) {
            model.renewFilters((PostFilter) event.saved);
        }
    }

    @Subscribe
    public void onChangeNSFWEvent(ChangeNSFWEvent event) {
        adapter.refresh();
    }

    @Subscribe
    public void onChangeNetworkStatusEvent(ChangeNetworkStatusEvent event) {
        updateSettings();
    }

    @Subscribe
    public void onPostListRequested(PostListRequestEvent event) {
        if (event.listId == id && model.getLoader() != null) {
            event.receiver.start(adapter.snapshot().getItems(), feed, model.getFilter(), model.getSortType(), model.getLoader());
        }
    }

    // Moving through the list

    @Override
    public void goBackToTop() {
        if (binding == null) {
            return;
        }
        scrollToTopOf(0);
        lazyMode.startOver();
    }

    private void scrollToTopOf(int position) {
        RecyclerView.LayoutManager layoutManager = list.getLayoutManager();
        if (layoutManager instanceof LinearLayoutManager) {
            ((LinearLayoutManager) layoutManager).scrollToPositionWithOffset(position, 0);
        } else {
            ((StaggeredGridLayoutManager) layoutManager).scrollToPositionWithOffset(position, 0);
        }
    }

    @Override
    public boolean handleKeyDown(int keyCode) {
        boolean isUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP;
        if (binding == null || columns != 1 || !isUp && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN
                || !settings.getBoolean(SharedPreferencesUtils.VOLUME_KEYS_NAVIGATE_POSTS, false)) {
            return false;
        }
        int position = LazyMode.firstVisiblePosition(list);
        if (position != RecyclerView.NO_POSITION) {
            Post passed = isUp || position >= adapter.getItemCount() ? null : adapter.peek(position);
            scrollToTopOf(Math.max(0, isUp ? position - 1 : position + 1));
            if (passed != null && listSettings.getMarkAsReadOnScroll()) {
                actions.markAsRead(passed);
            }
        }
        return true;
    }

    private float readLazyModeInterval() {
        return Float.parseFloat(settings.getString(SharedPreferencesUtils.LAZY_MODE_INTERVAL_KEY, "2.5"));
    }

    private void startLazyMode() {
        if (adapter.getItemCount() == 0) {
            Toast.makeText(activity, R.string.no_posts_no_lazy_mode, Toast.LENGTH_SHORT).show();
            return;
        }
        float seconds = readLazyModeInterval();
        lazyMode.start(seconds);
        updateSettings();
        showLazyModeItem();
        Toast.makeText(activity, getString(R.string.lazy_mode_start, seconds), Toast.LENGTH_SHORT).show();
    }

    private void stopLazyMode() {
        if (lazyMode.isOn()) {
            lazyMode.stop();
            updateSettings();
            showLazyModeItem();
            Toast.makeText(activity, R.string.lazy_mode_stop, Toast.LENGTH_SHORT).show();
        }
    }

    // Menu

    private void showLazyModeItem() {
        if (lazyModeItem != null) {
            Utils.setTitleWithCustomFontToMenuItem(activity.typeface, lazyModeItem,
                    getString(lazyMode.isOn() ? R.string.action_stop_lazy_mode : R.string.action_start_lazy_mode));
        }
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        if (binding == null) {
            return;
        }
        inflater.inflate(R.menu.post_fragment, menu);
        for (int i = 0; i < menu.size(); i++) {
            Utils.setTitleWithCustomFontToMenuItem(activity.typeface, menu.getItem(i), null);
        }
        lazyModeItem = menu.findItem(R.id.action_lazy_mode_post_fragment);
        showLazyModeItem();
        menu.findItem(R.id.action_only_in_titles_post_fragment).setVisible(feed.kind == PostFeed.Kind.SEARCH)
                .setChecked(settings.getBoolean(SharedPreferencesUtils.SEARCH_ONLY_IN_TITLES, false));
        boolean isFiltered = activity instanceof FilteredPostsActivity;
        menu.findItem(R.id.action_filter_posts_post_fragment).setVisible(!isFiltered);
        menu.findItem(R.id.action_more_options_post_fragment).setVisible(!isFiltered);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.action_lazy_mode_post_fragment) {
            if (lazyMode.isOn()) {
                stopLazyMode();
            } else {
                startLazyMode();
            }
            return true;
        } else if (itemId == R.id.action_only_in_titles_post_fragment) {
            item.setChecked(!item.isChecked());
            settings.edit().putBoolean(SharedPreferencesUtils.SEARCH_ONLY_IN_TITLES, item.isChecked()).apply();
            changePostFilter(model.getFilter());
            return true;
        } else if (itemId == R.id.action_filter_posts_post_fragment) {
            filterPosts();
            return true;
        } else if (itemId == R.id.action_more_options_post_fragment) {
            FeedActionsBottomSheetFragment.show(activity, NavigationSettings.menu(accessToken != null));
            return true;
        }
        return false;
    }

    // What the rows ask for

    @NonNull
    @Override
    public PostActions getPostActions() {
        return actions;
    }

    private final class RowListener implements PostRows.Listener {
        @Override
        public void openPost(@NonNull Post post) {
            rows.open(ViewPostDetailActivity.intent(activity, post).putExtra(ViewPostDetailActivity.EXTRA_POST_FRAGMENT_ID, id));
        }

        @Override
        public void openComments(@NonNull Post post) {
            actions.markAsRead(post);
            openPost(post);
        }

        @Override
        public void openMenu(@NonNull Post post) {
            PostMenuBottomSheetFragment.show(PostFragment.this, post);
        }

        @Override
        public void showOnly(int type) {
            PostFilter filter = PostFilter.copyOf(model.getFilter());
            filter.allowOnlyType(type);
            startActivity(FilteredPostsActivity.intent(activity, feed, filter));
        }

        @Override
        public void showOnlyNsfw() {
            PostFilter filter = PostFilter.copyOf(model.getFilter());
            filter.onlyNsfw = true;
            startActivity(FilteredPostsActivity.intent(activity, feed, filter));
        }
    }
}
