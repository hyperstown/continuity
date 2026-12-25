package eu.toldi.infinityforlemmy.post;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import androidx.core.util.Consumer;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.filter.PostFilter;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import retrofit2.Retrofit;
import retrofit2.converter.scalars.ScalarsConverterFactory;

public class FeedLoaderTest {

    /** Answers like a small instance. It lists the posts in the order in which they were added. */
    private static final class Instance implements Interceptor {
        final Map<String, List<JSONObject>> communities = new TreeMap<>();
        final List<JSONObject> all = new ArrayList<>();
        final List<String> asked = Collections.synchronizedList(new ArrayList<>());
        /** So many of the next requests fail. */
        final AtomicInteger failures = new AtomicInteger();
        boolean hasCursors = true;

        JSONObject add(int id, String community, int hoursAgo, int score) throws JSONException {
            JSONObject view = new JSONObject()
                    .put("post", new JSONObject().put("id", id).put("name", "Post " + id).put("ap_id", "https://home.test/post/" + id)
                            .put("published", Instant.now().minusSeconds(TimeUnit.HOURS.toSeconds(hoursAgo)).toString()))
                    .put("creator", new JSONObject().put("id", 1).put("name", "alice").put("actor_id", "https://home.test/u/alice"))
                    .put("community", new JSONObject().put("id", 2).put("name", community).put("actor_id", "https://home.test/c/" + community))
                    .put("counts", new JSONObject().put("upvotes", score).put("downvotes", 0).put("score", score).put("comments", 0));
            communities.computeIfAbsent(community + "@home.test", name -> new ArrayList<>()).add(view);
            all.add(view);
            return view;
        }

        @Override
        public Response intercept(Chain chain) throws IOException {
            try {
                return answer(chain);
            } catch (JSONException e) {
                throw new IOException(e);
            }
        }

        private Response answer(Chain chain) throws JSONException {
            HttpUrl url = chain.request().url();
            asked.add(url.encodedPath().replace("/api/v3/", "") + "?" + url.encodedQuery());
            if (failures.getAndUpdate(count -> Math.max(0, count - 1)) > 0) {
                return answer(chain, 500, "{\"error\":\"unknown\"}");
            }
            if (url.encodedPath().endsWith("/post")) {
                for (JSONObject view : all) {
                    if (url.queryParameter("id").equals(view.getJSONObject("post").getInt("id") + "")) {
                        return answer(chain, 200, new JSONObject().put("post_view", view).toString());
                    }
                }
                return answer(chain, 404, "{\"error\":\"couldnt_find_post\"}");
            }
            String community = url.queryParameter("community_name");
            List<JSONObject> posts = community == null ? all : communities.get(community);
            if (posts == null) {
                return answer(chain, 404, "{\"error\":\"couldnt_find_community\"}");
            }
            int limit = Integer.parseInt(url.queryParameter("limit"));
            String page = url.queryParameter("page");
            String cursor = url.queryParameter("page_cursor");
            int from = cursor != null ? Integer.parseInt(cursor) : page != null ? (Integer.parseInt(page) - 1) * limit : 0;
            int to = Math.min(posts.size(), from + limit);
            JSONArray shown = new JSONArray(from < to ? posts.subList(from, to) : Collections.emptyList());
            return answer(chain, 200, new JSONObject().put("posts", shown)
                    .put("next_page", hasCursors && from < to ? to + "" : JSONObject.NULL).toString());
        }

        private static Response answer(Chain chain, int status, String body) {
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }
    }

    private final Instance instance = new Instance();

    private FeedLoader loader(PostFeed feed, SortType.Type sortType, Consumer<FeedLoader.Options> options, Post... known) {
        LemmyAPI api = new Retrofit.Builder().baseUrl("https://home.test/")
                .client(new OkHttpClient.Builder().addInterceptor(instance).build())
                .addConverterFactory(ScalarsConverterFactory.create()).build().create(LemmyAPI.class);
        return new FeedLoader(api, feed, sortType, posts -> {
        }, Arrays.asList(known), () -> {
            FeedLoader.Options read = new FeedLoader.Options();
            options.accept(read);
            return read;
        });
    }

