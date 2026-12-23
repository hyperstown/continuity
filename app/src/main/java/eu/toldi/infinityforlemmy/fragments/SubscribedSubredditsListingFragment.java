package eu.toldi.infinityforlemmy.fragments;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import java.util.List;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.SubredditSelectionActivity;
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;

/** The communities that an account follows, to open them or to pick one. */
public class SubscribedSubredditsListingFragment extends ThingListFragment<SubscribedSubredditData> {
    private static final String ACCOUNT_NAME = "EAN";
    private static final String OFFER_ALL = "EECS";

    /** @param accountName null for the communities that are followed while signed out */
    public static SubscribedSubredditsListingFragment of(@Nullable String accountName) {
        return selection(accountName, false);
    }

    /** @param offerAll whether "all communities" can be picked too */
    public static SubscribedSubredditsListingFragment selection(@Nullable String accountName, boolean offerAll) {
        SubscribedSubredditsListingFragment fragment = new SubscribedSubredditsListingFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ACCOUNT_NAME, accountName);
        arguments.putBoolean(OFFER_ALL, offerAll);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Nullable
    @Override
    String getSyncedAccount() {
        return requireArguments().getString(ACCOUNT_NAME);
    }

    @Override
    LiveData<List<SubscribedSubredditData>> find(String query) {
        String accountName = getSyncedAccount();
        return database.subscribedSubredditDao().getAllSubscribedSubredditsWithSearchQuery(accountName == null ? "-" : accountName, query);
    }

    @Override
    int getEmptyText() {
        return R.string.no_communities;
    }

    @Override
    ThingListAdapter<SubscribedSubredditData> createAdapter() {
        String topRow = requireArguments().getBoolean(OFFER_ALL) ? getString(R.string.all_communities) : null;
        return new ThingListAdapter<>(activity, theme, theme.getPrimaryTextColor(), topRow, new ThingListAdapter.Content<>() {
            @Override
            public Object getId(SubscribedSubredditData community) {
                return community.getId();
            }

            @Override
            public String getName(SubscribedSubredditData community) {
                return community.getName();
            }

            @Override
            public String getDetail(SubscribedSubredditData community) {
                return community.getQualified_name();
            }

            @Override
            public String getIconUrl(SubscribedSubredditData community) {
                return community.getIconUrl();
            }

            @Override
            public boolean isFavorite(SubscribedSubredditData community) {
                return community.isFavorite();
            }

            @Override
            public void onButton(SubscribedSubredditData community) {
                executor.execute(() -> database.subscribedSubredditDao().setFavorite(community.getId(), community.getUsername(),
                        !community.isFavorite()));
            }

            @Override
            public void onOpen(@Nullable SubscribedSubredditData community) {
                if (activity instanceof SubredditSelectionActivity) {
                    ((SubredditSelectionActivity) activity).getSelectedSubreddit(community);
                } else if (community != null) {
                    startActivity(ViewSubredditDetailActivity.intent(activity, community.getQualified_name()));
                }
            }
        });
    }
}
