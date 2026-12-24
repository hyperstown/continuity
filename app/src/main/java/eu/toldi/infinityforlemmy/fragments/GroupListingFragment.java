package eu.toldi.infinityforlemmy.fragments;

import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.EditGroupActivity;
import eu.toldi.infinityforlemmy.activities.GroupActivity;
import eu.toldi.infinityforlemmy.activities.GroupSelectionActivity;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.customviews.DeleteGroupDialog;
import eu.toldi.infinityforlemmy.groups.CommunityGroup;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The current account's groups of communities, to open them or to pick one. */
public class GroupListingFragment extends ThingListFragment<CommunityGroup> {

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
    LiveData<List<CommunityGroup>> find(String query) {
        return database.communityGroupDao().observeAll(currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "-"), query);
    }

    @Override
    int getEmptyText() {
        return R.string.no_multi_reddits;
    }

    @Override
    ThingListAdapter<CommunityGroup> createAdapter() {
        return new ThingListAdapter<>(activity, theme, theme.getPrimaryTextColor(), null, new ThingListAdapter.Content<>() {
            @Override
            public Object getId(CommunityGroup group) {
                return group.id;
            }

            @Override
            public String getName(CommunityGroup group) {
                return group.name;
            }

            @Override
            public String getDetail(CommunityGroup group) {
                return group.description.isEmpty() ? TextUtils.join(", ", group.listCommunities()) : group.description;
            }

            @Override
            public boolean isFavorite(CommunityGroup group) {
                return group.isFavorite;
            }

            @Override
            public void onButton(CommunityGroup group) {
                executor.execute(() -> database.communityGroupDao().setFavorite(group.owner, group.id, !group.isFavorite));
            }

            @Override
            public void onOpen(@Nullable CommunityGroup group) {
                if (group == null) {
                    return;
                }
                if (activity instanceof GroupSelectionActivity) {
                    ((GroupSelectionActivity) activity).select(group);
                } else {
                    startActivity(GroupActivity.intent(activity, group.id));
                }
            }

            @Override
            public void onLongPress(CommunityGroup group) {
                showOptions(group);
            }
        });
    }

    private void showOptions(CommunityGroup group) {
        CharSequence[] options = {getText(R.string.edit_multi_reddit), getText(R.string.delete_multi_reddit)};
        new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                .setTitle(group.name)
                .setItems(options, (dialog, option) -> {
                    if (option == 0) {
                        startActivity(EditGroupActivity.edit(activity, group.id));
                    } else {
                        DeleteGroupDialog.show(activity, executor, database, group);
                    }
                })
                .show();
    }
}
