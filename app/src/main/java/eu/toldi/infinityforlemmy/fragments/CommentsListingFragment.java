package eu.toldi.infinityforlemmy.fragments;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.adapters.CommentsListingRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.adapters.ListingAdapter;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.ListingViewModel;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.comment.CommentActions;
import eu.toldi.infinityforlemmy.comment.ParseComment;
import eu.toldi.infinityforlemmy.customviews.SwipeActions;
import eu.toldi.infinityforlemmy.events.CommentChangedEvent;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** Comments outside their posts: somebody's, the account's saved or voted ones, or the results of a search. */
public class CommentsListingFragment extends ListingFragment<Comment> {
    /** The full name of the person whose comments to show. */
    public static final String EXTRA_USERNAME = "EN";
    public static final String EXTRA_SEARCH_QUERY = "ESQ";
    /** In a search: the community to search in, as name@host. */
    public static final String EXTRA_SEARCH_COMMUNITY = "ESC";
    /** In a search: the id of the person whose comments to search. */
    public static final String EXTRA_SEARCH_CREATOR_ID = "ESCI";
    public static final String EXTRA_ARE_SAVED_COMMENTS = "EISC";
    /** Shows the comments the account upvoted (above 0) or downvoted (below 0). */
    public static final String EXTRA_VOTE_FILTER = "vote_filter";

    private static final int PAGE_SIZE = 25;

    @Inject
    @Named("default")
    SharedPreferences preferences;
    private CommentsListingRecyclerViewAdapter adapter;

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        new SwipeActions(binding.recyclerViewListingFragment, preferences, theme, false, new SwipeActions.Target() {
            @Override
            public boolean canSwipe(RecyclerView.ViewHolder holder) {
                return holder instanceof CommentsListingRecyclerViewAdapter.CommentViewHolder;
            }

            @Override
            public void run(RecyclerView.ViewHolder holder, int action) {
                adapter.runSwipeAction(holder, action);
            }
        }).setEnabled(preferences.getBoolean(SharedPreferencesUtils.ENABLE_SWIPE_ACTION, false));
        EventBus.getDefault().register(this);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        EventBus.getDefault().unregister(this);
    }

    @Subscribe
    public void onCommentChanged(CommentChangedEvent event) {
        adapter.update(event.comment);
    }

    private boolean isSearch() {
        return getArguments().getString(EXTRA_SEARCH_QUERY) != null;
    }

    private boolean isSavedOrVoted() {
        return getArguments().getBoolean(EXTRA_ARE_SAVED_COMMENTS) || getArguments().getInt(EXTRA_VOTE_FILTER) != 0;
    }

    @Override
    ListingViewModel<Comment> createModel(SortType sortType) {
        return ListingViewModel.of(this, request(retrofit.getRetrofit().create(LemmyAPI.class), getArguments(), accessToken),
                "comments", ParseComment::parseSingleComment, sortType);
    }

    private static ListingViewModel.Request request(LemmyAPI api, Bundle arguments, @Nullable String accessToken) {
        int voteFilter = arguments.getInt(EXTRA_VOTE_FILTER);
        if (voteFilter != 0) {
            return (sort, page) -> api.getVotedComments("All", sort, page, PAGE_SIZE, voteFilter > 0 ? true : null,
                    voteFilter < 0 ? true : null, "Bearer " + accessToken);
        }
        String query = arguments.getString(EXTRA_SEARCH_QUERY);
        if (query != null) {
            String community = arguments.getString(EXTRA_SEARCH_COMMUNITY);
            int creatorId = arguments.getInt(EXTRA_SEARCH_CREATOR_ID);
            return (sort, page) -> api.search(query, null, community, creatorId == 0 ? null : creatorId, "Comments", sort,
                    "All", page, PAGE_SIZE, accessToken);
        }
        String username = arguments.getString(EXTRA_USERNAME);
        boolean areSaved = arguments.getBoolean(EXTRA_ARE_SAVED_COMMENTS);
        return (sort, page) -> api.getUserComments(username, sort, page, PAGE_SIZE, areSaved, accessToken);
    }

    @Override
    ListingAdapter<Comment, ?> createAdapter(Runnable retryLoadingMore) {
        adapter = new CommentsListingRecyclerViewAdapter(activity, theme, preferences,
                new CommentActions(activity, retrofit.getRetrofit(), accessToken), accessToken, accountName,
                currentAccount.getBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, true), isSearch() || isSavedOrVoted(),
                retryLoadingMore);
        return adapter;
    }

    /** Saved and voted comments are always sorted by time: their screens offer no choice. */
    @Nullable
    @Override
    String getSortTypeKey() {
        return isSearch() ? SharedPreferencesUtils.SORT_TYPE_SEARCH_COMMENT
                : isSavedOrVoted() ? null : SharedPreferencesUtils.SORT_TYPE_USER_COMMENT;
    }

    @Override
    SortType.Type getDefaultSortType() {
        return isSearch() ? SortType.Type.TOP_ALL : SortType.Type.NEW;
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
