package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.databinding.ActivityFeedBinding;
import eu.toldi.infinityforlemmy.filter.FilterPlace;
import eu.toldi.infinityforlemmy.filter.PostFilter;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.navigation.FeedAction;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

/** The posts of a feed that match a filter. The user can change it here without saving it. */
public class FilteredPostsActivity extends FeedActivity {

    private static final String EXTRA_FEED = "EFE";
    private static final String EXTRA_FILTER = "EFI";

    private PostFeed feed;
    private boolean isNsfw;

    private final ActivityResultLauncher<Intent> changeFilter = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                PostFilter filter = result.getData() == null ? null
                        : (PostFilter) result.getData().getSerializableExtra(EditFilterActivity.EXTRA_FILTER);
                PostFragment posts = (PostFragment) getPage();
                if (filter != null && posts != null) {
                    posts.changePostFilter(filter);
                }
            });

    /** @param filter null to begin with all posts of the feed */
    public static Intent intent(Context context, PostFeed feed, @Nullable PostFilter filter) {
        return new Intent(context, FilteredPostsActivity.class).putExtra(EXTRA_FEED, feed).putExtra(EXTRA_FILTER, filter);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        showScreen(ActivityFeedBinding.inflate(getLayoutInflater()).getRoot());

        feed = getIntent().getParcelableExtra(EXTRA_FEED);
        PostFilter filter = (PostFilter) getIntent().getSerializableExtra(EXTRA_FILTER);
        showName();
        showPages(position -> PostFragment.newInstance(feed, filter), R.string.posts);
    }

    private void showName() {
        switch (feed.kind) {
            case COMMUNITY:
                setTitle(feed.name);
                String[] nameAndHost = LemmyUtils.splitFullName(feed.name);
                mRedditDataRoomDatabase.subredditDao().getSubredditLiveData(nameAndHost[0], nameAndHost[1])
                        .observe(this, community -> isNsfw = community != null && community.isNSFW());
                break;
            case PERSON:
                setTitle(feed.name);
                break;
            case GROUP:
                mRedditDataRoomDatabase.communityGroupDao().observe(mAccountName == null ? "-" : mAccountName, feed.name)
                        .observe(this, group -> setTitle(group == null ? "" : group.name));
                break;
            case SEARCH:
                setTitle(feed.query);
                break;
            case HOME:
                setTitle(PostFeed.SUBSCRIBED.equals(feed.name) ? R.string.subscribed_feed
                        : PostFeed.LOCAL.equals(feed.name) ? R.string.local
                        : PostFeed.MODERATED.equals(feed.name) ? R.string.moderated : R.string.all);
                break;
        }
    }

    @Override
    public void displaySortType() {
        // That posts are missing here is more important than their order.
        getSupportActionBar().setSubtitle(R.string.filtered_posts_activity_subtitle);
    }

    @Override
    public boolean isNsfwCommunity() {
        return isNsfw;
    }

    @NonNull
    @Override
    protected List<FeedAction> getButtonActions() {
        return mAccessToken == null ? Collections.singletonList(FeedAction.FILTER)
                : Arrays.asList(FeedAction.FILTER, FeedAction.HIDE_READ);
    }

    @Override
    public void run(@NonNull FeedAction action) {
        if (action != FeedAction.FILTER) {
            super.run(action);
            return;
        }
        PostFragment posts = (PostFragment) getPage();
        if (posts != null) {
            PostFilter filter = PostFilter.copyOf(posts.getPostFilter());
            // If the user decides to save it, it is for this feed at first.
            filter.places = FilterPlace.write(Collections.singletonList(FilterPlace.of(feed)));
            changeFilter.launch(EditFilterActivity.conditions(this, filter));
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        super.onCreateOptionsMenu(menu);
        menu.findItem(R.id.action_search).setVisible(false);
        return true;
    }

    @Override
    protected boolean canSort() {
        return feed.isSortable();
    }
}