    private FeedLoader loader(PostFeed feed) {
        return loader(feed, SortType.Type.NEW, options -> {
        });
    }

    private FeedLoader group(SortType.Type sortType, String... communities) {
        return loader(PostFeed.group("tea"), sortType, options -> options.communities = Arrays.asList(communities));
    }

    private JSONObject addLink(int id, String community, String link) throws JSONException {
        JSONObject view = instance.add(id, community, id, 1);
        view.getJSONObject("post").put("url", link);
        return view;
    }

    private static String crosspostsOf(Post post) {
        StringBuilder all = new StringBuilder();
        for (Crosspost crosspost : post.getCrossposts()) {
            all.append(crosspost.id).append(' ').append(crosspost.community).append(' ').append(crosspost.comments).append(';');
        }
        return all.toString();
    }

    @Test
    public void aLinkIsThereOnce() throws Exception {
        addLink(1, "tea", "https://a.test/page");
        addLink(2, "tea", "https://a.test/other");
        addLink(3, "coffee", "https://a.test/page").getJSONObject("counts").put("comments", 7);
        addLink(4, "milk", "https://a.test/page").getJSONObject("post").put("deleted", true);
        instance.add(5, "tea", 5, 1);
        instance.add(6, "tea", 6, 1);
        for (int id = 7; id < 40; id++) {
            instance.add(id, "tea", id, 1);
        }
        addLink(40, "milk", "https://a.test/page");
        FeedLoader loader = loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, options -> options.mergeCrossposts = true);
        List<Integer> ids = readAll(loader);
        assertEquals(Arrays.asList(1, 2, 4, 5, 6, 7), ids.subList(0, 6));
        assertFalse(ids.contains(40));
        assertEquals("3 coffee@home.test 7;40 milk@home.test 0;", crosspostsOf(loader.getLoaded().get(0)));
        assertEquals("", crosspostsOf(loader.getLoaded().get(1)));
        assertEquals(40, readAll(loader(PostFeed.home(PostFeed.ALL))).size());
    }

    @Test
    public void whatTheScreenHasAlreadyKnowsItsCrossposts() throws Exception {
        Post known = ParsePost.parseBasicData(addLink(1, "tea", "https://a.test/page"));
        addLink(2, "coffee", "https://a.test/page");
        instance.add(3, "tea", 3, 1);
        FeedLoader loader = loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, options -> options.mergeCrossposts = true, known);
        assertEquals(Arrays.asList(3), readAll(loader));
        assertEquals("2 coffee@home.test 0;", crosspostsOf(known));
    }

    private static List<Integer> ids(List<Post> posts) {
        List<Integer> ids = new ArrayList<>();
        for (Post post : posts) {
            ids.add(post.getId());
        }
        return ids;
    }

    private static List<Integer> readAll(FeedLoader loader) throws LoadFailure {
        while (!loader.endsAt(loader.getLoaded().size())) {
            loader.load(loader.getLoaded().size());
        }
        return ids(loader.getLoaded());
    }

    private static List<Integer> numbers(int from, int to) {
        List<Integer> numbers = new ArrayList<>();
        for (int i = from; i <= to; i++) {
            numbers.add(i);
        }
        return numbers;
    }

    private boolean wasAsked(String part) {
        return instance.asked.stream().anyMatch(request -> request.contains(part));
    }

    @Test
    public void aFeedIsReadPageByPageWithCursors() throws Exception {
        for (int id = 1; id <= 60; id++) {
            instance.add(id, "tea", id, 1);
        }
        FeedLoader loader = loader(PostFeed.home(PostFeed.ALL));
        assertEquals(numbers(1, 25), ids(loader.load(0)));
        assertEquals(numbers(26, 50), ids(loader.load(25)));
        assertTrue(instance.asked.get(1).contains("page_cursor=25"));
        assertEquals("Posts that are loaded already do not need a request", numbers(11, 50), ids(loader.load(10)));
        assertEquals(2, instance.asked.size());
        assertFalse(loader.endsAt(50));
        assertEquals(numbers(1, 60), readAll(loader));
        assertTrue(loader.load(60).isEmpty());
        assertTrue(wasAsked("type_=All"));
    }

    @Test
    public void instancesWithoutCursorsAreAskedForPages() throws Exception {
        instance.hasCursors = false;
        for (int id = 1; id <= 40; id++) {
            instance.add(id, "tea", id, 1);
        }
        assertEquals(numbers(1, 40), readAll(loader(PostFeed.community("tea@home.test"))));
        assertTrue(wasAsked("page=2"));
    }

    @Test
    public void savedPostsAreAskedForByPageAndIncludeReadOnes() throws Exception {
        for (int id = 1; id <= 30; id++) {
            instance.add(id, "tea", id, 1).put("read", true).put("hidden", true);
        }
        FeedLoader loader = loader(PostFeed.person("me@home.test", PostFeed.SAVED), SortType.Type.NEW, options -> options.accessToken = "token");
        assertEquals(numbers(1, 30), readAll(loader));
        assertTrue(wasAsked("saved_only=true") && wasAsked("show_read=true") && wasAsked("show_hidden=true") && wasAsked("page=2"));
        assertFalse(wasAsked("page_cursor"));
    }

    @Test
    public void searchesAndProfilesUseTheirOwnRequests() throws Exception {
        instance.add(1, "tea", 1, 1);
        assertEquals(numbers(1, 1), readAll(loader(PostFeed.search("green tea", "tea@home.test", 7))));
        assertTrue(instance.asked.get(0).startsWith("search?") && wasAsked("q=green%20tea") && wasAsked("community_name=tea%40home.test")
                && wasAsked("creator_id=7") && wasAsked("type_=Posts"));
        instance.asked.clear();
        assertEquals(numbers(1, 1), readAll(loader(PostFeed.person("alice@home.test", PostFeed.SUBMITTED))));
        assertTrue(instance.asked.get(0).startsWith("user?") && wasAsked("username=alice%40home.test"));
    }

    @Test
    public void theCommunitiesOfAGroupAreMergedInOrder() throws Exception {
        Random random = new Random(1);
        List<Integer> ages = numbers(1, 200);
        Collections.shuffle(ages, random);
        List<Integer> expected = new ArrayList<>(Collections.nCopies(200, 0));
        Map<String, TreeMap<Integer, Integer>> communities = new TreeMap<>();
        for (int id = 1; id <= 200; id++) {
            int age = ages.get(id - 1);
            expected.set(age - 1, id);
            communities.computeIfAbsent("c" + random.nextInt(40), name -> new TreeMap<>()).put(age, id);
        }
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, TreeMap<Integer, Integer>> community : communities.entrySet()) {
            names.add(community.getKey() + "@home.test");
            for (Map.Entry<Integer, Integer> post : community.getValue().entrySet()) {
                instance.add(post.getValue(), community.getKey(), post.getKey(), 1);
            }
        }
        assertEquals(expected, readAll(group(SortType.Type.NEW, names.toArray(new String[0]))));
    }

    @Test
    public void aGroupCanBeSortedByScoreAndAge() throws Exception {
        instance.add(1, "tea", 100, 50);
        instance.add(2, "tea", 1, 10);
        instance.add(3, "cats", 2, 30);
        instance.add(4, "cats", 200, 20);
        assertEquals(Arrays.asList(1, 3, 4, 2), readAll(group(SortType.Type.TOP_ALL, "tea@home.test", "cats@home.test")));
        Collections.reverse(instance.communities.get("tea@home.test"));
        assertEquals("New posts gain more from their votes", Arrays.asList(2, 3, 1, 4),
                readAll(group(SortType.Type.HOT, "tea@home.test", "cats@home.test")));
    }

    @Test
    public void pinnedPostsOfACommunityDoNotHoldUpTheGroup() throws Exception {
        instance.add(1, "tea", 500, 1).getJSONObject("post").put("featured_community", true);
        instance.add(2, "tea", 1, 1);
        instance.add(3, "tea", 3, 1);
        instance.add(4, "cats", 2, 1);
        assertEquals(Arrays.asList(2, 4, 3, 1), readAll(group(SortType.Type.NEW, "tea@home.test", "cats@home.test")));
        assertEquals("In the community itself, they stay on top", numbers(1, 3), readAll(loader(PostFeed.community("tea@home.test"))));
    }

    @Test
    public void aMissingCommunityDoesNotHideTheOthers() throws Exception {
        instance.add(1, "tea", 1, 1);
        assertEquals(numbers(1, 1), readAll(group(SortType.Type.NEW, "gone@home.test", "tea@home.test")));
        FeedLoader onlyMissing = group(SortType.Type.NEW, "gone@home.test");
        assertEquals(404, assertThrows(LoadFailure.class, () -> onlyMissing.load(0)).getStatus());
        instance.add(2, "gone", 1, 1);
        assertEquals("The next attempt starts from the beginning", numbers(2, 2), readAll(onlyMissing));
    }

    @Test
    public void afterAFailureTheFeedGoesOnWhereItStopped() throws Exception {
        for (int id = 1; id <= 60; id++) {
            instance.add(id, id % 2 == 0 ? "tea" : "cats", id, 1);
        }
        FeedLoader loader = group(SortType.Type.NEW, "tea@home.test", "cats@home.test");
        instance.failures.set(1);
        assertEquals(500, assertThrows(LoadFailure.class, () -> loader.load(0)).getStatus());
        assertEquals(numbers(1, 60).subList(0, 20), ids(loader.load(0)).subList(0, 20));
        assertEquals("Only the community that failed is asked again", 3,
                instance.asked.stream().filter(request -> !request.contains("page_cursor")).count());
        int position = loader.getLoaded().size();
        instance.failures.set(2);
        assertThrows(LoadFailure.class, () -> {
            for (int i = position; ; i = loader.getLoaded().size()) {
                loader.load(i);
            }
        });
        instance.failures.set(0);
        assertEquals(numbers(1, 60), readAll(loader));
    }

    @Test
    public void theLoaderAsksBeforeItSearchesOnThroughFilteredPosts() throws Exception {
        for (int id = 1; id <= 300; id++) {
            instance.add(id, "tea", id, 1);
        }
        instance.add(301, "tea", 301, 1).getJSONObject("post").put("name", "Another");
        PostFilter filter = new PostFilter();
        filter.excludedWords = "post";
        FeedLoader loader = loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, options -> options.filters = Collections.singletonList(filter));
        assertThrows(FilteredOut.class, () -> loader.load(0));
        int requests = instance.asked.size();
        assertEquals(8, requests);
        assertEquals(numbers(301, 301), readAll(loader));
        assertTrue(instance.asked.get(requests).contains("page_cursor=200"));
    }

    @Test
    public void filtersThatChangedApplyFromTheNextPageOn() throws Exception {
        for (int id = 1; id <= 60; id++) {
            instance.add(id, "tea", id, 1).getJSONObject("post").put("name", id == 10 || id == 40 ? "Another" : "Post");
        }
        List<PostFilter> saved = new ArrayList<>();
        FeedLoader loader = loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, options -> options.filters = new ArrayList<>(saved));
        assertEquals(numbers(1, 25), ids(loader.load(0)));
        PostFilter filter = new PostFilter();
        filter.excludedWords = "another";
        saved.add(filter);
        loader.readFiltersAgain();
        List<Integer> expected = numbers(1, 60);
        expected.remove(Integer.valueOf(40));
        assertEquals("What was handed out stays", expected, readAll(loader));
    }

    @Test
    public void postsThatTheScreenHasAreLeftOut() throws Exception {
        for (int id = 1; id <= 30; id++) {
            instance.add(id, "tea", id, 1);
        }
        FeedLoader list = loader(PostFeed.home(PostFeed.ALL));
        List<Post> shown = list.load(0);
        assertEquals(numbers(26, 30), readAll(loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, options -> {
        }, shown.toArray(new Post[0]))));
        assertEquals(10, list.positionAfter(shown.get(9)));
        assertEquals("The position of a post is known by its id", 10, list.positionAfter(ParsePost.parseBasicData(instance.all.get(9))));
        assertEquals(0, list.positionAfter(null));
    }

    @Test
    public void hiddenPostsOnlyShowInTheirOwnList() throws Exception {
        for (int id = 1; id <= 5; id++) {
            instance.add(id, "tea", id, 1);
        }
        Consumer<FeedLoader.Options> hidden = options -> options.hiddenPosts = new HashSet<>(Arrays.asList("2", "4", "99"));
        assertEquals(Arrays.asList(1, 3, 5), readAll(loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, hidden)));
        assertEquals("The newest comes first, and one is gone", Arrays.asList(4, 2),
                readAll(loader(PostFeed.person("-", PostFeed.HIDDEN), SortType.Type.NEW, hidden)));

        instance.all.get(0).put("hidden", true);
        instance.all.get(1).put("hidden", false);
        assertEquals("For an account, the instance knows best", Arrays.asList(2, 3, 4, 5).subList(0, 2),
                readAll(loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, options -> {
                    hidden.accept(options);
                    options.accessToken = "token";
                })).subList(0, 2));
    }

    @Test
    public void postsThatWereReadCanBeLeftOut() throws Exception {
        for (int id = 1; id <= 50; id++) {
            instance.add(id, "tea", id, 1).put("read", id % 2 == 0);
        }
        FeedLoader loader = loader(PostFeed.home(PostFeed.ALL));
        List<Post> first = loader.load(0);
        assertEquals(25, first.size());
        assertTrue(loader.stillShows(first.get(1)));
        loader.leaveOutReadPosts();
        assertFalse(loader.stillShows(first.get(1)));
        assertEquals(Arrays.asList(27, 29, 31), ids(loader.load(25)).subList(0, 3));

        instance.asked.clear();
        FeedLoader automatic = loader(PostFeed.home(PostFeed.ALL), SortType.Type.NEW, options -> options.leaveOutRead = true);
        assertEquals(Arrays.asList(1, 3, 5), readAll(automatic).subList(0, 3));
        assertTrue(wasAsked("show_read=false"));
    }

    @Test
    public void nsfwPostsNeedPermission() throws Exception {
        instance.add(1, "tea", 1, 1).getJSONObject("post").put("nsfw", true);
        instance.add(2, "tea", 2, 1).getJSONObject("community").put("nsfw", true);
        instance.add(3, "tea", 3, 1);
        assertEquals(numbers(3, 3), readAll(loader(PostFeed.home(PostFeed.LOCAL))));
        assertTrue(wasAsked("show_nsfw=false"));
        assertEquals(numbers(1, 3), readAll(loader(PostFeed.home(PostFeed.LOCAL), SortType.Type.NEW, options -> options.nsfw = true)));
        assertTrue(wasAsked("show_nsfw=true"));
    }

    @Test
    public void aGroupWithoutCommunitiesIsEmpty() throws Exception {
        FeedLoader loader = group(SortType.Type.NEW);
        assertTrue(readAll(loader).isEmpty());
        assertTrue(loader.isWithoutCommunities());
        assertTrue(instance.asked.isEmpty());
    }

    @Test
    public void anEmptyFeedTellsWhetherTheAccountFollowsAnything() throws Exception {
        FeedLoader loader = loader(PostFeed.home(PostFeed.SUBSCRIBED), SortType.Type.NEW, options -> options.followsNothing = true);
        assertTrue(readAll(loader).isEmpty());
        assertTrue(loader.isWithoutCommunities());
        loader = loader(PostFeed.home(PostFeed.SUBSCRIBED));
        assertTrue(readAll(loader).isEmpty());
        assertFalse(loader.isWithoutCommunities());
    }

    @Test
    public void aPostThatCannotBeReadDoesNotHideTheOthers() throws Exception {
        instance.add(1, "tea", 1, 1).remove("creator");
        instance.add(2, "tea", 2, 1);
        assertEquals(numbers(2, 2), readAll(loader(PostFeed.home(PostFeed.ALL))));
    }
}
