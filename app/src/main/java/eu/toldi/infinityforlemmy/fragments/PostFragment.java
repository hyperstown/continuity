package eu.toldi.infinityforlemmy.fragments;

import android.content.Context;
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
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.google.android.material.snackbar.Snackbar;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.util.List;
import java.util.Random;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;

import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.SortTypeSelectionCallback;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.FeedActivity;
import eu.toldi.infinityforlemmy.activities.FilteredPostsActivity;
import eu.toldi.infinityforlemmy.adapters.Paging3LoadingStateAdapter;
import eu.toldi.infinityforlemmy.adapters.PostRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.apis.StreamableAPI;
import eu.toldi.infinityforlemmy.bottomsheetfragments.FeedActionsBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.PostLayoutBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.SortTypeBottomSheetFragment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.CustomToroContainer;
import eu.toldi.infinityforlemmy.customviews.LazyMode;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.customviews.SwipeActions;
import eu.toldi.infinityforlemmy.databinding.FragmentPostBinding;
import eu.toldi.infinityforlemmy.events.ChangeNSFWEvent;
import eu.toldi.infinityforlemmy.events.ChangeNetworkStatusEvent;
import eu.toldi.infinityforlemmy.events.PostListRequestEvent;
import eu.toldi.infinityforlemmy.events.PostUpdateEventToPostList;
import eu.toldi.infinityforlemmy.events.PostVisibilityChangedEvent;
import eu.toldi.infinityforlemmy.navigation.NavigationSettings;
import eu.toldi.infinityforlemmy.post.FeedLoaders;
import eu.toldi.infinityforlemmy.post.FilteredOut;
import eu.toldi.infinityforlemmy.post.HidePost;
import eu.toldi.infinityforlemmy.post.MarkPostAsRead;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.post.PostListSettings;
import eu.toldi.infinityforlemmy.post.PostViewModel;
import eu.toldi.infinityforlemmy.postfilter.PostFilter;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import eu.toldi.infinityforlemmy.videoautoplay.ExoCreator;
import eu.toldi.infinityforlemmy.videoautoplay.VideoMuteState;
import eu.toldi.infinityforlemmy.videoautoplay.media.PlaybackInfo;
import eu.toldi.infinityforlemmy.videoautoplay.media.VolumeInfo;
import kotlin.Unit;
import retrofit2.Retrofit;

