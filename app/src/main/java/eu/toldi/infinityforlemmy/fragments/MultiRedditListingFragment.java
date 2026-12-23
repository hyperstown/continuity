package eu.toldi.infinityforlemmy.fragments;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import java.util.List;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.MultiredditSelectionActivity;
import eu.toldi.infinityforlemmy.activities.ViewMultiRedditDetailActivity;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.bottomsheetfragments.MultiRedditOptionsBottomSheetFragment;
import eu.toldi.infinityforlemmy.multireddit.MultiReddit;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The current account's groups of communities, to open them or to pick one. */
public class MultiRedditListingFragment extends ThingListFragment<MultiReddit> {

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    /** Lemmy knows no groups. They are only on this device. */
    @Nullable
    @Override
    String getSyncedAccount() {
        return null;
    }

    @Override
    LiveData<List<MultiReddit>> find(String query) {
        return database.multiRedditDao().getAllMultiRedditsWithSearchQuery(
                currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "-"), query);
    }

    @Override
    int getEmptyText() {
        return R.string.no_multi_reddits;
    }

    @Override
    ThingListAdapter<MultiReddit> createAdapter() {
        return new ThingListAdapter<>(activity, theme, theme.getPrimaryTextColor(), null, new ThingListAdapter.Content<>() {
            @Override
            public Object getId(MultiReddit group) {
                return group.getPath();
            }

            @Override
            public String getName(MultiReddit group) {
                return group.getDisplayName();
            }

            @Override
            public String getDetail(MultiReddit group) {
                return group.getDescription();
            }

            @Override
            public String getIconUrl(MultiReddit group) {
                return group.getIconUrl();
            }

            @Override
            public boolean isFavorite(MultiReddit group) {
                return group.isFavorite();
            }

            @Override
            public void onButton(MultiReddit group) {
                executor.execute(() -> database.multiRedditDao().setFavorite(group.getPath(), group.getOwner(), !group.isFavorite()));
            }

            @Override
            public void onOpen(@Nullable MultiReddit group) {
                if (activity instanceof MultiredditSelectionActivity) {
                    ((MultiredditSelectionActivity) activity).getSelectedMultireddit(group);
                } else {
                    startActivity(new Intent(activity, ViewMultiRedditDetailActivity.class)
                            .putExtra(ViewMultiRedditDetailActivity.EXTRA_MULTIREDDIT_DATA, group));
                }
            }

            @Override
            public void onLongPress(MultiReddit group) {
                if (!(activity instanceof MultiredditSelectionActivity)) {
                    MultiRedditOptionsBottomSheetFragment options = new MultiRedditOptionsBottomSheetFragment();
                    Bundle arguments = new Bundle();
                    arguments.putParcelable(MultiRedditOptionsBottomSheetFragment.EXTRA_MULTI_REDDIT, group);
                    options.setArguments(arguments);
                    options.show(activity.getSupportFragmentManager(), options.getTag());
                }
            }
        });
    }
}
