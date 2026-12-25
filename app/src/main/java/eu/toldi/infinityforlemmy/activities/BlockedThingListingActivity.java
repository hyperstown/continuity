package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.IntentCompat;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.blocks.BlockDialog;
import eu.toldi.infinityforlemmy.fragments.BlockListFragment;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.user.UserData;
import eu.toldi.infinityforlemmy.user.UserSource;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The communities, people and instances that the current account has blocked, and a button to block more by their names. */
public class BlockedThingListingActivity extends ThingListActivity implements RecyclerViewContentScrollingInterface {
    private static final Block.Kind[] KINDS = {Block.Kind.COMMUNITY, Block.Kind.USER, Block.Kind.INSTANCE};

    @Inject
    @Named("no_oauth")
    RetrofitHolder retrofit;
    @Inject
    RedditDataRoomDatabase database;

    private final ActivityResultLauncher<Intent> picker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    block(result.getData());
                }
            });

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return new int[]{R.string.communities, R.string.users, R.string.instances};
    }

    @Override
    BlockListFragment createList(int position) {
        return BlockListFragment.of(KINDS[position]);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding.fabSubscribedThingListingActivity.setOnClickListener(view -> pick());
    }

    private Block.Kind getKind() {
        return KINDS[binding.viewPagerSubscribedThingListingActivity.getCurrentItem()];
    }

    @Override
    void onListSelected(int position) {
        FloatingActionButton button = binding.fabSubscribedThingListingActivity;
        button.setContentDescription(getString(BlockDialog.getTitle(KINDS[position])));
        button.show();
    }

    @Override
    public void contentScrollUp() {
        binding.fabSubscribedThingListingActivity.show();
    }

    @Override
    public void contentScrollDown() {
        binding.fabSubscribedThingListingActivity.hide();
    }

    private void pick() {
        switch (getKind()) {
            case COMMUNITY:
                picker.launch(SearchActivity.pick(this, SearchActivity.Pick.COMMUNITY));
                break;
            case USER:
                picker.launch(SearchActivity.pick(this, SearchActivity.Pick.PERSON));
                break;
            default:
                picker.launch(LinkedInstancesActivity.pick(this));
        }
    }

    private void block(Intent picked) {
        SubscribedSubredditData community = IntentCompat.getParcelableExtra(picked, SearchActivity.RESULT_COMMUNITY,
                SubscribedSubredditData.class);
        List<String> people = picked.getStringArrayListExtra(SearchActivity.RESULT_NAMES);
        if (community != null) {
            ask(new Block(accountName, Block.Kind.COMMUNITY, community.getId(), community.getName(), community.getQualified_name(),
                    community.getIconUrl()));
        } else if (people != null) {
            blockPerson(people.get(0));
        } else {
            ask(new Block(accountName, Block.Kind.INSTANCE, picked.getIntExtra(LinkedInstancesActivity.RESULT_ID, 0), null,
                    picked.getStringExtra(LinkedInstancesActivity.RESULT_DOMAIN), null));
        }
    }

    private void blockPerson(String fullName) {
        new UserSource(database, retrofit.getRetrofit(), getAccessToken(), fullName).load(new ApiCall.Listener<>() {
            @Override
            public void onSuccess(UserData person) {
                if (!isFinishing() && !isDestroyed()) {
                    ask(Block.of(accountName, person));
                }
            }

            @Override
            public void onFailure(LoadFailure failure) {
                applySnackBarTheme(Snackbar.make(binding.getRoot(), failure.describe(BlockedThingListingActivity.this),
                        Snackbar.LENGTH_LONG)).setAction(R.string.retry, view -> blockPerson(fullName)).show();
            }
        });
    }

    private void ask(Block block) {
        BlockDialog.show(this, database, retrofit.getRetrofit(), getAccessToken(), block);
    }

    private String getAccessToken() {
        return mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
    }
}
