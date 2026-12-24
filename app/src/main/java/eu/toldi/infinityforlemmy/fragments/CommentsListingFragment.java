package eu.toldi.infinityforlemmy.fragments;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.util.HashSet;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.adapters.ListingAdapter;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.ListingViewModel;
import eu.toldi.infinityforlemmy.bottomsheetfragments.CommentMenuBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.SortTypeBottomSheetFragment;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.comment.CommentActions;
import eu.toldi.infinityforlemmy.comment.CommentSettings;
import eu.toldi.infinityforlemmy.comment.row.CommentListAdapter;
import eu.toldi.infinityforlemmy.comment.row.CommentRow;
import eu.toldi.infinityforlemmy.comment.row.CommentRows;
import eu.toldi.infinityforlemmy.comment.row.ListedComment;
import eu.toldi.infinityforlemmy.customviews.SwipeActions;
import eu.toldi.infinityforlemmy.events.CommentChangedEvent;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.post.PostPageModel;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** Comments outside their posts: somebody's, the account's saved or voted ones, or the results of a search. */
public class CommentsListingFragment extends ListingFragment<ListedComment>
        implements CommentRows.Listener, CommentMenuBottomSheetFragment.Host {
    /** The full name of the person whose comments to show. */
    public static final String EXTRA_USERNAME = "EN";
    public static final String EXTRA_SEARCH_QUERY = "ESQ";
    /** In a search: the community to search in, as name@host. */
    public static final String EXTRA_SEARCH_COMMUNITY = "ESC";
    /** In a search: the id of the person whose comments to search. */
    public static final String EXTRA_SEARCH_CREATOR_ID = "ESCI";
    /** Which of the account's lists to show: {@link PostFeed#SAVED}, {@link PostFeed#UPVOTED} or {@link PostFeed#DOWNVOTED}. */
    public static final String EXTRA_ACCOUNT_LIST = "list";

    private static final int PAGE_SIZE = 25;

    @Inject
    @Named("default")
    SharedPreferences preferences;
    private CommentActions actions;
    private CommentListAdapter adapter;
    private SwipeActions swipeActions;

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        actions = new CommentActions(activity);
        View view = super.onCreateView(inflater, container, savedInstanceState);
        swipeActions = new SwipeActions(binding.recyclerViewListingFragment, preferences, theme, false, new SwipeActions.Target() {
            @Override
            public boolean canSwipe(RecyclerView.ViewHolder holder) {
                return holder instanceof CommentRow;
            }

            @Override
            public void run(RecyclerView.ViewHolder holder, int action) {
                ((CommentRow) holder).runSwipeAction(action);
            }
        });
        EventBus.getDefault().register(this);
        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        swipeActions.readSettings(preferences);
        swipeActions.setEnabled(preferences.getBoolean(SharedPreferencesUtils.ENABLE_SWIPE_ACTION, false));
        if (!readSettings().equals(adapter.getRows().getSettings())) {
            rebuildRows();
        }
    }

    private CommentSettings readSettings() {
        return CommentSettings.read(activity, preferences, currentAccount);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        EventBus.getDefault().unregister(this);
    }

    @Subscribe
    public void onCommentChanged(CommentChangedEvent event) {
        adapter.show(event.comment);
    }

    private boolean isSearch() {
        return getArguments().getString(EXTRA_SEARCH_QUERY) != null;
    }

    private boolean isAccountList() {
        return getArguments().getString(EXTRA_ACCOUNT_LIST) != null;
    }

    @Override
    ListingViewModel<ListedComment> createModel(SortType sortType) {
        return ListingViewModel.of(this, request(retrofit.getRetrofit().create(LemmyAPI.class), getArguments(), accessToken),
                "comments", view -> new ListedComment(Comment.read(view)), sortType);
    }

    private static ListingViewModel.Request request(LemmyAPI api, Bundle arguments, @Nullable String accessToken) {
        String list = arguments.getString(EXTRA_ACCOUNT_LIST);
        if (list != null) {
            return (sort, page) -> api.getAccountComments("All", sort, page, PAGE_SIZE, list.equals(PostFeed.SAVED) ? true : null,
                    list.equals(PostFeed.UPVOTED) ? true : null, list.equals(PostFeed.DOWNVOTED) ? true : null, accessToken);
        }
        String query = arguments.getString(EXTRA_SEARCH_QUERY);
        if (query != null) {
            String community = arguments.getString(EXTRA_SEARCH_COMMUNITY);
            int creatorId = arguments.getInt(EXTRA_SEARCH_CREATOR_ID);
            return (sort, page) -> api.search(query, null, community, creatorId == 0 ? null : creatorId, "Comments", sort,
                    "All", page, PAGE_SIZE, accessToken);
        }
        String username = arguments.getString(EXTRA_USERNAME);
        return (sort, page) -> api.getUserComments(username, sort, page, PAGE_SIZE, accessToken);
    }

    @Override
    ListingAdapter<ListedComment, ?> createAdapter(Runnable retryLoadingMore) {
        CommentRows.Place place = isSearch() || isAccountList() ? CommentRows.Place.LIST : CommentRows.Place.PERSON;
        adapter = new CommentListAdapter(
                new CommentRows(activity, Glide.with(this), actions, place, readSettings(), new HashSet<>(), this), retryLoadingMore);
        return adapter;
    }

    // What the rows and the menu ask for

    @Override
    public void open(@NonNull Comment comment) {
        startActivity(ViewPostDetailActivity.intent(activity, comment));
    }

    @Override
    public void openMenu(@NonNull Comment comment) {
        CommentMenuBottomSheetFragment.show(this, comment);
    }

    @Override
    public void toggle(@NonNull Comment comment) {
        // There is nothing below a comment in a list.
    }

    @NonNull
    @Override
    public CommentActions getCommentActions() {
        return actions;
    }

    @Nullable
    @Override
    public PostPageModel getDiscussion() {
        return null;
    }

    @Nullable
    @Override
    public Comment findComment(int id) {
        return adapter.find(id);
    }

    /** Saved and voted comments are always sorted by time: their screens offer no choice. */
    @Nullable
    @Override
    String getSortTypeKey() {
        return isSearch() ? SharedPreferencesUtils.SORT_TYPE_SEARCH_COMMENT
                : isAccountList() ? null : SharedPreferencesUtils.SORT_TYPE_USER_COMMENT;
    }

    @Override
    SortType.Type getDefaultSortType() {
        return isSearch() ? SortType.Type.TOP_ALL : SortType.Type.NEW;
    }

    @Override
    SortTypeBottomSheetFragment.Choice getSortTypeChoice() {
        return isSearch() ? SortTypeBottomSheetFragment.Choice.FEED : SortTypeBottomSheetFragment.Choice.PERSON;
    }

    @Override
    int getEmptyText() {
        return R.string.no_comments;
    }

    @Override
    int getFailureText() {
        return R.string.load_comments_failed;
    }
}
