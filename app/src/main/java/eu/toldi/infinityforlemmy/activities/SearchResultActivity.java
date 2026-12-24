package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.databinding.ActivityFeedBinding;
import eu.toldi.infinityforlemmy.fragments.CommentsListingFragment;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.fragments.SubredditListingFragment;
import eu.toldi.infinityforlemmy.fragments.UserListingFragment;
import eu.toldi.infinityforlemmy.navigation.FeedAction;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.recentsearchquery.RecentSearchQuery;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The posts, communities, users and comments that a search found. */
public class SearchResultActivity extends FeedActivity {

    static final String EXTRA_QUERY = "EQ";

    private String query;
    /** Where to search; null for everywhere. */
    @Nullable
    private String communityFullName;
    /** Whose posts and comments to search; null for everyone's. */
    @Nullable
    private String userFullName;
    private int userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        showScreen(ActivityFeedBinding.inflate(getLayoutInflater()).getRoot());

        query = getIntent().getStringExtra(EXTRA_QUERY);
        communityFullName = getIntent().getStringExtra(SearchActivity.EXTRA_COMMUNITY_FULL_NAME);
        userFullName = getIntent().getStringExtra(SearchActivity.EXTRA_USER_FULL_NAME);
        userId = getIntent().getIntExtra(SearchActivity.EXTRA_USER_ID, 0);
        setTitle(query);
        showPages(this::createPage, R.string.posts, R.string.communities, R.string.users, R.string.comments);
        if (savedInstanceState == null) {
            pages.setCurrentItem(Integer.parseInt(
                    mSharedPreferences.getString(SharedPreferencesUtils.DEFAULT_SEARCH_RESULT_TAB, "0")), false);
            if (mAccountName != null && mSharedPreferences.getBoolean(SharedPreferencesUtils.ENABLE_SEARCH_HISTORY, true)) {
                mExecutor.execute(() -> mRedditDataRoomDatabase.recentSearchQueryDao()
                        .remember(new RecentSearchQuery(mAccountName, query)));
            }
        }
    }

    private Fragment createPage(int position) {
        if (position == 0) {
            return PostFragment.newInstance(PostFeed.search(query, communityFullName, userId));
        }
        Fragment page;
        Bundle arguments = new Bundle();
        if (position == 1) {
            page = new SubredditListingFragment();
            arguments.putString(SubredditListingFragment.EXTRA_QUERY, query);
        } else if (position == 2) {
            page = new UserListingFragment();
            arguments.putString(UserListingFragment.EXTRA_QUERY, query);
        } else {
            page = new CommentsListingFragment();
            arguments.putString(CommentsListingFragment.EXTRA_SEARCH_QUERY, query);
            arguments.putString(CommentsListingFragment.EXTRA_SEARCH_COMMUNITY, communityFullName);
            arguments.putInt(CommentsListingFragment.EXTRA_SEARCH_CREATOR_ID, userId);
        }
        page.setArguments(arguments);
        return page;
    }

    /** Another search in the same place. */
    @NonNull
    @Override
    protected Intent getSearchIntent() {
        return super.getSearchIntent()
                .putExtra(SearchActivity.EXTRA_QUERY, query)
                .putExtra(SearchActivity.EXTRA_COMMUNITY_FULL_NAME, communityFullName)
                .putExtra(SearchActivity.EXTRA_USER_FULL_NAME, userFullName)
                .putExtra(SearchActivity.EXTRA_USER_ID, userId);
    }

    @Override
    public void run(@NonNull FeedAction action) {
        super.run(action);
        if (action == FeedAction.SEARCH) {
            // The next results take the place of these.
            finish();
        }
    }
}
