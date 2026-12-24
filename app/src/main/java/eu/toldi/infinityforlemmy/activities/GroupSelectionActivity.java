package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.fragments.GroupListingFragment;
import eu.toldi.infinityforlemmy.groups.CommunityGroup;

/** Picks one of the groups of communities, or makes a new one first. */
public class GroupSelectionActivity extends ThingListActivity {
    /** The id of the group, see {@link CommunityGroup#id}. */
    public static final String EXTRA_RETURN_ID = "id";
    public static final String EXTRA_RETURN_NAME = "name";

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return new int[]{R.string.multi_reddits};
    }

    @Override
    GroupListingFragment createList(int position) {
        return new GroupListingFragment();
    }

    @Override
    void onListSelected(int position) {
        binding.fabSubscribedThingListingActivity.setOnClickListener(view -> startActivity(EditGroupActivity.create(this)));
        binding.fabSubscribedThingListingActivity.show();
    }

    public void select(CommunityGroup group) {
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_RETURN_ID, group.id).putExtra(EXTRA_RETURN_NAME, group.name));
        finish();
    }
}
