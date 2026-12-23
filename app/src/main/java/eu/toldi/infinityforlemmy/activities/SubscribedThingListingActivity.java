package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.concurrent.Executor;

import javax.inject.Inject;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.asynctasks.DeleteMultiredditInDatabase;
import eu.toldi.infinityforlemmy.fragments.MultiRedditListingFragment;
import eu.toldi.infinityforlemmy.fragments.SubscribedSubredditsListingFragment;
import eu.toldi.infinityforlemmy.fragments.ThingListFragment;
import eu.toldi.infinityforlemmy.multireddit.MultiReddit;

/** The communities that the current account follows, and its groups of communities. */
public class SubscribedThingListingActivity extends ThingListActivity implements RecyclerViewContentScrollingInterface {
    public static final String EXTRA_SHOW_MULTIREDDITS = "ESM";
    private static final int GROUPS = 1;

    @Inject
    RedditDataRoomDatabase mRedditDataRoomDatabase;
    @Inject
    Executor mExecutor;

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return new int[]{R.string.communities, R.string.multi_reddits};
    }

    @Override
    ThingListFragment<?> createList(int position) {
        return position == GROUPS ? new MultiRedditListingFragment() : SubscribedSubredditsListingFragment.of(accountName);
    }

    @Override
    int getMenu() {
        return R.menu.subscribed_thing_listing_activity;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding.fabSubscribedThingListingActivity.setOnClickListener(view ->
                startActivity(new Intent(this, CreateMultiRedditActivity.class)));
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_SHOW_MULTIREDDITS, false)) {
            binding.viewPagerSubscribedThingListingActivity.setCurrentItem(GROUPS, false);
        }
    }

    @Override
    void onListSelected(int position) {
        if (position == GROUPS) {
            binding.fabSubscribedThingListingActivity.show();
        } else {
            binding.fabSubscribedThingListingActivity.hide();
        }
    }

    @Override
    public void contentScrollUp() {
        onListSelected(binding.viewPagerSubscribedThingListingActivity.getCurrentItem());
    }

    @Override
    public void contentScrollDown() {
        binding.fabSubscribedThingListingActivity.hide();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        super.onCreateOptionsMenu(menu);
        menu.findItem(R.id.action_create_community_subscribed_thing_listing_activity).setVisible(accountName != null);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_explore_communities_subscribed_thing_listing_activity) {
            startActivity(new Intent(this, CommunityBrowserActivity.class));
            return true;
        } else if (item.getItemId() == R.id.action_create_community_subscribed_thing_listing_activity) {
            startActivity(CommunityEditorActivity.create(this));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public void deleteMultiReddit(MultiReddit multiReddit) {
        new MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.delete)
                .setMessage(R.string.delete_multi_reddit_dialog_message)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        DeleteMultiredditInDatabase.deleteMultiredditInDatabase(mExecutor, new Handler(), mRedditDataRoomDatabase,
                                multiReddit.getOwner(), multiReddit.getPath(),
                                () -> Toast.makeText(this, R.string.delete_multi_reddit_success, Toast.LENGTH_SHORT).show()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
