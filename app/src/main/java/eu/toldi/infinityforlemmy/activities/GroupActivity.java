package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customviews.DeleteGroupDialog;
import eu.toldi.infinityforlemmy.databinding.ActivityFeedBinding;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.groups.CommunityGroup;
import eu.toldi.infinityforlemmy.post.PostFeed;

/** The posts of a group of communities. */
public class GroupActivity extends FeedActivity {

    private static final String EXTRA_GROUP_ID = "group";

    /** Null until it is read from the database. */
    @Nullable
    private CommunityGroup group;

    public static Intent intent(Context context, String groupId) {
        return new Intent(context, GroupActivity.class).putExtra(EXTRA_GROUP_ID, groupId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        showScreen(ActivityFeedBinding.inflate(getLayoutInflater()).getRoot());

        String id = getIntent().getStringExtra(EXTRA_GROUP_ID);
        showPages(position -> PostFragment.newInstance(PostFeed.group(id)), R.string.posts);
        mRedditDataRoomDatabase.communityGroupDao().observe(mAccountName == null ? "-" : mAccountName, id)
                .observe(this, this::showGroup);
    }

    private void showGroup(@Nullable CommunityGroup changed) {
        if (changed == null) {
            // It was deleted.
            finish();
            return;
        }
        boolean hasOtherCommunities = group != null && !group.communities.equals(changed.communities);
        group = changed;
        setTitle(changed.name);
        if (hasOtherCommunities) {
            refresh();
        }
    }

    @Override
    protected int getMenu() {
        return R.menu.group_activity;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.edit_group && group != null) {
            startActivity(EditGroupActivity.edit(this, group.id));
        } else if (itemId == R.id.delete_group && group != null) {
            DeleteGroupDialog.show(this, mExecutor, mRedditDataRoomDatabase, group);
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }
}
