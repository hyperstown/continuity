package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.fragments.InstanceListFragment;
import eu.toldi.infinityforlemmy.site.LinkedInstance;

/** The instances that the current one knows, to read about them or to pick one. */
public class LinkedInstancesActivity extends ThingListActivity {
    static final String RESULT_DOMAIN = "picked_domain";
    static final String RESULT_ID = "picked_id";
    private static final String EXTRA_PICKS = "picks";
    private static final int BLOCKED = 1;

    /** Has an instance picked, see {@link #RESULT_DOMAIN} and {@link #RESULT_ID}. */
    static Intent pick(Context context) {
        return new Intent(context, LinkedInstancesActivity.class).putExtra(EXTRA_PICKS, true);
    }

    private boolean isPicking() {
        return getIntent().getBooleanExtra(EXTRA_PICKS, false);
    }

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return isPicking() ? new int[]{R.string.instances_linked} : new int[]{R.string.instances_linked, R.string.instances_blocked};
    }

    @Override
    InstanceListFragment createList(int position) {
        return InstanceListFragment.of(position == BLOCKED);
    }

    public void open(LinkedInstance instance) {
        if (isPicking()) {
            setResult(RESULT_OK, new Intent().putExtra(RESULT_DOMAIN, instance.getDomain()).putExtra(RESULT_ID, instance.getId()));
            finish();
        } else {
            startActivity(InstanceInfoActivity.intent(this, instance.getDomain(), instance.getId()));
        }
    }
}
