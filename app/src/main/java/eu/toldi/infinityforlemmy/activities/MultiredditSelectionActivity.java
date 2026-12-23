package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.fragments.MultiRedditListingFragment;
import eu.toldi.infinityforlemmy.multireddit.MultiReddit;

/** Picks one of the groups of communities. */
public class MultiredditSelectionActivity extends ThingListActivity {
    public static final String EXTRA_RETURN_MULTIREDDIT = "ERM";

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return new int[]{R.string.multi_reddits};
    }

    @Override
    MultiRedditListingFragment createList(int position) {
        return new MultiRedditListingFragment();
    }

    public void getSelectedMultireddit(MultiReddit group) {
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_RETURN_MULTIREDDIT, group));
        finish();
    }
}
