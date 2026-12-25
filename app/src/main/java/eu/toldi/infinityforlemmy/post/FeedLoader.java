package eu.toldi.infinityforlemmy.post;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Supplier;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.filter.PostFilter;
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Loads a feed page by page. It keeps everything it has loaded, so that several screens can go through the same posts and
 * each of them continues where the other one stopped. Loading blocks, so it belongs on a background thread.
 *
 * <p>Lemmy offers most feeds as one listing. A group of communities, and the subscribed feed of someone without an account,
 * are put together here from the listings of the communities, in the order in which an instance would rank the posts.
 */
public final class FeedLoader {

    /** What the loader needs to know besides the feed. */
    static final class Options {
        /** The communities whose posts to put together, or null if the instance offers the feed itself. */
        @Nullable
        List<String> communities;
        @Nullable
        String accessToken;
        boolean nsfw;
        boolean leaveOutRead;
        /** Whether a search does not look into the texts of the posts. */
        boolean onlyInTitles;
        /** The full names of communities that the user follows, if their posts are to show that. */
        Set<String> markedCommunities = Collections.emptySet();
        /** The full names of communities whose posts to leave out. */
        Set<String> unwantedCommunities = Collections.emptySet();
        /** Whether this is the feed of the communities that the account follows, and it follows none as far as the app knows. */
        boolean followsNothing;
        /** Whether to hand out only the first of several posts with the same link. It then knows about the others. */
        boolean mergeCrossposts;
        Set<String> hiddenPosts = Collections.emptySet();
        List<PostFilter> filters = Collections.emptyList();
    }

    /** One listing of the instance, and how far it has been read. */
    private static final class Listing {
        @Nullable
        final String community;
        /** Loaded, but not handed out yet. */
        final Queue<RankedPost> posts = new ArrayDeque<>();
        int nextPage = 1;
        @Nullable
        String cursor;
        boolean atEnd;

        Listing(@Nullable String community) {
            this.community = community;
        }
    }

    /** A post and its place in the order of the feed. */
    static final class RankedPost implements Comparable<RankedPost> {
        final Post post;
        private final double rank;
        private final long published;

        RankedPost(Post post, double rank, long published) {
            this.post = post;
            this.rank = rank;
            this.published = published;
        }

        /** The better post comes first; between equals, the newer one does. */
        @Override
        public int compareTo(RankedPost other) {
            int byRank = Double.compare(other.rank, rank);
            return byRank != 0 ? byRank : Long.compare(other.published, published);
        }
    }

    private static final int PAGE_SIZE = 25;
    private static final int HIDDEN_PAGE_SIZE = 10;
    /** A shorter page than this is handed out only when the posts for a full one have to be waited for. */
    private static final int SHORT_PAGE_SIZE = 10;
    /** With so many posts left out in a row, the loader asks whether to go on. The filters may not leave anything at all. */
    private static final int PATIENCE = 200;

    private final LemmyAPI api;
    private final PostFeed feed;
    private final SortType.Type sortType;
    private final Supplier<Options> readOptions;
    private final PostEnricher enricher;
    private final Set<Integer> known;
    private final long now = System.currentTimeMillis();

    /** Everything handed out so far. It only ever grows. */
    private final List<Post> loaded = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean atEnd;
    private volatile boolean withoutCommunities;
    private volatile boolean leavesOutReadPosts;
    private volatile boolean hasOldFilters;

    // The rest belongs to the thread that loads.
    private Options options;
    private List<Listing> listings;
    private int limit;
    /** Pinned posts come first in the listing of their community. In a mixed feed, they wait for their turn here. */
    private final List<RankedPost> pinned = new ArrayList<>();
    private final Set<Integer> seen = new HashSet<>();
    /** The posts that were handed out, by their links. */
    private final Map<String, Post> byLink = new HashMap<>();
    private final List<Integer> hiddenIds = new ArrayList<>();
    private int leftOut;
    @Nullable
    private LoadFailure missingCommunity;

