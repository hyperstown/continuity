package eu.toldi.infinityforlemmy.community;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import kotlin.random.RandomKt;
import okhttp3.Request;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LemmyRandomTest {
    private static final class FakeCall implements Call<String> {
        private final String body;

        FakeCall(String body) {
            this.body = body;
        }

        @Override public Response<String> execute() { return Response.success(body); }
        @Override public void enqueue(Callback<String> callback) { throw new UnsupportedOperationException(); }
        @Override public boolean isExecuted() { return false; }
        @Override public void cancel() { }
        @Override public boolean isCanceled() { return false; }
        @Override public Call<String> clone() { return new FakeCall(body); }
        @Override public Request request() { return new Request.Builder().url("https://lemmy.test/").build(); }
        @Override public Timeout timeout() { return Timeout.NONE; }
    }

    private static final class FakeAPI implements RandomContentAPI {
        final List<String> requests = new ArrayList<>();

        @Override public Call<String> site() {
            requests.add("site");
            return new FakeCall("{\"site_view\":{\"counts\":{\"communities\":40}}}");
        }

        @Override public Call<String> communities(String type, String sort, int page, int limit, boolean showNsfw) {
            requests.add("communities " + type + " " + sort + " " + page + " " + limit + " " + showNsfw);
            return new FakeCall("{\"communities\":[{\"community\":{\"actor_id\":\"https://lemmy.test/c/cats\","
                    + "\"nsfw\":false}},{\"community\":{\"actor_id\":\"https://other.test/c/after_dark\",\"nsfw\":true}}]}");
        }

        @Override public Call<String> posts(String type, String sort, int page, int limit) {
            requests.add("posts " + type + " " + sort + " " + page + " " + limit);
            return new FakeCall("{\"posts\":[{\"post\":{\"id\":5,\"nsfw\":false}},{\"post\":{\"id\":6,\"nsfw\":true}}]}");
        }
    }

    @Test
    public void samplesOneCommunityFromTheInstanceCount() throws IOException {
        FakeAPI api = new FakeAPI();
        String community = new LemmyRandom(api, RandomKt.Random(1)).community(false);
        assertTrue(community.equals("cats@lemmy.test") || community.equals("after_dark@other.test"));
        assertEquals("site", api.requests.get(0));
        assertTrue(api.requests.get(1).matches("communities All Active ([1-9]|[1-3][0-9]|40) 1 false"));
    }

    @Test
    public void nsfwChoicesOnlyReturnNsfwItems() throws IOException {
        FakeAPI api = new FakeAPI();
        LemmyRandom random = new LemmyRandom(api, RandomKt.Random(7));
        assertEquals("after_dark@other.test", random.community(true));
        assertEquals(6, random.post(true));
        assertTrue(api.requests.get(0).endsWith(" 50 true"));
    }
}