/** The posts of a feed. */
public class PostFragment extends Fragment
        implements ListPage, SortTypeSelectionCallback, PostLayoutBottomSheetFragment.Listener {

    public interface LoadIconListener {
        void loadIconSuccess(String name, @Nullable String iconUrl);
    }

    private static final String EXTRA_FEED = "EFE";
    private static final String EXTRA_FILTER = "EFI";

    private static final String ID_STATE = "IS";
    private static final String SORT_TYPE_STATE = "STS";
    private static final String FILTER_STATE = "FS";
    private static final String LAZY_MODE_STATE = "LMS";
    private static final String COLUMNS_STATE = "CS";
    private static final String POSITION_STATE = "PS";

    @Inject
    @Named("no_oauth")
    RetrofitHolder retrofit;
    @Inject
    @Named("redgifs")
    Retrofit redgifsRetrofit;
    @Inject
    Provider<StreamableAPI> streamableApiProvider;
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
    FeedLoaders loaders;
    @Inject
    MarkPostAsRead markPostAsRead;
    @Inject
    CustomThemeWrapper theme;
    @Inject
    ExoCreator exoCreator;
    @Inject
    Executor executor;

    private BaseActivity activity;
    @Nullable
    private String account;
    @Nullable
    private String accessToken;
    private PostFeed feed;
    /** Tells the post screen which list it was opened from. */
    private long id;
    private PostViewModel model;

    // There as long as there is a view.
    @Nullable
    private FragmentPostBinding binding;
    private CustomToroContainer list;
    private PostRecyclerViewAdapter adapter;
    /** The posts and the row below them that shows whether more are loading. */
    private RecyclerView.Adapter<?> listAdapter;
    private PostListSettings listSettings;
    private int columns;
    @Nullable
    private RecyclerView.ItemDecoration columnMargins;
    private SwipeActions swipeActions;
    private LazyMode lazyMode;
    @Nullable
    private MenuItem lazyModeItem;
    @Nullable
    private CombinedLoadStates loadStates;
    private boolean goToTopWhenLoaded;
    /** Where to scroll as soon as there are posts, because the list itself only finds its place with the same columns. */
    private int positionToRestore = RecyclerView.NO_POSITION;

    public static PostFragment newInstance(PostFeed feed) {
        return newInstance(feed, null);
    }

    /** @param filter applies besides the filters that the user saved for this feed */
    public static PostFragment newInstance(PostFeed feed, @Nullable PostFilter filter) {
        Bundle arguments = new Bundle();
        arguments.putParcelable(EXTRA_FEED, feed);
        arguments.putParcelable(EXTRA_FILTER, filter);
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
        SortType sortType = feed.readSortType(sortTypes, settings);
        PostFilter filter = requireArguments().getParcelable(EXTRA_FILTER);
        if (savedInstanceState == null) {
            id = new Random().nextLong();
        } else {
            id = savedInstanceState.getLong(ID_STATE);
            sortType = new SortType(SortType.Type.read(savedInstanceState.getString(SORT_TYPE_STATE), sortType.getType()));
            filter = savedInstanceState.getParcelable(FILTER_STATE);
        }
        model = PostViewModel.of(this, loaders, feed, sortType, filter);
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
        adapter = new PostRecyclerViewAdapter(activity, this, executor, retrofit, redgifsRetrofit, streamableApiProvider, theme,
                getResources().getConfiguration().locale, accessToken, feed.kind != PostFeed.Kind.COMMUNITY, listSettings,
                exoCreator, new PostRecyclerViewAdapter.Callback() {
            @Override
            public void typeChipClicked(int type) {
                PostFilter filter = PostFilter.copyOf(model.getFilter());
                filter.allowOnlyType(type);
                startActivity(FilteredPostsActivity.intent(activity, feed, filter));
            }

            @Override
            public void nsfwChipClicked() {
                PostFilter filter = PostFilter.copyOf(model.getFilter());
                filter.onlyNSFW = true;
                startActivity(FilteredPostsActivity.intent(activity, feed, filter));
            }

            @Override
            public void delayTransition() {
                TransitionManager.beginDelayedTransition(list, new AutoTransition());
            }
        });
        adapter.addLoadStateListener(states -> {
            showLoadStates(states);
            return Unit.INSTANCE;
        });
        listAdapter = adapter.withLoadStateFooter(new Paging3LoadingStateAdapter(activity, theme, view -> adapter.retry()));

        columns = 0;
        arrangeInColumns(listSettings.getColumns());
        if (savedInstanceState != null && savedInstanceState.getInt(COLUMNS_STATE) != columns) {
            positionToRestore = savedInstanceState.getInt(POSITION_STATE, RecyclerView.NO_POSITION);
        }
        list.setAdapter(listAdapter);
        list.setCacheManager(adapter);
        list.setPlayerInitializer(order ->
                new PlaybackInfo(PlaybackInfo.INDEX_UNSET, PlaybackInfo.TIME_UNSET, new VolumeInfo(true, 0f)));
        list.addOnWindowFocusChangedListener(adapter::setCanPlayVideo);
        swipeActions = new SwipeActions(list, settings, theme, true, new SwipeActions.Target() {
            @Override
            public boolean canSwipe(RecyclerView.ViewHolder holder) {
                if (holder instanceof PostRecyclerViewAdapter.PostBaseGalleryTypeViewHolder) {
                    return !((PostRecyclerViewAdapter.PostBaseGalleryTypeViewHolder) holder).isSwipeLocked();
                }
                return holder instanceof PostRecyclerViewAdapter.PostBaseViewHolder
                        || holder instanceof PostRecyclerViewAdapter.PostCompactBaseViewHolder;
            }

            @Override
            public void run(RecyclerView.ViewHolder holder, int action) {
                int position = holder.getBindingAdapterPosition();
                Post post = position >= 0 && position < adapter.getItemCount() ? adapter.peek(position) : null;
                if (post == null) {
                    return;
                }
                if (action == SharedPreferencesUtils.SWIPE_ACITON_HIDE) {
                    setHidden(post, !post.isHidden(), true);
                } else {
                    adapter.onItemSwipe(holder, action);
                }
            }
        });
        binding.swipeRefreshLayoutPostFragment.setOnRefreshListener(this::refresh);
        if (activity.isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
                list.setPadding(0, 0, 0, Utils.getInsets(insets, false, activity.isForcedImmersiveInterface()).bottom);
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
        adapter.setCanStartActivity(true);
        list.onWindowVisibilityChanged(View.VISIBLE);
        lazyMode.resume();
    }

    @Override
    public void onPause() {
        super.onPause();
        lazyMode.pause();
        list.onWindowVisibilityChanged(View.GONE);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(ID_STATE, id);
        outState.putString(SORT_TYPE_STATE, model.getSortType().getType().value);
        outState.putParcelable(FILTER_STATE, model.getFilter());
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

    private PostListSettings readListSettings() {
        PostListSettings read = PostListSettings.read(activity, feed, account, settings, layouts, nsfwSettings, history, currentAccount);
        // The list does not wait for videos while it moves on by itself.
        return lazyMode.isOn() ? read.withoutAutoplay() : read;
    }

    private void updateSettings() {
        binding.swipeRefreshLayoutPostFragment.setEnabled(settings.getBoolean(SharedPreferencesUtils.PULL_TO_REFRESH, true));
        PostListSettings newSettings = readListSettings();
        if (!newSettings.equals(listSettings)) {
            listSettings = newSettings;
            adapter.setSettings(newSettings);
            makeRowsAgain();
        }
        swipeActions.readSettings(settings);
        swipeActions.setEnabled(columns == 1 && settings.getBoolean(SharedPreferencesUtils.ENABLE_SWIPE_ACTION, false));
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
        if (columnMargins != null) {
            list.removeItemDecoration(columnMargins);
            columnMargins = null;
        }
        if (count == 1) {
            list.setLayoutManager(new LinearLayoutManagerBugFixed(activity));
        } else {
            columnMargins = new ColumnMargins(getResources().getDimensionPixelSize(R.dimen.staggeredLayoutManagerItemOffset), count);
            list.addItemDecoration(columnMargins);
            list.setLayoutManager(new StaggeredGridLayoutManager(count, StaggeredGridLayoutManager.VERTICAL));
        }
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
                showInfo(getEmptyText(), null);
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

    private String getEmptyText() {
        if (model.getLoader() != null && model.getLoader().isWithoutCommunities()) {
            return getString(feed.kind == PostFeed.Kind.GROUP ? R.string.anonymous_multireddit_no_community : R.string.no_followed_communities);
        }
        return getString(getIsNsfwSubreddit() && !SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, account)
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

    private void setHidden(Post post, boolean hidden, boolean offerUndo) {
        model.setLeftOut(post.getId(), !belongsHere(hidden));
        HidePost.setHidden(retrofit.getRetrofit(), settings, account, accessToken, post.getId(), hidden, new HidePost.HidePostListener() {
            @Override
            public void success() {
                post.setHidden(hidden);
                EventBus.getDefault().post(new PostVisibilityChangedEvent(post.getId(), hidden));
                if (offerUndo && binding != null) {
                    Snackbar.make(binding.getRoot(), hidden ? R.string.post_hide_success : R.string.post_unhide_success, Snackbar.LENGTH_LONG)
                            .setAction(R.string.undo, view -> setHidden(post, !hidden, false)).show();
                }
            }

            @Override
            public void failed() {
                model.setLeftOut(post.getId(), !belongsHere(!hidden));
                Toast.makeText(activity, hidden ? R.string.post_hide_failed : R.string.post_unhide_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private int findPost(int postId) {
        List<Post> posts = adapter.snapshot();
        for (int i = 0; i < posts.size(); i++) {
            if (posts.get(i) != null && posts.get(i).getId() == postId) {
                return i;
            }
        }
        return RecyclerView.NO_POSITION;
    }

    @Subscribe
    public void onPostVisibilityChanged(PostVisibilityChangedEvent event) {
        int position = findPost(event.postId);
        if (position != RecyclerView.NO_POSITION) {
            adapter.peek(position).setHidden(event.hidden);
        }
        model.setLeftOut(event.postId, !belongsHere(event.hidden));
    }

    @Subscribe
    public void onPostUpdateEvent(PostUpdateEventToPostList event) {
        int position = findPost(event.post.getId());
        if (position != RecyclerView.NO_POSITION) {
            adapter.peek(position).update(event.post);
            adapter.notifyItemChanged(position);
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
            scrollToTopOf(Math.max(0, isUp ? position - 1 : position + 1));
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

    public long getPostFragmentId() {
        return id;
    }

    public boolean getIsNsfwSubreddit() {
        return activity instanceof FeedActivity && ((FeedActivity) activity).isNsfwCommunity();
    }

    /** Whether the user muted or unmuted a video in a list before, null if that is not remembered. */
    @Nullable
    public Boolean getMasterMutingOption() {
        return listSettings.getRememberMuting() ? VideoMuteState.get() : null;
    }

    public void videoAutoplayChangeMutingOption(boolean isMute) {
        if (listSettings.getRememberMuting()) {
            VideoMuteState.set(isMute);
        }
    }

    public void markPostAsRead(Post post) {
        markPostAsRead.mark(post);
    }

    /** The instance sends the icons together with the posts, so whoever has none there has no icon. */
    public void loadIcon(String name, boolean isCommunity, LoadIconListener listener) {
        listener.loadIconSuccess(name, null);
    }

    /** Puts the same space around the columns as between them. */
    private static final class ColumnMargins extends RecyclerView.ItemDecoration {
        private final int width;
        private final int columns;

        ColumnMargins(int width, int columns) {
            this.width = width;
            this.columns = columns;
        }

        @Override
        public void getItemOffsets(@NonNull Rect margins, @NonNull View view, @NonNull RecyclerView parent,
                                   @NonNull RecyclerView.State state) {
            StaggeredGridLayoutManager.LayoutParams place = (StaggeredGridLayoutManager.LayoutParams) view.getLayoutParams();
            boolean isFirst = place.isFullSpan() || place.getSpanIndex() == 0;
            boolean isLast = place.isFullSpan() || place.getSpanIndex() == columns - 1;
            margins.set(isFirst ? width / 2 : width / 4, 0, isLast ? width / 2 : width / 4, 0);
        }
    }
}
