package eu.toldi.infinityforlemmy.fragments;

import static eu.toldi.infinityforlemmy.activities.CommentActivity.RETURN_EXTRA_COMMENT_DATA_KEY;
import static eu.toldi.infinityforlemmy.activities.CommentActivity.WRITE_COMMENT_REQUEST_CODE;
import static eu.toldi.infinityforlemmy.videoautoplay.media.PlaybackInfo.INDEX_UNSET;
import static eu.toldi.infinityforlemmy.videoautoplay.media.PlaybackInfo.TIME_UNSET;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.core.view.MenuItemCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.evernote.android.state.State;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.livefront.bridge.Bridge;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import butterknife.BindView;
import butterknife.ButterKnife;
import eu.toldi.infinityforlemmy.DeleteThing;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.SortTypeSelectionCallback;
import eu.toldi.infinityforlemmy.activities.CommentActivity;
import eu.toldi.infinityforlemmy.activities.FilteredPostsActivity;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.adapters.CommentsRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.bottomsheetfragments.PostMenuBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.SortTypeBottomSheetFragment;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.comment.FetchComment;
import eu.toldi.infinityforlemmy.comment.PostVisits;
import eu.toldi.infinityforlemmy.commentfilter.CommentFilter;
import eu.toldi.infinityforlemmy.commentfilter.FetchCommentFilter;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.CustomToroContainer;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.customviews.SwipeActions;
import eu.toldi.infinityforlemmy.events.BlockChangedEvent;
import eu.toldi.infinityforlemmy.events.ChangeNetworkStatusEvent;
import eu.toldi.infinityforlemmy.events.PostChangedEvent;
import eu.toldi.infinityforlemmy.message.ReadMessage;
import eu.toldi.infinityforlemmy.post.FetchPost;
import eu.toldi.infinityforlemmy.post.HidePost;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.post.PostActions;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.post.PostSettings;
import eu.toldi.infinityforlemmy.post.VideoLookup;
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher;
import eu.toldi.infinityforlemmy.post.row.PostRows;
import eu.toldi.infinityforlemmy.post.row.PostScreenAdapter;
import eu.toldi.infinityforlemmy.postfilter.PostFilter;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import eu.toldi.infinityforlemmy.videoautoplay.CacheManager;
import eu.toldi.infinityforlemmy.videoautoplay.ExoCreator;
import eu.toldi.infinityforlemmy.videoautoplay.media.PlaybackInfo;
import eu.toldi.infinityforlemmy.videoautoplay.media.VolumeInfo;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.graphics.Insets;

public class ViewPostDetailFragment extends Fragment implements SortTypeSelectionCallback, PostMenuBottomSheetFragment.Host {

    private static final String SCROLL_POSITION_STATE = "SPS";

    @BindView(R.id.swipe_refresh_layout_view_post_detail_fragment)
    SwipeRefreshLayout mSwipeRefreshLayout;
    @BindView(R.id.post_detail_recycler_view_view_post_detail_fragment)
    CustomToroContainer mRecyclerView;
    RecyclerView mCommentsRecyclerView;
    @BindView(R.id.fetch_post_info_linear_layout_view_post_detail_fragment)
    LinearLayout mFetchPostInfoLinearLayout;
    @BindView(R.id.fetch_post_info_image_view_view_post_detail_fragment)
    ImageView mFetchPostInfoImageView;
    @BindView(R.id.fetch_post_info_text_view_view_post_detail_fragment)
    TextView mFetchPostInfoTextView;
    @Inject
    @Named("no_oauth")
    RetrofitHolder mRetrofit;
    @Inject
    RedditDataRoomDatabase mRedditDataRoomDatabase;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("sort_type")
    SharedPreferences mSortTypeSharedPreferences;
    @Inject
    @Named("nsfw_and_spoiler")
    SharedPreferences mNsfwAndSpoilerSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    @Named("post_details")
    SharedPreferences mPostDetailsSharedPreferences;
    @Inject
    @Named("post_history")
    SharedPreferences mPostHistorySharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    ExoCreator mExoCreator;
    @Inject
    Executor mExecutor;
    @Inject
    VideoLookup mVideos;
    @Inject
    PostEnricher postEnricher;
    @State
    Post mPost;
    @State
    boolean isLoadingMoreChildren = false;
    @State
    boolean isRefreshing = false;
    @State
    boolean isSingleCommentThreadMode = false;
    /** The previous visit's time for new-comment highlighting, recorded once per visit. -1 until known. */
    @State
    long newCommentsSince = -1;
    @State
    ArrayList<Comment> comments;
    @State
    ArrayList<Integer> children;

    @State
    int pages_loaded = 0;
    @State
    boolean loadMoreChildrenSuccess = true;
    @State
    boolean hasMoreChildren;
    @State
    boolean isFetchingComments = false;
    @State
    int mMessageFullname;
    @State
    SortType.Type sortType;

    @State
    boolean commentFilterFetched;
    @State
    CommentFilter mCommentFilter = new CommentFilter();

    /** Whether the instance knows by now that the user has seen the comments. */
    @State
    boolean isVisitRecorded;

    private ViewPostDetailActivity activity;
    private RequestManager mGlide;
    private Locale mLocale;
    private Menu mMenu;
    private String mAccessToken;
    private String mAccountName;
    private Integer mSingleCommentId;
    private Integer mSingleCommentParentId;
    private boolean showToast = false;
    private boolean mIsSmoothScrolling = false;
    private boolean mLockFab;
    private boolean mSwipeUpToHideFab;
    private boolean mExpandChildren;
    private boolean mSeparatePostAndComments = false;
    private ConcatAdapter mConcatAdapter;
    private PostActions mActions;
    private PostRows mPostRows;
    private PostScreenAdapter mPostAdapter;
    private CommentsRecyclerViewAdapter mCommentsAdapter;
    private RecyclerView.SmoothScroller mSmoothScroller;
    private Drawable mSavedIcon;
    private Drawable mUnsavedIcon;
    private int scrollPosition;

