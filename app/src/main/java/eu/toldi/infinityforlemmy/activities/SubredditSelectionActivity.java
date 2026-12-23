package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.fragments.SubscribedSubredditsListingFragment;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;

/** Picks one of the communities that an account follows, or any other through a search. */
public class SubredditSelectionActivity extends ThingListActivity {
    /** The account whose communities are offered; the current one if there is none. */
    public static final String EXTRA_SPECIFIED_ACCOUNT = "ESA";
    /** Whether "all communities" can be picked too. */
    public static final String EXTRA_EXTRA_CLEAR_SELECTION = "EECS";
    /** The community that was picked; none stands for all communities. */
    public static final String EXTRA_RETURN_COMMUNITY_DATA = "ERCD";

    private static final int SUBREDDIT_SEARCH_REQUEST_CODE = 0;

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return new int[]{R.string.communities};
    }

    @Override
    SubscribedSubredditsListingFragment createList(int position) {
        Account account = getIntent().getParcelableExtra(EXTRA_SPECIFIED_ACCOUNT);
        String name = account == null ? accountName : account.getAccessToken() == null ? null : account.getAccountName();
        return SubscribedSubredditsListingFragment.selection(name, getIntent().getBooleanExtra(EXTRA_EXTRA_CLEAR_SELECTION, false));
    }

    @Override
    int getMenu() {
        return R.menu.subreddit_selection_activity;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_search_subreddit_selection_activity) {
            Intent intent = new Intent(this, SearchActivity.class);
            intent.putExtra(SearchActivity.EXTRA_SEARCH_ONLY_SUBREDDITS, true);
            startActivityForResult(intent, SUBREDDIT_SEARCH_REQUEST_CODE);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public void getSelectedSubreddit(@Nullable SubscribedSubredditData community) {
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_RETURN_COMMUNITY_DATA, community));
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SUBREDDIT_SEARCH_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            getSelectedSubreddit(data.getParcelableExtra(SearchActivity.EXTRA_RETURN_SUBREDDIT_NAME));
        }
    }
}
