package eu.toldi.infinityforlemmy.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Connection;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class ImageProxyFallbackTest {
    // A real address: ani.social's proxy for europe.pub's proxy for an image on lemmy.ml.
    private static final String IMAGE = "https://ani.social/api/v3/image_proxy?url=https%3A%2F%2Feurope.pub%2Fapi%2Fv3%2Fimage_proxy"
            + "%3Furl%3Dhttps%253A%252F%252Flemmy.ml%252Fpictrs%252Fimage%252Fe1d76656-56ab-40a0-a01a-84f69a12ed12.jpeg";
    private static final String AT_EUROPE = "https://europe.pub/api/v3/image_proxy?url=https%3A%2F%2Flemmy.ml%2Fpictrs%2Fimage%2Fe1d76656-56ab-40a0-a01a-84f69a12ed12.jpeg";
    private static final String AT_LEMMY_ML = "https://lemmy.ml/pictrs/image/e1d76656-56ab-40a0-a01a-84f69a12ed12.jpeg";
    private static int images;

    /** Every image has its own address, because the user's answers are remembered by address. */
    private static String newImage() {
        return IMAGE.replace("e1d76656", "e1d7" + (1000 + images++));
    }

    @After
    public void resetMode() {
        ImageProxyFallback.setMode(ImageProxyFallback.Mode.ASK);
    }

    @Test
    public void sourcesAreFollowedOneServerAtATime() {
        List<HttpUrl> sources = ImageProxyFallback.sources(HttpUrl.get(IMAGE));
        assertEquals(2, sources.size());
        assertEquals(AT_EUROPE, sources.get(0).toString());
        assertEquals(AT_LEMMY_ML, sources.get(1).toString());
        assertEquals("https://x.example/a.png", ImageProxyFallback.sources(
                HttpUrl.get("https://lemmy.example/api/v4/image/proxy?url=https%3A%2F%2Fx.example%2Fa.png")).get(0).toString());
        assertTrue(ImageProxyFallback.sources(HttpUrl.get("https://lemmy.example/pictrs/image/a.png?url=https%3A%2F%2Fx.example")).isEmpty());
        assertTrue(ImageProxyFallback.sources(HttpUrl.get("https://lemmy.example/api/v3/image_proxy?url=javascript%3Aalert")).isEmpty());
    }

    @Test
    public void anErrorFromACacheIsPassedWithTheSameInstance() throws Exception {
        String image = newImage();
        Server server = new Server(image).failing(image).cached(image);
        assertEquals(200, new ImageProxyFallback().intercept(server).code());
        assertEquals("[ani.social, ani.social]", server.hosts());
        assertEquals(HttpUrl.get(image).queryParameter("url"), server.asked.get(1).queryParameter("url"));
        assertNull(ImageProxyFallback.nextServer(image));
    }

    @Test
    public void otherServersAreOnlyAskedOnceTheUserAgrees() throws Exception {
        String image = newImage();
        // Until the instance has answered there is nothing to ask: the phone may just be offline.
        assertNull(ImageProxyFallback.nextServer(image));
        Server server = new Server(image).failing("ani.social", "europe.pub");
        assertEquals(404, new ImageProxyFallback().intercept(server).code());
        assertEquals("[ani.social]", server.hosts());
        assertEquals("europe.pub", ImageProxyFallback.nextServer(image));

        ImageProxyFallback.agree(image);
        server.asked.clear();
        assertEquals(404, new ImageProxyFallback().intercept(server).code());
        assertEquals("[ani.social, europe.pub]", server.hosts());
        assertEquals("lemmy.ml", ImageProxyFallback.nextServer(image));

        ImageProxyFallback.agree(image);
        server.asked.clear();
        assertEquals(200, new ImageProxyFallback().intercept(server).code());
        assertEquals("[ani.social, europe.pub, lemmy.ml]", server.hosts());
        assertNull(ImageProxyFallback.nextServer(image));
        // Another image is another question.
        String other = newImage();
        assertEquals(404, new ImageProxyFallback().intercept(new Server(other).failing("ani.social")).code());
        assertEquals("europe.pub", ImageProxyFallback.nextServer(other));
    }

    @Test
    public void theModeDecides() throws Exception {
        String image = newImage();
        ImageProxyFallback.setMode(ImageProxyFallback.Mode.ALWAYS);
        Server server = new Server(image).failing("ani.social");
        assertEquals(200, new ImageProxyFallback().intercept(server).code());
        assertEquals("[ani.social, europe.pub]", server.hosts());
        assertNull(server.lastRequest.header("Authorization"));
        assertNull(ImageProxyFallback.nextServer(image));

        ImageProxyFallback.setMode(ImageProxyFallback.Mode.NEVER);
        ImageProxyFallback.agree(image);
        server.asked.clear();
        assertEquals(404, new ImageProxyFallback().intercept(server).code());
        assertEquals("[ani.social]", server.hosts());
        assertNull(ImageProxyFallback.nextServer(image));
        assertEquals(ImageProxyFallback.Mode.ASK, ImageProxyFallback.Mode.fromValue("something else"));
        assertEquals(ImageProxyFallback.Mode.ASK, ImageProxyFallback.Mode.fromValue(null));
    }

    @Test
    public void otherRequestsAreLeftAlone() throws Exception {
        String url = "https://lemmy.example/pictrs/image/a.png";
        Server plain = new Server(url).failing(url).cached(url);
        assertEquals(404, new ImageProxyFallback().intercept(plain).code());
        assertEquals(1, plain.asked.size());
        assertNull(ImageProxyFallback.nextServer(url));
        assertNull(ImageProxyFallback.nextServer(null));
        Server working = new Server(newImage());
        assertEquals(200, new ImageProxyFallback().intercept(working).code());
        assertEquals(1, working.asked.size());
    }

    /** Answers 404 for the given hosts and exact addresses, and 200 otherwise. */
    private static class Server implements Interceptor.Chain {
        final Request request;
        final List<HttpUrl> asked = new ArrayList<>();
        List<String> failing = new ArrayList<>();
        List<String> cached = new ArrayList<>();
        Request lastRequest;

        Server(String url) {
            request = new Request.Builder().url(url).header("Authorization", "Bearer secret").build();
        }

        Server failing(String... hostsOrUrls) {
            failing = List.of(hostsOrUrls);
            return this;
        }

        /** A cache answers for these addresses, so their answers have an Age. */
        Server cached(String... urls) {
            cached = List.of(urls);
            return this;
        }

        String hosts() {
            List<String> hosts = new ArrayList<>();
            for (HttpUrl url : asked) hosts.add(url.host());
            return hosts.toString();
        }

        @NonNull
        @Override
        public Request request() {
            return request;
        }

        @NonNull
        @Override
        public Response proceed(@NonNull Request request) {
            asked.add(request.url());
            lastRequest = request;
            boolean fails = failing.contains(request.url().host()) || failing.contains(request.url().toString());
            Response.Builder response = new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(fails ? 404 : 200)
                    .message("").body(ResponseBody.create("", MediaType.get("image/png")));
            if (cached.contains(request.url().toString())) {
                response.header("Age", "313489");
            }
            return response.build();
        }

        @Nullable
        @Override
        public Connection connection() {
            return null;
        }

        @NonNull
        @Override
        public Call call() {
            throw new UnsupportedOperationException();
        }

        @Override
        public int connectTimeoutMillis() {
            return 0;
        }

        @NonNull
        @Override
        public Interceptor.Chain withConnectTimeout(int timeout, @NonNull TimeUnit unit) {
            return this;
        }

        @Override
        public int readTimeoutMillis() {
            return 0;
        }

        @NonNull
        @Override
        public Interceptor.Chain withReadTimeout(int timeout, @NonNull TimeUnit unit) {
            return this;
        }

        @Override
        public int writeTimeoutMillis() {
            return 0;
        }

        @NonNull
        @Override
        public Interceptor.Chain withWriteTimeout(int timeout, @NonNull TimeUnit unit) {
            return this;
        }
    }
}