    /**
     * @param readOptions is called on the thread that loads, with the first page and after {@link #readFiltersAgain}
     * @param known       posts that the screen already has; they are left out
     */
    FeedLoader(LemmyAPI api, PostFeed feed, SortType.Type sortType, PostEnricher enricher, Collection<Post> known, Supplier<Options> readOptions) {
        this.api = api;
        this.feed = feed;
        this.sortType = sortType;
        this.enricher = enricher;
        this.readOptions = readOptions;
        this.known = new HashSet<>();
        for (Post post : known) {
            this.known.add(post.getId());
            byLink.put(post.getLink(), post);
        }
    }

    /** The posts from this position on. Loads the next page if there are none yet; an empty list is the end of the feed. */
    @NonNull
    public synchronized List<Post> load(int position) throws LoadFailure {
        if (position >= loaded.size() && !atEnd) {
            if (options == null) {
                start();
            }
            loaded.addAll(feed.isList(PostFeed.HIDDEN) ? nextHiddenPosts() : nextPosts());
        }
        synchronized (loaded) {
            return new ArrayList<>(loaded.subList(Math.min(position, loaded.size()), loaded.size()));
        }
    }

    /** Whether there are no posts from this position on. False as long as nobody knows. */
    public boolean endsAt(int position) {
        return atEnd && position >= loaded.size();
    }

    /** Everything that was handed out so far. */
    @NonNull
    public List<Post> getLoaded() {
        synchronized (loaded) {
            return new ArrayList<>(loaded);
        }
    }

    /** From now on, does not hand out posts that the user has read. */
    public void leaveOutReadPosts() {
        // The requests stay the same, as the instance would count the pages differently.
        leavesOutReadPosts = true;
    }

    /** From the next page on, applies the filters as they are saved now. */
    public void readFiltersAgain() {
        hasOldFilters = true;
    }

    /** Whether a post that was handed out still belongs in the list. The user may have hidden or read it in the meantime. */
    public boolean stillShows(Post post) {
        return !(post.isHidden() && feed.kind != PostFeed.Kind.PERSON) && !(post.isRead() && leavesOutReadPosts);
    }

    /** The position after this post, for a screen that continues from here. */
    public int positionAfter(@Nullable Post post) {
        return loaded.lastIndexOf(post) + 1;
    }

    /** Whether the feed is empty because it has no communities. */
    public boolean isWithoutCommunities() {
        return withoutCommunities;
    }

    private void start() {
        hasOldFilters = false;
        Options read = readOptions.get();
        List<Listing> found = new ArrayList<>();
        if (read.communities == null) {
            found.add(new Listing(feed.kind == PostFeed.Kind.COMMUNITY ? feed.name : null));
            withoutCommunities = read.followsNothing;
        } else {
            for (String community : read.communities) {
                found.add(new Listing(community));
            }
            withoutCommunities = found.isEmpty();
        }
        if (feed.isList(PostFeed.HIDDEN)) {
            for (String id : read.hiddenPosts) {
                hiddenIds.add(Integer.parseInt(id));
            }
            hiddenIds.sort(Comparator.reverseOrder());
        }
        listings = found;
        // Many listings fill a page with a few posts each. This must not change later, as Lemmy counts pages by it.
        limit = Math.max(PAGE_SIZE / 5, PAGE_SIZE / Math.max(1, found.size() / 4));
        options = read;
    }

