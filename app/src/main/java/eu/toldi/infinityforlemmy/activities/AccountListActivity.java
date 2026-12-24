package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.databinding.ActivityFeedBinding;
import eu.toldi.infinityforlemmy.fragments.CommentsListingFragment;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.post.PostFeed;

/** What the user saved, voted on or hid. */
public class AccountListActivity extends FeedActivity {

    private static final String EXTRA_LIST = "list";

    private String list;

    /** @param list {@link PostFeed#SAVED}, {@link PostFeed#UPVOTED}, {@link PostFeed#DOWNVOTED} or {@link PostFeed#HIDDEN} */
    public static Intent intent(Context context, String list) {
        return new Intent(context, AccountListActivity.class).putExtra(EXTRA_LIST, list);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        showScreen(ActivityFeedBinding.inflate(getLayoutInflater()).getRoot());

        list = getIntent().getStringExtra(EXTRA_LIST);
        if (PostFeed.HIDDEN.equals(list)) {
            // Comments cannot be hidden.
            setTitle(R.string.hidden_posts);
            showPages(this::createPage, R.string.posts);
        } else {
            setTitle(PostFeed.UPVOTED.equals(list) ? R.string.upvoted
                    : PostFeed.DOWNVOTED.equals(list) ? R.string.downvoted : R.string.saved);
            showPages(this::createPage, R.string.posts, R.string.comments);
        }
    }

    private Fragment createPage(int position) {
        if (position == 0) {
            // Without an account, only the app knows which posts are hidden.
            return PostFragment.newInstance(PostFeed.person(mAccountName == null ? "-" : mAccountName, list));
        }
        Bundle arguments = new Bundle();
        arguments.putString(CommentsListingFragment.EXTRA_ACCOUNT_LIST, list);
        CommentsListingFragment comments = new CommentsListingFragment();
        comments.setArguments(arguments);
        return comments;
    }

    @Override
    protected boolean canSort() {
        return false;
    }
}
