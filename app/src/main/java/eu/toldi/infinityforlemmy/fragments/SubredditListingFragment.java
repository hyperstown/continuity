package eu.toldi.infinityforlemmy.fragments;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.activities.SearchSubredditsResultActivity;
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity;
import eu.toldi.infinityforlemmy.adapters.ListingAdapter;
import eu.toldi.infinityforlemmy.adapters.SubredditListingRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.ListingViewModel;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.subreddit.CommunitySubscription;
import eu.toldi.infinityforlemmy.subreddit.ParseSubredditData;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;
import eu.toldi.infinityforlemmy.subreddit.SubredditWithSelection;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The communities found by a search, or all that the instance knows. */
public class SubredditListingFragment extends ListingFragment<SubredditData> {
    /** What to search for; without it the list shows the communities of {@link #EXTRA_LISTING}. */
    public static final String EXTRA_QUERY = "EQ";
    /** One of Lemmy's listing types: Local, All or Subscribed. */
    public static final String EXTRA_LISTING = "EL";
    /** How to sort the communities of a listing at first, as one of {@link SortType.Type#value}. */
    public static final String EXTRA_LISTING_SORT = "ELS";
    /** Whether a tap hands the community to {@link SearchSubredditsResultActivity} instead of opening it. */
    public static final String EXTRA_IS_GETTING_SUBREDDIT_INFO = "EIGSI";
    public static final String EXTRA_IS_MULTI_SELECTION = "EIMS";

    @Inject
    @Named("default")
    SharedPreferences preferences;
    @Inject
    @Named("nsfw_and_spoiler")
    SharedPreferences nsfwPreferences;
    @Inject
    RedditDataRoomDatabase database;
    @Inject
    Executor executor;
    private SubredditListingRecyclerViewAdapter adapter;

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        database.subscribedSubredditDao().getAllSubscribedSubredditsWithSearchQuery(accountName == null ? "-" : accountName, "")
                .observe(getViewLifecycleOwner(), subscriptions -> {
                    Set<String> names = new HashSet<>();
                    for (SubscribedSubredditData subscription : subscriptions) {
                        names.add(subscription.getQualified_name().toLowerCase(Locale.ROOT));
                    }
                    adapter.setSubscriptions(names);
                });
        return view;
    }

    @Override
    ListingViewModel<SubredditData> createModel(SortType sortType) {
        LemmyAPI api = retrofit.getRetrofit().create(LemmyAPI.class);
        String query = getArguments().getString(EXTRA_QUERY);
        String listing = getArguments().getString(EXTRA_LISTING);
        String token = accessToken;
        String account = accountName;
        RedditDataRoomDatabase subscriptions = database;
        boolean nsfw = SharedPreferencesUtils.isNsfwAllowed(preferences, nsfwPreferences, accountName);
        return ListingViewModel.of(this, (sort, page) -> query == null ? api.listCommunities(listing, sort, page, 25, token)
                : api.search(query, null, null, null, "Communities", sort, "All", page, 25, token), "communities", view -> {
            SubredditData community = ParseSubredditData.parseSubredditData(view, nsfw);
            if (community != null) {
                CommunitySubscription.settle(subscriptions, account, community);
            }
            return community;
        }, sortType);
    }

    @Override
    ListingAdapter<SubredditData, ?> createAdapter(Runnable retryLoadingMore) {
        adapter = new SubredditListingRecyclerViewAdapter(activity, theme, getArguments().getBoolean(EXTRA_IS_MULTI_SELECTION),
                new SubredditListingRecyclerViewAdapter.Callback() {
                    @Override
                    public void onSelected(SubredditData community) {
                        if (getArguments().getBoolean(EXTRA_IS_GETTING_SUBREDDIT_INFO)) {
                            ((SearchSubredditsResultActivity) activity).getSelectedSubreddit(community);
                        } else {
                            activity.startActivity(ViewSubredditDetailActivity.intent(activity, community.getFullName()));
                        }
                    }

                    @Override
                    public void onSubscriptionToggled(SubredditData community, boolean subscribe) {
                        changeSubscription(community, subscribe);
                    }
                }, getFailureText(), retryLoadingMore);
        return adapter;
    }

    /** The row follows the list of subscriptions on this device, see {@link #onCreateView}. */
    private void changeSubscription(SubredditData community, boolean subscribe) {
        CommunitySubscription.change(executor, database, retrofit.getRetrofit(), accessToken, accountName, community, subscribe,
                new CommunitySubscription.Listener() {
                    @Override
                    public void onChanged(CommunitySubscription.State state) {
                        Toast.makeText(activity, state == CommunitySubscription.State.PENDING ? R.string.subscription_pending
                                : state == CommunitySubscription.State.SUBSCRIBED ? R.string.subscribed
                                : R.string.unsubscribed, Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onFailed(LoadFailure failure) {
                        Toast.makeText(activity, activity.getString(subscribe ? R.string.subscribe_failed : R.string.unsubscribe_failed)
                                + "\n" + failure.describe(activity), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private boolean isSearch() {
        return getArguments().getString(EXTRA_QUERY) != null;
    }

    public ArrayList<SubredditWithSelection> getSelectedSubredditNames() {
        ArrayList<SubredditWithSelection> selected = new ArrayList<>();
        List<SubredditData> communities = adapter == null ? null : adapter.getCurrentList();
        for (int i = 0; communities != null && i < communities.size(); i++) {
            SubredditData community = communities.get(i);
            if (community != null && community.isSelected()) {
                selected.add(new SubredditWithSelection(community.getName(), community.getIconUrl(), community.getFullName()));
            }
        }
        return selected;
    }

    @Nullable
    @Override
    String getSortTypeKey() {
        return isSearch() ? SharedPreferencesUtils.SORT_TYPE_SEARCH_SUBREDDIT : null;
    }

    @Override
    SortType.Type getDefaultSortType() {
        return SortType.Type.read(getArguments().getString(EXTRA_LISTING_SORT), SortType.Type.TOP_ALL);
    }

    @Override
    int getEmptyText() {
        return R.string.no_communities;
    }

    @Override
    int getFailureText() {
        return isSearch() ? R.string.search_communities_error : R.string.load_communities_failed;
    }
}