    private List<Post> nextPosts() throws LoadFailure {
        List<Post> page = new ArrayList<>();
        while (page.size() < PAGE_SIZE) {
            List<Listing> usedUp = new ArrayList<>();
            for (Listing listing : listings) {
                if (listing.posts.isEmpty() && !listing.atEnd) {
                    usedUp.add(listing);
                }
            }
            if (usedUp.isEmpty()) {
                Post next = takeBest();
                if (next == null) {
                    atEnd = true;
                    if (page.isEmpty() && loaded.isEmpty() && missingCommunity != null) {
                        atEnd = false;
                        options = null;
                        throw missingCommunity;
                    }
                    break;
                }
                if (!isKnownLink(next)) {
                    page.add(next);
                }
                leftOut = 0;
            } else if (page.size() >= (isMixed() ? SHORT_PAGE_SIZE : 1)) {
                break;
            } else {
                if (page.isEmpty() && leftOut >= PATIENCE) {
                    int count = leftOut;
                    leftOut = 0;
                    throw new FilteredOut(count);
                }
                try {
                    fetch(usedUp);
                } catch (LoadFailure failure) {
                    if (page.isEmpty()) {
                        throw failure;
                    }
                    break;
                }
            }
        }
        return page;
    }

    private boolean isKnownLink(Post post) {
        String link = post.getLink();
        if (!options.mergeCrossposts || link.isEmpty() || post.isDeleted() || post.isRemoved()) {
            return false;
        }
        Post first = byLink.putIfAbsent(link, post);
        if (first != null) {
            first.addCrosspost(post);
        }
        return first != null;
    }

    private boolean isMixed() {
        return options.communities != null;
    }

    @Nullable
    private Post takeBest() {
        Listing best = null;
        for (Listing listing : listings) {
            if (!listing.posts.isEmpty() && (best == null || listing.posts.element().compareTo(best.posts.element()) < 0)) {
                best = listing;
            }
        }
        RankedPost bestPinned = pinned.isEmpty() ? null : Collections.min(pinned);
        if (bestPinned != null && (best == null || bestPinned.compareTo(best.posts.element()) < 0)) {
            pinned.remove(bestPinned);
            return bestPinned.post;
        }
        return best == null ? null : best.posts.remove().post;
    }

    /** Loads the next page of each of these listings. If some fail, those that worked are kept for the next attempt. */
    private void fetch(List<Listing> usedUp) throws LoadFailure {
        if (hasOldFilters) {
            hasOldFilters = false;
            options.filters = readOptions.get().filters;
        }
        List<Call<String>> requests = new ArrayList<>();
        for (Listing listing : usedUp) {
            requests.add(request(listing));
        }
        List<Object> answers = send(requests);
        List<Post> added = new ArrayList<>();
        LoadFailure failure = null;
        for (int i = 0; i < answers.size(); i++) {
            Listing listing = usedUp.get(i);
            if (answers.get(i) instanceof String) {
                try {
                    read(listing, new JSONObject((String) answers.get(i)), added);
                } catch (JSONException e) {
                    failure = new LoadFailure(200, null, e);
                }
            } else if (isMixed() && isMissing((LoadFailure) answers.get(i))) {
                // The others are still worth reading.
                listing.atEnd = true;
                missingCommunity = (LoadFailure) answers.get(i);
            } else {
                failure = (LoadFailure) answers.get(i);
            }
        }
        enricher.enrich(added);
        if (failure != null) {
            throw failure;
        }
    }

    /** Whether the instance does not have the community, or does not show it. */
    private static boolean isMissing(LoadFailure failure) {
        int status = failure.getStatus();
        return status >= 400 && status < 500 && status != 401 && status != 408 && status != 429
                && !"rate_limit_error".equals(failure.getReason()) && !"instance_is_private".equals(failure.getReason());
    }

