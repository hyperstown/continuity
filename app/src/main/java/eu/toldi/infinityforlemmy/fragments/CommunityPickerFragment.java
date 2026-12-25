package eu.toldi.infinityforlemmy.fragments;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.CommunityPickerActivity;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The communities to pick from: picked ones that the current account does not follow, then the ones it follows. */
public class CommunityPickerFragment extends ThingListFragment<CommunityPickerFragment.Option> {

    static final class Option {
        private final String fullName;
        private final String title;
        @Nullable
        private final String iconUrl;
        private final boolean isPicked;

        private Option(String fullName, String title, @Nullable String iconUrl, boolean isPicked) {
            this.fullName = fullName;
            this.title = title;
            this.iconUrl = iconUrl;
            this.isPicked = isPicked;
        }
    }

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Nullable
    @Override
    String getSyncedAccount() {
        return currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
    }

    @Override
    LiveData<List<Option>> find(String query) {
        LiveData<Set<String>> picked = ((CommunityPickerActivity) activity).getPicked();
        LiveData<List<SubscribedSubredditData>> followed = database.subscribedSubredditDao().getAllSubscribedSubredditsWithSearchQuery(
                currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "-"), query);
        MediatorLiveData<List<Option>> options = new MediatorLiveData<>();
        options.addSource(followed, communities -> options.setValue(list(communities, picked.getValue(), query)));
        options.addSource(picked, names -> {
            if (followed.getValue() != null) {
                options.setValue(list(followed.getValue(), names, query));
            }
        });
        return options;
    }

    @NonNull
    private static List<Option> list(List<SubscribedSubredditData> followed, Set<String> picked, String query) {
        List<Option> options = new ArrayList<>();
        for (String name : picked) {
            if (name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)) && !isIn(followed, name)) {
                options.add(new Option(name, LemmyUtils.splitFullName(name)[0], null, true));
            }
        }
        for (SubscribedSubredditData community : followed) {
            String fullName = community.getQualified_name();
            options.add(new Option(fullName, community.getName(), community.getIconUrl(), picked.contains(fullName)));
        }
        return options;
    }

    private static boolean isIn(List<SubscribedSubredditData> communities, String fullName) {
        for (SubscribedSubredditData community : communities) {
            if (fullName.equalsIgnoreCase(community.getQualified_name())) {
                return true;
            }
        }
        return false;
    }

    @Override
    int getEmptyText() {
        return R.string.no_communities;
    }

    @Override
    ThingListAdapter<Option> createAdapter() {
        return new ThingListAdapter<>(activity, theme, theme.getPrimaryTextColor(), null, new ThingListAdapter.Content<>() {
            @Override
            public Object getId(Option community) {
                return community.fullName.toLowerCase(Locale.ROOT);
            }

            @Override
            public String getName(Option community) {
                return community.title;
            }

            @Override
            public String getDetail(Option community) {
                return community.fullName;
            }

            @Override
            public String getIconUrl(Option community) {
                return community.iconUrl;
            }

            @Override
            public int getButtonIcon(Option community) {
                return community.isPicked ? R.drawable.ic_round_check_circle_day_night_24dp : R.drawable.ic_outline_add_circle_outline_24dp;
            }

            @Override
            public int getButtonText(Option community) {
                return community.isPicked ? R.string.deselect_community : R.string.select_community;
            }

            @Override
            public int getButtonColor() {
                return theme.getColorAccent();
            }

            @Override
            public void onButton(Option community) {
                ((CommunityPickerActivity) activity).toggle(community.fullName);
            }

            @Override
            public void onOpen(@Nullable Option community) {
                if (community != null) {
                    onButton(community);
                }
            }
        });
    }
}