    public ViewPostDetailFragment() {
        // Required empty public constructor
    }

    /** @param arguments the extras of {@link ViewPostDetailActivity}, for the post that it was opened for */
    public static ViewPostDetailFragment newInstance(Bundle arguments) {
        ViewPostDetailFragment fragment = new ViewPostDetailFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    public static ViewPostDetailFragment newInstance(Post post) {
        Bundle arguments = new Bundle();
        arguments.putParcelable(ViewPostDetailActivity.EXTRA_POST_DATA, post);
        return newInstance(arguments);
    }

    /** How the comments are sorted; null until the post is there. */
    @Nullable
    public SortType.Type getSortType() {
        return sortType;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        View rootView = inflater.inflate(R.layout.fragment_view_post_detail, container, false);

        ((Infinity) activity.getApplication()).getAppComponent().inject(this);

        setHasOptionsMenu(true);
        mActions = new PostActions(activity, this::getView);

        Bridge.restoreInstanceState(this, savedInstanceState);

        ButterKnife.bind(this, rootView);

        EventBus.getDefault().register(this);

        applyTheme();



        mAccessToken = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        mAccountName = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);

        mSavedIcon = getMenuItemIcon(R.drawable.ic_bookmark_toolbar_24dp);
        mUnsavedIcon = getMenuItemIcon(R.drawable.ic_bookmark_border_toolbar_24dp);

        if (getResources().getBoolean(R.bool.isTablet) || getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            mCommentsRecyclerView = rootView.findViewById(R.id.comments_recycler_view_view_post_detail_fragment);
        }
        if (!((mPostDetailsSharedPreferences.getBoolean(SharedPreferencesUtils.SEPARATE_POST_AND_COMMENTS_IN_LANDSCAPE_MODE, true)
                && getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE)
                || (mPostDetailsSharedPreferences.getBoolean(SharedPreferencesUtils.SEPARATE_POST_AND_COMMENTS_IN_PORTRAIT_MODE, false)
                && getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT))) {
            if (mCommentsRecyclerView != null) {
                mCommentsRecyclerView.setVisibility(View.GONE);
                mCommentsRecyclerView = null;
            }
        } else {
            mSeparatePostAndComments = true;
        }

        if (activity != null && activity.isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            // The lists keep the bottom padding their layout gives them for the floating button.
            int postPaddingBottom = mRecyclerView.getPaddingBottom();
            int commentsPaddingBottom = mCommentsRecyclerView == null ? 0 : mCommentsRecyclerView.getPaddingBottom();
            ViewCompat.setOnApplyWindowInsetsListener(rootView, new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, false, activity.isForcedImmersiveInterface());
                    mRecyclerView.setPadding(0, 0, 0, postPaddingBottom + allInsets.bottom);
                    if (mCommentsRecyclerView != null) {
                        mCommentsRecyclerView.setPadding(0, 0, 0, commentsPaddingBottom + allInsets.bottom);
                    }
                    return WindowInsetsCompat.CONSUMED;
                }
            });
            showToast = true;
        }

        mLockFab = mSharedPreferences.getBoolean(SharedPreferencesUtils.LOCK_JUMP_TO_NEXT_TOP_LEVEL_COMMENT_BUTTON, false);
        mSwipeUpToHideFab = mSharedPreferences.getBoolean(SharedPreferencesUtils.SWIPE_UP_TO_HIDE_JUMP_TO_NEXT_TOP_LEVEL_COMMENT_BUTTON, false);
        mExpandChildren = !mSharedPreferences.getBoolean(SharedPreferencesUtils.SHOW_TOP_LEVEL_COMMENTS_FIRST, false);
        if (savedInstanceState != null) {
            scrollPosition = savedInstanceState.getInt(SCROLL_POSITION_STATE);
            // if the scrollPosition < 0 do nothing
            if (scrollPosition >= 0) {
                if (getResources().getBoolean(R.bool.isTablet)) {
                    boolean separatePortrait = mPostDetailsSharedPreferences.getBoolean(SharedPreferencesUtils.SEPARATE_POST_AND_COMMENTS_IN_PORTRAIT_MODE, true);
                    boolean separateLandscape = mPostDetailsSharedPreferences.getBoolean(SharedPreferencesUtils.SEPARATE_POST_AND_COMMENTS_IN_LANDSCAPE_MODE, true);
                    if (separatePortrait != separateLandscape) {
                        if (mCommentsRecyclerView != null) {
                            //restore the position for commentsadapter
                            scrollPosition--;
                            mCommentsRecyclerView.scrollToPosition(scrollPosition);
                        } else {
                            // restore the position for mrecyclerview
                            scrollPosition++;
                            mRecyclerView.scrollToPosition(scrollPosition);
                        }
                    }
                } else {
                    if (mSeparatePostAndComments) {
                        if (mCommentsRecyclerView != null) {
                            scrollPosition--;
                            mCommentsRecyclerView.scrollToPosition(scrollPosition);
                        }
                    } else {
                        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
                            if (mPostDetailsSharedPreferences.getBoolean(SharedPreferencesUtils.SEPARATE_POST_AND_COMMENTS_IN_LANDSCAPE_MODE, true)) {
                                scrollPosition++;
                                mRecyclerView.scrollToPosition(scrollPosition);
                            }
                        }
                    }
                }
            }
        }

        mGlide = Glide.with(this);
        mLocale = getResources().getConfiguration().locale;

        if (children != null && children.size() > 0) {
            (mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView).addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    super.onScrolled(recyclerView, dx, dy);
                    if (!mIsSmoothScrolling && !mLockFab) {
                        if (!recyclerView.canScrollVertically(1)) {
                            activity.hideFab();
                        } else {
                            if (dy > 0) {
                                if (mSwipeUpToHideFab) {
                                    activity.showFab();
                                } else {
                                    activity.hideFab();
                                }
                            } else {
                                if (mSwipeUpToHideFab) {
                                    activity.hideFab();
                                } else {
                                    activity.showFab();
                                }
                            }
                        }
                    }

                    if (!isLoadingMoreChildren && loadMoreChildrenSuccess) {
                        int visibleItemCount = (mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView).getLayoutManager().getChildCount();
                        int totalItemCount = (mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView).getLayoutManager().getItemCount();
                        int firstVisibleItemPosition = ((LinearLayoutManagerBugFixed) (mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView).getLayoutManager()).findFirstVisibleItemPosition();

                        if (mCommentsAdapter != null && mCommentsAdapter.getItemCount() >= 1 && (visibleItemCount + firstVisibleItemPosition >= totalItemCount) && firstVisibleItemPosition >= 0) {
                            fetchMoreComments();
                        }
                    }
                }

                @Override
                public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        mIsSmoothScrolling = false;
                    }
                }
            });
        } else {
            (mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView).addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    super.onScrolled(recyclerView, dx, dy);
                    if (!mIsSmoothScrolling && !mLockFab) {
                        if (!recyclerView.canScrollVertically(1)) {
                            activity.hideFab();
                        } else {
                            if (dy > 0) {
                                if (mSwipeUpToHideFab) {
                                    activity.showFab();
                                } else {
                                    activity.hideFab();
                                }
                            } else {
                                if (mSwipeUpToHideFab) {
                                    activity.hideFab();
                                } else {
                                    activity.showFab();
                                }
                            }
                        }
                    }
                }

                @Override
                public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        mIsSmoothScrolling = false;
                    }
                }
            });
        }

        new SwipeActions(mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView, mSharedPreferences,
                mCustomThemeWrapper, false, new SwipeActions.Target() {
            @Override
            public boolean canSwipe(RecyclerView.ViewHolder holder) {
                return holder instanceof CommentsRecyclerViewAdapter.CommentBaseViewHolder;
            }

            @Override
            public void run(RecyclerView.ViewHolder holder, int action) {
                if (mCommentsAdapter != null) {
                    mCommentsAdapter.onItemSwipe(holder, action);
                }
            }
        }).setEnabled(mSharedPreferences.getBoolean(SharedPreferencesUtils.ENABLE_SWIPE_ACTION, false));

        mSwipeRefreshLayout.setOnRefreshListener(() -> refresh(true, true));

        mSmoothScroller = new LinearSmoothScroller(activity) {
            @Override
            protected int getVerticalSnapPreference() {
                return LinearSmoothScroller.SNAP_TO_START;
            }
        };

        mSingleCommentId = getArguments().getInt(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID, 0);
        mSingleCommentParentId = getArguments().getInt(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_PARENT_ID, 0);

        if (savedInstanceState == null) {
            if (mSingleCommentId != 0) {
                isSingleCommentThreadMode = true;
            }
            mMessageFullname = getArguments().getInt(ViewPostDetailActivity.EXTRA_COMMENT_REPLY_ID);
        }
        if (mAccessToken != null && mMessageFullname != 0) {
            ReadMessage.readMessage(mRetrofit.getRetrofit(), mAccessToken, mMessageFullname, new ReadMessage.ReadMessageListener() {
                @Override
                public void readSuccess() {
                    mMessageFullname = 0;
                }

                @Override
                public void readFailed() {

                }
            });
        }

        if (mPost == null) {
            Post post = getArguments().getParcelable(ViewPostDetailActivity.EXTRA_POST_DATA);
            // The list goes on with its own object.
            mPost = post == null ? null : post.copy();
        }
        mRecyclerView.setCacheManager(CacheManager.DEFAULT);
        mRecyclerView.setPlayerInitializer(order -> new PlaybackInfo(INDEX_UNSET, TIME_UNSET, new VolumeInfo(true, 0f)));
        mRecyclerView.addOnWindowFocusChangedListener(hasFocus -> {
            if (mPostRows != null) {
                mPostRows.setCanPlayVideos(hasFocus);
            }
        });
        bindView();

        return rootView;
    }

    private void bindView() {
        if (mPost == null) {
            loadPost(getArguments().getInt(ViewPostDetailActivity.EXTRA_POST_ID));
        } else {
            if (showSensitiveWarning()) {
                return;
            }
            initializeCommentSort();
            setupMenu();

            mPostRows = new PostRows(activity, mGlide, mActions, mExoCreator, mVideos, PostRows.Place.SCREEN, true, readPostSettings(),
                    new PostListener());
            mPostAdapter = new PostScreenAdapter(mPostRows, mPost);
            mCommentsAdapter = new CommentsRecyclerViewAdapter(activity,
                    this, mCustomThemeWrapper, mExecutor, mRetrofit,
                    mAccessToken, mAccountName, mPost, mLocale, mSingleCommentId
                    , isSingleCommentThreadMode, mSharedPreferences, mCurrentAccountSharedPreferences,
                    new CommentsRecyclerViewAdapter.CommentRecyclerViewAdapterCallback() {
                        @Override
                        public void retryFetchingComments() {
                            fetchCommentsRespectRecommendedSort(false);
                        }

                        @Override
                        public void retryFetchingMoreComments() {
                            isLoadingMoreChildren = false;
                            loadMoreChildrenSuccess = true;

                            fetchMoreComments();
                        }

                        @Override
                        public SortType.Type getSortType() {
                            return sortType;
                        }
                    });
            highlightNewComments();
            if (mCommentsRecyclerView != null) {
                mRecyclerView.setAdapter(mPostAdapter);
                mCommentsRecyclerView.setAdapter(mCommentsAdapter);
            } else {
                mConcatAdapter = new ConcatAdapter(mPostAdapter, mCommentsAdapter);
                mRecyclerView.setAdapter(mConcatAdapter);
            }

            if (commentFilterFetched) {
                fetchCommentsAfterCommentFilterAvailable();
            } else {
                FetchCommentFilter.fetchCommentFilter(mExecutor, new Handler(Looper.getMainLooper()), mRedditDataRoomDatabase, mPost.getSubredditName(),
                        commentFilter -> {
                            mCommentFilter = commentFilter;
                            commentFilterFetched = true;
                            fetchCommentsAfterCommentFilterAvailable();
                        });
            }
        }
    }

    public void fetchCommentsAfterCommentFilterAvailable() {
        if (comments == null) {
            fetchCommentsRespectRecommendedSort(false);
        } else {
            if (isRefreshing) {
                isRefreshing = false;
                refresh(true, true);
            } else if (isFetchingComments) {
                fetchCommentsRespectRecommendedSort(false);
            } else {
                mCommentsAdapter.addComments(comments, hasMoreChildren);
                if (isLoadingMoreChildren) {
                    isLoadingMoreChildren = false;
                    fetchMoreComments();
                }
            }
        }
    }

    private void setupMenu() {
        if (mMenu == null || mPost == null) {
            return;
        }
        mMenu.findItem(R.id.action_view_media_alt_text).setVisible(mPost.getAltText() != null && !mPost.getAltText().isEmpty());
        mMenu.findItem(R.id.action_comment_view_post_detail_fragment).setVisible(true);
        mMenu.findItem(R.id.action_sort_view_post_detail_fragment).setVisible(true);
        mMenu.findItem(R.id.action_more_view_post_detail_fragment).setVisible(true);
        MenuItem saveItem = mMenu.findItem(R.id.action_save_view_post_detail_fragment);
        saveItem.setVisible(mAccessToken != null);
        saveItem.setIcon(mPost.isSaved() ? mSavedIcon : mUnsavedIcon);
        Utils.setTitleWithCustomFontToMenuItem(activity.typeface, saveItem,
                getString(mPost.isSaved() ? R.string.action_unsave_post : R.string.action_save_post));
    }

    private Drawable getMenuItemIcon(int drawableId) {
        Drawable icon = AppCompatResources.getDrawable(activity, drawableId);
        if (icon != null) {
            icon.setTint(mCustomThemeWrapper.getToolbarPrimaryTextAndIconColor());
        }

        return icon;
    }

    public void onCommentSubmitted(@Nullable Comment comment, int parentPosition) {
        if (comment == null) {
            return;
        }
        if (mCommentsAdapter != null) {
            Integer parentId = comment.getParentId();
            if (parentId == null || parentId == 0) {
                mCommentsAdapter.addComment(comment);
            } else {
                mCommentsAdapter.addChildComment(comment, parentId, parentPosition);
            }
        }
        mActions.countComment(mPost);
    }

    public void editComment(String commentContentMarkdown, int position) {
        if (mCommentsAdapter != null) {
            mCommentsAdapter.editComment(commentContentMarkdown, position);
        }
    }

    @Override
    public void sortTypeSelected(SortType sortType) {
        if (mPost == null) return;
        mFetchPostInfoLinearLayout.setVisibility(View.GONE);
        mGlide.clear(mFetchPostInfoImageView);
        if (children != null) {
            children.clear();
            pages_loaded = 0;
            mCommentsAdapter.clearLoadedComments();
        }
        this.sortType = sortType.getType();
        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.SAVE_SORT_TYPE, true)) {
            mSortTypeSharedPreferences.edit().putString(commentSortPreferenceKey(), sortType.getType().name()).apply();
        }
        fetchComments(false, sortType.getType());
        activity.displaySortType();
    }

    private String commentSortPreferenceKey() {
        String global = SharedPreferencesUtils.SORT_TYPE_POST_COMMENT;
        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.SAVE_SORT_TYPE, true)
                && mSharedPreferences.getBoolean(SharedPreferencesUtils.COMMUNITY_COMMENT_SORT, false)) {
            return global + ":" + (mAccountName == null ? "-" : mAccountName)
                    + ":" + mPost.getSubredditNamePrefixed();
        }
        return global;
    }

    private void initializeCommentSort() {
        if (sortType == null) {
            String global = mSortTypeSharedPreferences.getString(
                    SharedPreferencesUtils.SORT_TYPE_POST_COMMENT, SortType.Type.NEW.name());
            String selected = mSortTypeSharedPreferences.getString(commentSortPreferenceKey(), global);
            try {
                sortType = SortType.Type.valueOf(selected);
            } catch (IllegalArgumentException e) {
                sortType = SortType.Type.NEW;
            }
        }
        activity.displaySortType();
    }

    public void goToTop() {
        ((LinearLayoutManagerBugFixed) mRecyclerView.getLayoutManager()).scrollToPositionWithOffset(0, 0);
        if (mCommentsRecyclerView != null) {
            ((LinearLayoutManagerBugFixed) mCommentsRecyclerView.getLayoutManager()).scrollToPositionWithOffset(0, 0);
        }
    }

    public void saveComment(int position, boolean isSaved) {
        if (mCommentsAdapter != null) {
            mCommentsAdapter.setSaveComment(position, isSaved);
        }
    }

    public void searchComment(String query, boolean searchNextComment) {
        if (mCommentsAdapter != null) {
            ArrayList<Comment> visibleComments = mCommentsAdapter.getVisibleComments();
            int currentSearchIndex = mCommentsAdapter.getSearchCommentIndex();
            if (currentSearchIndex >= 0) {
                mCommentsAdapter.notifyItemChanged(currentSearchIndex);
            }
            if (visibleComments != null) {
                if (searchNextComment) {
                    for (int i = currentSearchIndex + 1; i < visibleComments.size(); i++) {
                        if (visibleComments.get(i).getCommentRawText() != null &&
                                visibleComments.get(i).getCommentRawText().toLowerCase().contains(query.toLowerCase())) {
                            if (mCommentsAdapter != null) {
                                mCommentsAdapter.highlightSearchResult(i);
                                mCommentsAdapter.notifyItemChanged(i);
                                if (mCommentsRecyclerView == null) {
                                    mRecyclerView.scrollToPosition(i + 1);
                                } else {
                                    mCommentsRecyclerView.scrollToPosition(i);
                                }
                            }
                            return;
                        }
                    }

                } else {
                    for (int i = currentSearchIndex - 1; i >= 0; i--) {
                        if (visibleComments.get(i).getCommentRawText() != null &&
                                visibleComments.get(i).getCommentRawText().toLowerCase().contains(query.toLowerCase())) {
                            if (mCommentsAdapter != null) {
                                mCommentsAdapter.highlightSearchResult(i);
                                mCommentsAdapter.notifyItemChanged(i);
                                if (mCommentsRecyclerView == null) {
                                    mRecyclerView.scrollToPosition(i + 1);
                                } else {
                                    mCommentsRecyclerView.scrollToPosition(i);
                                }
                            }
                            return;
                        }
                    }

                }
                return;
            }
        }
    }

    public void resetSearchCommentIndex() {
        if (mCommentsAdapter != null) {
            mCommentsAdapter.resetCommentSearchIndex();
        }
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.view_post_detail_fragment, menu);
        applyMenuItemTheme(menu);
        mMenu = menu;
        if (mPost != null) {
            setupMenu();
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.action_search_view_post_detail_fragment) {
            activity.toggleSearchPanel();
        } else if (itemId == R.id.action_refresh_view_post_detail_fragment) {
            refresh(true, true);
            return true;
        } else if (itemId == R.id.action_comment_view_post_detail_fragment) {
            writeComment();
            return true;
        } else if (itemId == R.id.action_save_view_post_detail_fragment) {
            if (mPost != null) {
                mActions.setSaved(mPost, !mPost.isSaved());
            }
            return true;
        } else if (itemId == R.id.action_sort_view_post_detail_fragment) {
            if (mPost != null) {
                SortTypeBottomSheetFragment.show(this, SortTypeBottomSheetFragment.Choice.COMMENTS, sortType);
            }
            return true;
        } else if (itemId == R.id.action_view_media_alt_text) {
            if (mPost != null && mPost.getAltText() != null) {
                new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                        .setTitle(R.string.view_media_alt_text)
                        .setMessage(mPost.getAltText())
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            }
            return true;
        } else if (itemId == R.id.action_more_view_post_detail_fragment) {
            if (mPost != null) {
                PostMenuBottomSheetFragment.show(this, mPost);
            }
            return true;
        }
        return false;
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        if (requestCode == WRITE_COMMENT_REQUEST_CODE) {
            if (data != null && resultCode == Activity.RESULT_OK) {
                if (data.getBooleanExtra(CommentActivity.RETURN_REFRESH_THREAD, false)) {
                    refresh(true, true);
                } else if (data.hasExtra(RETURN_EXTRA_COMMENT_DATA_KEY)) {
                    Comment comment = data.getParcelableExtra(RETURN_EXTRA_COMMENT_DATA_KEY);
                    onCommentSubmitted(comment, data.getIntExtra(CommentActivity.EXTRA_PARENT_POSITION_KEY, -1));
                } else {
                    Toast.makeText(activity, R.string.send_comment_failed, Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void writeComment() {
        if (mPost == null) {
            return;
        }
        if (mPost.isLocked()) {
            showMessage(R.string.locked_post_comment_unavailable);
        } else if (mAccessToken == null) {
            showMessage(R.string.login_first);
        } else {
            Intent intent = new Intent(activity, CommentActivity.class);
            intent.putExtra(CommentActivity.EXTRA_COMMENT_PARENT_TITLE_KEY, mPost.getTitle());
            intent.putExtra(CommentActivity.EXTRA_COMMENT_PARENT_BODY_MARKDOWN_KEY, mPost.getSelfText());
            intent.putExtra(CommentActivity.EXTRA_COMMENT_PARENT_BODY_KEY, mPost.getSelfTextPlain());
            intent.putExtra(CommentActivity.EXTRA_TARGET_PERMALINK, mPost.getPermalink());
            intent.putExtra(CommentActivity.EXTRA_POST_ID_KEY, mPost.getId());
            intent.putExtra(CommentActivity.EXTRA_PARENT_DEPTH_KEY, 0);
            intent.putExtra(CommentActivity.EXTRA_IS_REPLYING_KEY, false);
            startActivityForResult(intent, WRITE_COMMENT_REQUEST_CODE);
        }
    }

    @NonNull
    @Override
    public PostActions getPostActions() {
        return mActions;
    }

    /** What taps on the post itself do. */
    private final class PostListener implements PostRows.Listener {
        @Override
        public void openPost(@NonNull Post post) {
            // It is open already.
        }

        @Override
        public void openComments(@NonNull Post post) {
            writeComment();
        }

        @Override
        public void openMenu(@NonNull Post post) {
            PostMenuBottomSheetFragment.show(ViewPostDetailFragment.this, post);
        }

        @Override
        public void showOnly(int type) {
            PostFilter filter = new PostFilter();
            filter.allowOnlyType(type);
            openCommunity(filter);
        }

        @Override
        public void showOnlyNsfw() {
            PostFilter filter = new PostFilter();
            filter.onlyNSFW = true;
            openCommunity(filter);
        }

        private void openCommunity(PostFilter filter) {
            startActivity(FilteredPostsActivity.intent(activity, PostFeed.community(mPost.getSubredditNamePrefixed()), filter));
        }
    }

    private PostSettings readPostSettings() {
        PostSettings read = PostSettings.forScreen(activity, mAccountName, mSharedPreferences, mPostDetailsSharedPreferences,
                mNsfwAndSpoilerSharedPreferences, mPostHistorySharedPreferences, mCurrentAccountSharedPreferences);
        // Next to its comments, the post is always on the screen, so a video would never stop.
        return mSeparatePostAndComments ? read.withoutAutoplay() : read;
    }

    private void updatePostSettings() {
        if (mPostRows == null) {
            return;
        }
        PostSettings newSettings = readPostSettings();
        if (!newSettings.equals(mPostRows.getSettings())) {
            mPostRows.setSettings(newSettings);
            refreshAdapter(mRecyclerView);
        }
    }

    /** Tells the instance that the user has opened the post, and seen its comments. */
    private void recordVisit() {
        if (mPost == null) {
            return;
        }
        mActions.markAsRead(mPost);
        if (!isVisitRecorded && mPost.getNewComments() > 0 && mActions.remembersReadPosts()) {
            isVisitRecorded = true;
            FetchPost.fetchPost(mRetrofit.getRetrofit(), mPost.getId(), mAccessToken, postEnricher, new ApiCall.Listener<>() {
                @Override
                public void onSuccess(Post post) {
                    renew(post);
                }

                @Override
                public void onFailure(LoadFailure failure) {
                    // What the list had is enough to go on with.
                }
            });
        }
    }

    /** Takes over what the instance has just sent about the post, on this screen and those behind it. */
    private void renew(Post post) {
        if (mPost != null) {
            // From now on, the instance counts these comments as read. This screen still tells how many were new.
            mPost.setNewComments(post.getNewComments());
        }
        post.setNewComments(0);
        post.setRead(true);
        post.setHidden(post.isHidden() || HidePost.getHiddenIds(mSharedPreferences, mAccountName, mRetrofit.getBaseURL())
                .contains(String.valueOf(post.getId())));
        PostActions.renew(post);
    }

    @Override
    public void onStart() {
        super.onStart();
        // The user may come back from the settings.
        updatePostSettings();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mPostRows != null) {
            mPostRows.onResume();
        }
        if (mRecyclerView != null) {
            mRecyclerView.onWindowVisibilityChanged(View.VISIBLE);
        }
        recordVisit();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mRecyclerView != null) {
            mRecyclerView.onWindowVisibilityChanged(View.GONE);
        }
    }

    /** Highlights comments posted since the reader last opened this post, when the setting is on. */
    private void highlightNewComments() {
        if (mCommentsAdapter == null || mPost == null) return;
        if (newCommentsSince < 0) {
            newCommentsSince = PostVisits.visit(activity, mAccountName,
                    mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, mRetrofit.getBaseURL()),
                    mPost.getId(), System.currentTimeMillis());
        }
        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.HIGHLIGHT_NEW_COMMENTS, true)) {
            mCommentsAdapter.setNewCommentsSince(newCommentsSince);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        comments = mCommentsAdapter == null ? null : mCommentsAdapter.getVisibleComments();
        if (mCommentsRecyclerView != null) {
            LinearLayoutManager myLayoutManager = (LinearLayoutManager) mCommentsRecyclerView.getLayoutManager();
            scrollPosition = myLayoutManager != null ? myLayoutManager.findFirstVisibleItemPosition() : 0;

        } else {
            LinearLayoutManager myLayoutManager = (LinearLayoutManager) mRecyclerView.getLayoutManager();
            scrollPosition = myLayoutManager != null ? myLayoutManager.findFirstVisibleItemPosition() : 0;
        }
        outState.putInt(SCROLL_POSITION_STATE, scrollPosition);
        Bridge.saveInstanceState(this, outState);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        Bridge.clear(this);
    }

    @Override
    public void onDestroy() {
        EventBus.getDefault().unregister(this);
        if (mRecyclerView != null) {
            mRecyclerView.addOnWindowFocusChangedListener(null);
        }
        super.onDestroy();
    }

    @SuppressLint("RestrictedApi")
    protected boolean applyMenuItemTheme(Menu menu) {
        if (mCustomThemeWrapper != null) {
            for (int i = 0; i < menu.size(); i++) {
                MenuItem item = menu.getItem(i);
                if (((MenuItemImpl) item).requestsActionButton()) {
                    MenuItemCompat.setIconTintList(item, ColorStateList
                            .valueOf(mCustomThemeWrapper.getToolbarPrimaryTextAndIconColor()));
                }
                Utils.setTitleWithCustomFontToMenuItem(activity.typeface, item, null);
            }
        }
        return true;
    }

    /**
     * With sensitive content turned off, an NSFW post opened directly, from a link or a notification, shows a warning
     * instead of its content, and leaving is the only choice.
     */
    private boolean showSensitiveWarning() {
        if (mPost != null && mPost.isNSFW()
                && !SharedPreferencesUtils.isNsfwAllowed(mSharedPreferences, mNsfwAndSpoilerSharedPreferences, mAccountName)) {
            new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                    .setTitle(R.string.warning)
                    .setMessage(R.string.this_post_contains_sensitive_content)
                    .setPositiveButton(R.string.leave, (dialogInterface, i) -> activity.finish())
                    .setCancelable(false)
                    .show();
            return true;
        }
        return false;
    }

    /** Loads the post that was opened by its id, and then everything else. */
    private void loadPost(int id) {
        mFetchPostInfoLinearLayout.setVisibility(View.GONE);
        mSwipeRefreshLayout.setRefreshing(true);
        mGlide.clear(mFetchPostInfoImageView);
        FetchPost.fetchPost(mRetrofit.getRetrofit(), id, mAccessToken, postEnricher, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Post post) {
                if (getView() == null) {
                    return;
                }
                mSwipeRefreshLayout.setRefreshing(false);
                mPost = post.copy();
                isVisitRecorded = true;
                renew(post);
                bindView();
            }

            @Override
            public void onFailure(LoadFailure failure) {
                if (getView() != null) {
                    showErrorView(id, failure);
                }
            }
        });
    }

    private void fetchComments(boolean changeRefreshState, SortType.Type sortType) {
        isFetchingComments = true;
        // A fresh load replaces every comment, so it starts again from the first page.
        pages_loaded = 0;
        mCommentsAdapter.setSingleComment(mSingleCommentId, isSingleCommentThreadMode);
        mCommentsAdapter.initiallyLoading();
        Integer commentId = null;
        if (isSingleCommentThreadMode) {
            commentId = mSingleCommentId;
        }


        FetchComment.fetchComments(mExecutor, new Handler(), mRetrofit.getRetrofit(), mAccessToken, mPost.getId(), mSingleCommentId == null || mSingleCommentId == 0 ? null : mSingleCommentParentId == 0 ? mSingleCommentId : mSingleCommentParentId, sortType, mExpandChildren, pages_loaded + 1,
                mCommentFilter, new FetchComment.FetchCommentListener() {
                    @Override
                    public void onFetchCommentSuccess(ArrayList<Comment> expandedComments,
                                                      Integer parentId, ArrayList<Integer> children) {
                        isFetchingComments = false;
                        ViewPostDetailFragment.this.children = children;
                        pages_loaded++;
                        comments = expandedComments;
                        hasMoreChildren = expandedComments.size() != 0;
                        mCommentsAdapter.addComments(expandedComments, hasMoreChildren);
                        if (hasMoreChildren) {
                            fetchMoreComments();
                        }
                        if (changeRefreshState) {
                            isRefreshing = false;
                        }
                    }

                    @Override
                    public void onFetchCommentFailed() {
                        isFetchingComments = false;
                        if(pages_loaded == 0)
                            mCommentsAdapter.initiallyLoadCommentsFailed();
                        if (changeRefreshState) {
                            isRefreshing = false;
                        }
                    }
                });
    }

    private void fetchCommentsRespectRecommendedSort(boolean changeRefreshState) {
        fetchComments(changeRefreshState, sortType);
    }

    void fetchMoreComments() {
        if (isFetchingComments || isLoadingMoreChildren || !loadMoreChildrenSuccess) {
            return;
        }

        isLoadingMoreChildren = true;

        FetchComment.fetchComments(mExecutor, new Handler(), mRetrofit.getRetrofit(), mAccessToken,
                mPost.getId(), (mSingleCommentId == null || mSingleCommentId == 0) ? null : (mSingleCommentParentId == null || mSingleCommentParentId == 0 ? mSingleCommentId : mSingleCommentParentId), sortType, mExpandChildren, pages_loaded + 1, mCommentFilter, new FetchComment.FetchCommentListener() {
                    @Override
                    public void onFetchCommentSuccess(ArrayList<Comment> expandedComments, Integer parentId, ArrayList<Integer> children) {
                        pages_loaded++;
                        hasMoreChildren = !children.isEmpty();
                        mCommentsAdapter.addComments(expandedComments, hasMoreChildren);
                        isLoadingMoreChildren = false;
                        loadMoreChildrenSuccess = true;
                    }

                    @Override
                    public void onFetchCommentFailed() {
                        isLoadingMoreChildren = false;
                        loadMoreChildrenSuccess = false;
                        mCommentsAdapter.loadMoreCommentsFailed();
                    }
                });
    }

    public void refresh(boolean fetchPost, boolean fetchComments) {
        if (mPostAdapter != null && !isRefreshing) {
            isRefreshing = true;

            mFetchPostInfoLinearLayout.setVisibility(View.GONE);
            mGlide.clear(mFetchPostInfoImageView);

            if (!fetchPost && fetchComments) {
                fetchCommentsRespectRecommendedSort(true);
            }

            if (fetchPost) {
                FetchPost.fetchPost(mRetrofit.getRetrofit(), mPost.getId(), mAccessToken, postEnricher, new ApiCall.Listener<>() {
                    @Override
                    public void onSuccess(Post post) {
                        if (getView() == null) {
                            return;
                        }
                        isVisitRecorded = true;
                        renew(post);
                        mSwipeRefreshLayout.setRefreshing(false);

                        if (fetchComments) {
                            pages_loaded = 0;
                            mCommentsAdapter.clearLoadedComments();
                            fetchCommentsRespectRecommendedSort(true);
                        } else {
                            isRefreshing = false;
                        }
                    }

                    @Override
                    public void onFailure(LoadFailure failure) {
                        if (getView() != null) {
                            mSwipeRefreshLayout.setRefreshing(false);
                            showMessage(R.string.refresh_post_failed);
                            isRefreshing = false;
                        }
                    }
                });
            }
        }
    }

    private void showErrorView(int postId, LoadFailure failure) {
        mSwipeRefreshLayout.setRefreshing(false);
        mFetchPostInfoLinearLayout.setVisibility(View.VISIBLE);
        mFetchPostInfoLinearLayout.setOnClickListener(view -> loadPost(postId));
        mFetchPostInfoTextView.setText(getString(R.string.load_post_error) + "\n" + failure.describe(activity));
        mGlide.load(R.mipmap.ic_launcher_round).into(mFetchPostInfoImageView);
    }

    private void showMessage(int resId) {
        if (showToast) {
            Toast.makeText(activity, resId, Toast.LENGTH_SHORT).show();
        } else {
            activity.showSnackBar(resId);
        }
    }

    public void deleteComment(int commentId, int position) {
        new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.delete_this_comment)
                .setMessage(R.string.are_you_sure)
                .setPositiveButton(R.string.delete, (dialogInterface, i)
                        -> DeleteThing.deleteComment(mRetrofit.getRetrofit(), commentId, mAccessToken, new DeleteThing.DeleteThingListener() {
                    @Override
                    public void deleteSuccess() {
                        Toast.makeText(activity, R.string.delete_post_success, Toast.LENGTH_SHORT).show();
                        mCommentsAdapter.deleteComment(position);
                    }

                    @Override
                    public void deleteFailed() {
                        Toast.makeText(activity, R.string.delete_post_failed, Toast.LENGTH_SHORT).show();
                    }
                }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Shows the thread from an ancestor of the focused comment so that more parent context is visible. */
    public void changeToSingleThreadMode(int commentId) {
        isSingleCommentThreadMode = true;
        mSingleCommentId = commentId;
        mSingleCommentParentId = 0;
        refresh(false, true);
    }

    public void changeToNormalThreadMode() {
        isSingleCommentThreadMode = false;
        mSingleCommentId = null;
        mSingleCommentParentId = null;
        refresh(false, true);
    }

    public void scrollToAdjacentTopLevelComment(boolean forward) {
        RecyclerView list = mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView;
        if (mCommentsAdapter == null || list == null || list.getLayoutManager() == null) {
            return;
        }
        LinearLayoutManager layout = (LinearLayoutManager) list.getLayoutManager();
        int first = layout.findFirstVisibleItemPosition();
        if (first != RecyclerView.NO_POSITION) {
            int postRows = mCommentsRecyclerView == null ? mPostAdapter.getItemCount() : 0;
            scrollToCommentPosition(mCommentsAdapter.getAdjacentTopLevelPosition(first - postRows, forward));
        }
    }

    public boolean scrollToComment(int commentId) {
        return mCommentsAdapter != null && scrollToCommentPosition(mCommentsAdapter.getCommentAdapterPosition(commentId));
    }

    private boolean scrollToCommentPosition(int adapterPosition) {
        RecyclerView list = mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView;
        if (adapterPosition == RecyclerView.NO_POSITION || list == null || list.getLayoutManager() == null) {
            return false;
        }
        int postRows = mCommentsRecyclerView == null ? mPostAdapter.getItemCount() : 0;
        mSmoothScroller.setTargetPosition(adapterPosition + postRows);
        mIsSmoothScrolling = true;
        list.getLayoutManager().startSmoothScroll(mSmoothScroller);
        return true;
    }

    public void delayTransition() {
        TransitionManager.beginDelayedTransition((mCommentsRecyclerView == null ? mRecyclerView : mCommentsRecyclerView), new AutoTransition());
    }

    @Subscribe
    public void onPostChanged(PostChangedEvent event) {
        if (mPost == null || mPost.getId() != event.post.getId()) {
            return;
        }
        int newComments = mPost.getNewComments();
        mPost.update(event.post);
        mPost.setNewComments(newComments);
        if (mPostAdapter != null) {
            mPostAdapter.showChange();
        }
        setupMenu();
    }

    @Subscribe
    public void onBlockChanged(BlockChangedEvent event) {
        // Another screen on top of this one can also have blocked somebody.
        if (event.isBlocked && isResumed() && mPost != null && event.block.covers(mPost)) {
            activity.finish();
        }
    }

    private void refreshAdapter(RecyclerView recyclerView) {
        RecyclerView.Adapter<?> adapter = recyclerView.getAdapter();
        int previousPosition = -1;
        if (recyclerView.getLayoutManager() != null) {
            previousPosition = ((LinearLayoutManagerBugFixed) recyclerView.getLayoutManager()).findFirstVisibleItemPosition();
        }

        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        recyclerView.setAdapter(null);
        recyclerView.setLayoutManager(null);
        recyclerView.setAdapter(adapter);
        recyclerView.setLayoutManager(layoutManager);

        if (previousPosition > 0) {
            recyclerView.scrollToPosition(previousPosition);
        }
    }

    @Subscribe
    public void onChangeNetworkStatusEvent(ChangeNetworkStatusEvent changeNetworkStatusEvent) {
        updatePostSettings();
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        activity = (ViewPostDetailActivity) context;
    }

    private void applyTheme() {
        mSwipeRefreshLayout.setProgressBackgroundColorSchemeColor(mCustomThemeWrapper.getCircularProgressBarBackground());
        mSwipeRefreshLayout.setColorSchemeColors(mCustomThemeWrapper.getColorAccent());
        mFetchPostInfoTextView.setTextColor(mCustomThemeWrapper.getSecondaryTextColor());
        if (activity.typeface != null) {
            mFetchPostInfoTextView.setTypeface(activity.contentTypeface);
        }
    }

}