    private Call<String> request(Listing listing) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("sort", sortType.value);
        query.put("limit", limit);
        if (listing.cursor != null) {
            query.put("page_cursor", listing.cursor);
        } else if (listing.nextPage > 1) {
            query.put("page", listing.nextPage);
        }
        if (options.accessToken != null) {
            // Only instances older than Lemmy 0.19 read this. For the others, the client leaves it out.
            query.put("auth", options.accessToken);
        }
        if (feed.kind == PostFeed.Kind.SEARCH) {
            query.put("q", feed.query);
            query.put("type_", "Posts");
            query.put("listing_type", "All");
            if (feed.name != null) {
                query.put("community_name", feed.name);
            }
            if (feed.creatorId != 0) {
                query.put("creator_id", feed.creatorId);
            }
            if (options.onlyInTitles) {
                query.put("post_title_only", true);
            }
            return api.search(query);
        }
        if (feed.isList(PostFeed.SUBMITTED)) {
            query.put("username", feed.name);
            return api.getPerson(query);
        }
        query.put("show_nsfw", options.nsfw);
        if (listing.community != null) {
            query.put("community_name", listing.community);
        } else {
            query.put("type_", listingType());
        }
        if (feed.kind == PostFeed.Kind.PERSON) {
            query.put(feed.isList(PostFeed.UPVOTED) ? "liked_only" : feed.isList(PostFeed.DOWNVOTED) ? "disliked_only" : "saved_only", true);
            query.put("show_read", true);
            query.put("show_hidden", true);
        } else if (options.leaveOutRead) {
            query.put("show_read", false);
        }
        return api.getPosts(query);
    }

    private String listingType() {
        if (feed.isHome(PostFeed.SUBSCRIBED)) {
            return "Subscribed";
        } else if (feed.isHome(PostFeed.LOCAL)) {
            return "Local";
        }
        return feed.isHome(PostFeed.MODERATED) ? "ModeratorView" : "All";
    }

    private void read(Listing listing, JSONObject answer, List<Post> added) throws JSONException {
        JSONArray views = answer.getJSONArray("posts");
        // Saved posts come in the order in which they were saved, which the cursors do not know.
        listing.cursor = feed.isList(PostFeed.SAVED) ? null : JSONUtils.text(answer, "next_page", null);
        listing.nextPage++;
        boolean hasNews = false;
        for (int i = 0; i < views.length(); i++) {
            try {
                JSONObject view = views.getJSONObject(i);
                Post post = parse(view);
                if (!seen.add(post.getId())) {
                    continue;
                }
                hasNews = true;
                if (known.contains(post.getId())) {
                    continue;
                }
                if (!isShown(post)) {
                    leftOut++;
                    continue;
                }
                RankedPost ranked = rank(post, view.getJSONObject("counts"), sortType, now);
                if (isMixed() && post.isFeaturedInCommunity()) {
                    pinned.add(ranked);
                } else {
                    listing.posts.add(ranked);
                }
                added.add(post);
            } catch (JSONException | RuntimeException e) {
                // One post that cannot be read should not hide the others.
                e.printStackTrace();
            }
        }
        // An instance may send fewer posts than asked for, so only an empty page is the end, or one that came before.
        listing.atEnd = !hasNews;
    }

    private Post parse(JSONObject view) throws JSONException {
        Post post = ParsePost.parseBasicData(view);
        if (options.accessToken == null || !view.has("hidden")) {
            // The instance does not know whether the user hid it, but the app remembers.
            post.setHidden(options.hiddenPosts.contains(String.valueOf(post.getId())));
        }
        post.setCommunityMarked(options.markedCommunities.contains(post.getSubredditNamePrefixed()));
        return post;
    }

    private boolean isShown(Post post) {
        if (post.isNSFW() && !options.nsfw || post.isRead() && options.leaveOutRead || !stillShows(post)
                || options.unwantedCommunities.contains(post.getSubredditNamePrefixed())) {
            return false;
        }
        for (PostFilter filter : options.filters) {
            if (!filter.allows(post)) {
                return false;
            }
        }
        return true;
    }

    /** Lemmy has no list of hidden posts, so the app remembers their ids and asks for each of them. */
    private List<Post> nextHiddenPosts() throws LoadFailure {
        List<Post> page = new ArrayList<>();
        while (page.isEmpty() && !hiddenIds.isEmpty()) {
            List<Integer> ids = hiddenIds.subList(0, Math.min(HIDDEN_PAGE_SIZE, hiddenIds.size()));
            List<Call<String>> requests = new ArrayList<>();
            for (int id : ids) {
                requests.add(api.postInfo(id, null, options.accessToken));
            }
            for (Object answer : send(requests)) {
                if (answer instanceof String) {
                    try {
                        Post post = parse(new JSONObject((String) answer).getJSONObject("post_view"));
                        // The user may have shown it again with another app.
                        if (post.isHidden() && !known.contains(post.getId())) {
                            page.add(post);
                        }
                    } catch (JSONException e) {
                        throw new LoadFailure(200, null, e);
                    }
                } else if (!isMissing((LoadFailure) answer)) {
                    throw (LoadFailure) answer;
                }
            }
            ids.clear();
        }
        enricher.enrich(page);
        atEnd = hiddenIds.isEmpty();
        return page;
    }

    /** Sends the requests at the same time and waits for all of them. Each answer is a string or a {@link LoadFailure}. */
    private static List<Object> send(List<Call<String>> requests) throws LoadFailure {
        Object[] answers = new Object[requests.size()];
        CountDownLatch missing = new CountDownLatch(answers.length);
        for (int i = 0; i < answers.length; i++) {
            int index = i;
            requests.get(i).enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                    String body = response.body();
                    answers[index] = response.isSuccessful() && body != null ? body : LoadFailure.from(response);
                    missing.countDown();
                }

                @Override
                public void onFailure(@NonNull Call<String> call, @NonNull Throwable t) {
                    answers[index] = new LoadFailure(0, null, t instanceof IOException ? t : new IOException(t));
                    missing.countDown();
                }
            });
        }
        try {
            missing.await();
        } catch (InterruptedException e) {
            for (Call<String> request : requests) {
                request.cancel();
            }
            throw new LoadFailure(0, null, new InterruptedIOException());
        }
        List<Object> result = new ArrayList<>();
        Collections.addAll(result, answers);
        return result;
    }

    /**
     * Ranks a post like Lemmy does, so that posts of different listings can be compared.
     *
     * @see <a href="https://join-lemmy.org/docs/contributors/07-ranking-algo.html">Lemmy's ranking algorithm</a>
     */
    static RankedPost rank(Post post, JSONObject counts, SortType.Type sortType, long now) {
        long published = post.getPostTimeMillis();
        int upvotes = counts.optInt("upvotes");
        int downvotes = counts.optInt("downvotes");
        int score = counts.optInt("score", upvotes - downvotes);
        String commented = JSONUtils.text(counts, "newest_comment_time", null);
        long newestComment = commented == null ? published : LemmyUtils.dateStringToMills(commented);
        double rank;
        switch (sortType) {
            case ACTIVE:
                // Comments only bump a post during its first two days. Those of its author never do, but no listing tells
                // whose comment the newest one is.
                rank = hotRank(score, Math.min(newestComment, published + TimeUnit.DAYS.toMillis(2)), now);
                break;
            case HOT:
            case SCALED:
                // The scaled rank also needs the active users of the community, which no listing contains.
                rank = hotRank(score, published, now);
                break;
            case OLD:
                rank = -published;
                break;
            case NEW:
                rank = published;
                break;
            case NEW_COMMENTS:
                rank = newestComment;
                break;
            case MOST_COMMENTS:
                rank = counts.optInt("comments");
                break;
            case CONTROVERSIAL:
                rank = upvotes <= 0 || downvotes <= 0 ? 0
                        : Math.pow(upvotes + downvotes, (double) Math.min(upvotes, downvotes) / Math.max(upvotes, downvotes));
                break;
            default:
                rank = score;
        }
        return new RankedPost(post, rank, published);
    }

    private static double hotRank(int score, long since, long now) {
        double hours = Math.max(0, now - since) / (double) TimeUnit.HOURS.toMillis(1);
        return hours >= 7 * 24 ? 0 : Math.log10(Math.max(2, score + 2)) / Math.pow(hours + 2, 1.8);
    }
}
