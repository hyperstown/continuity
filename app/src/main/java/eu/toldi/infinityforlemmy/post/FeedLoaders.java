package eu.toldi.infinityforlemmy.post;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.filter.FilterPlace;
import eu.toldi.infinityforlemmy.filter.PostFilter;
import eu.toldi.infinityforlemmy.groups.CommunityGroup;
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import retrofit2.Retrofit;

/** Makes the loaders of the post lists. They look up what they need to know about the account when they start. */
@Singleton
public final class FeedLoaders {
    /** Under this name, the database keeps what belongs to nobody's account. */
    private static final String SIGNED_OUT = "-";

    private final RetrofitHolder retrofit;
    private final RedditDataRoomDatabase database;
    private final SharedPreferences settings;
    private final SharedPreferences currentAccount;
    private final SharedPreferences nsfwSettings;
    private final SharedPreferences history;
    private final PostEnricher enricher;

    @Inject
    FeedLoaders(@Named("no_oauth") RetrofitHolder retrofit, RedditDataRoomDatabase database,
                @Named("default") SharedPreferences settings, @Named("current_account") SharedPreferences currentAccount,
                @Named("nsfw_and_spoiler") SharedPreferences nsfwSettings, @Named("post_history") SharedPreferences history,
                PostEnricher enricher) {
        this.retrofit = retrofit;
        this.database = database;
        this.settings = settings;
        this.currentAccount = currentAccount;
        this.nsfwSettings = nsfwSettings;
        this.history = history;
        this.enricher = enricher;
    }

    /**
     * @param filter another filter besides those that the user saved for this feed
     * @param known  posts that the screen already has; they are left out
     */
    public FeedLoader create(PostFeed feed, SortType sortType, @Nullable PostFilter filter, Collection<Post> known) {
        Retrofit instance = retrofit.getRetrofit();
        return new FeedLoader(instance.create(LemmyAPI.class), feed, sortType.getType(), enricher, known,
                () -> readOptions(feed, filter, instance.baseUrl().toString()));
    }

    private FeedLoader.Options readOptions(PostFeed feed, @Nullable PostFilter filter, String instance) {
        String account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        FeedLoader.Options options = new FeedLoader.Options();
        options.accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        options.communities = findCommunities(feed, account == null ? SIGNED_OUT : account, options.accessToken != null);
        options.nsfw = SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, account);
        options.leaveOutRead = feed.leavesOutReadPosts(history, account == null ? "" : account);
        options.onlyInTitles = settings.getBoolean(SharedPreferencesUtils.SEARCH_ONLY_IN_TITLES, false);
        String owner = account == null ? SIGNED_OUT : account;
        options.followsNothing = feed.isHome(PostFeed.SUBSCRIBED) && findSubscribed(owner).isEmpty();
        if ((feed.isHome(PostFeed.LOCAL) || feed.isHome(PostFeed.ALL)) && settings.getBoolean(SharedPreferencesUtils.LEAVE_OUT_SUBSCRIBED, false)) {
            options.unwantedCommunities = new HashSet<>(findSubscribed(owner));
        } else if (!feed.isHome(PostFeed.SUBSCRIBED) && settings.getBoolean(SharedPreferencesUtils.MARK_FOLLOWED_COMMUNITIES, false)) {
            options.markedCommunities = new HashSet<>(findSubscribed(owner));
        }
        options.mergeCrossposts = feed.canMergeCrossposts() && settings.getBoolean(SharedPreferencesUtils.MERGE_CROSSPOSTS, true);
        options.hiddenPosts = HidePost.getHiddenIds(settings, account, instance);
        List<PostFilter> filters = new ArrayList<>();
        if (filter != null) {
            filters.add(filter);
        }
        for (PostFilter saved : database.filterDao().getPostFilters()) {
            if (FilterPlace.isFor(saved.places, feed)) {
                filters.add(saved);
            }
        }
        options.filters = filters;
        return options;
    }

    @Nullable
    private List<String> findCommunities(PostFeed feed, @NonNull String owner, boolean signedIn) {
        if (feed.kind == PostFeed.Kind.GROUP) {
            CommunityGroup group = database.communityGroupDao().find(owner, feed.name);
            return group == null ? Collections.emptyList() : group.listCommunities();
        } else if (feed.isHome(PostFeed.SUBSCRIBED) && !signedIn) {
            return findSubscribed(SIGNED_OUT);
        }
        return null;
    }

    private List<String> findSubscribed(@NonNull String owner) {
        List<String> names = new ArrayList<>();
        for (SubscribedSubredditData community : database.subscribedSubredditDao().getAllSubscribedSubredditsList(owner)) {
            names.add(community.getQualified_name());
        }
        return names;
    }
}
