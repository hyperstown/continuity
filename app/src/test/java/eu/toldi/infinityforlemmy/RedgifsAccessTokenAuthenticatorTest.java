package eu.toldi.infinityforlemmy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import okhttp3.Call;
import okhttp3.Connection;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class RedgifsAccessTokenAuthenticatorTest {
    private static final String GIF = "https://api.redgifs.com/v2/gifs/clip";

    /** Answers token requests with the next token and API requests with 200 only for the accepted token. */
    private static class FakeRedgifs implements Interceptor.Chain {
        final Request request;
        final List<Request> sent = new ArrayList<>();
        final List<String> tokens;
        final String accepted;

        FakeRedgifs(Request request, String accepted, String... tokens) {
            this.request = request;
            this.accepted = accepted;
            this.tokens = new ArrayList<>(List.of(tokens));
        }

        @NonNull
        @Override
        public Request request() {
            return request;
        }

        @NonNull
        @Override
        public Response proceed(@NonNull Request request) {
            sent.add(request);
            if (request.url().encodedPath().equals(RedgifsAccessTokenAuthenticator.TEMPORARY_TOKEN_PATH)) {
                return response(request, 200, "{\"token\":\"" + tokens.remove(0) + "\"}");
            }
            boolean ok = ("bearer " + accepted).equals(request.header("Authorization"))
                    || !request.url().host().equals("api.redgifs.com");
            return response(request, ok ? 200 : 401, "{}");
        }

        private static Response response(Request request, int code, String body) {
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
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

    private static Request gif() {
        return new Request.Builder().url(GIF).header("User-Agent", "Continuity test").build();
    }

    @Test
    public void aMissingTokenIsFetchedFirstWithTheSameUserAgent() throws Exception {
        Preferences preferences = new Preferences();
        FakeRedgifs chain = new FakeRedgifs(gif(), "first", "first");

        Response response = new RedgifsAccessTokenAuthenticator(preferences).intercept(chain);

        assertEquals(200, response.code());
        assertEquals(2, chain.sent.size());
        assertEquals("https://api.redgifs.com/v2/auth/temporary", chain.sent.get(0).url().toString());
        assertEquals("Continuity test", chain.sent.get(0).header("User-Agent"));
        assertEquals("first", preferences.values.get(SharedPreferencesUtils.REDGIFS_ACCESS_TOKEN));
    }

    @Test
    public void aRejectedTokenIsReplacedOnce() throws Exception {
        Preferences preferences = new Preferences();
        preferences.values.put(SharedPreferencesUtils.REDGIFS_ACCESS_TOKEN, "expired");
        FakeRedgifs chain = new FakeRedgifs(gif(), "second", "second");

        Response response = new RedgifsAccessTokenAuthenticator(preferences).intercept(chain);

        assertEquals(200, response.code());
        assertEquals(3, chain.sent.size());
        assertEquals("bearer second", chain.sent.get(2).header("Authorization"));
        assertEquals("second", preferences.values.get(SharedPreferencesUtils.REDGIFS_ACCESS_TOKEN));
    }

    @Test
    public void otherHostsGetNoToken() throws Exception {
        Preferences preferences = new Preferences();
        preferences.values.put(SharedPreferencesUtils.REDGIFS_ACCESS_TOKEN, "secret");
        Request media = new Request.Builder().url("https://media.redgifs.com/Clip.mp4").build();
        FakeRedgifs chain = new FakeRedgifs(media, "secret");

        new RedgifsAccessTokenAuthenticator(preferences).intercept(chain);

        assertEquals(1, chain.sent.size());
        assertNull(chain.sent.get(0).header("Authorization"));
    }

    /** Just enough SharedPreferences for the authenticator. */
    private static class Preferences implements SharedPreferences {
        final Map<String, Object> values = new HashMap<>();

        @Override
        public Map<String, ?> getAll() {
            return values;
        }

        @Nullable
        @Override
        public String getString(String key, @Nullable String defValue) {
            Object value = values.get(key);
            return value == null ? defValue : (String) value;
        }

        @Nullable
        @Override
        public Set<String> getStringSet(String key, @Nullable Set<String> defValues) {
            return defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            return defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            return defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            return defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            return defValue;
        }

        @Override
        public boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override
        public Editor edit() {
            Map<String, Object> pending = new HashMap<>();
            return new Editor() {
                @Override
                public Editor putString(String key, @Nullable String value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putStringSet(String key, @Nullable Set<String> values) {
                    return this;
                }

                @Override
                public Editor putInt(String key, int value) {
                    return this;
                }

                @Override
                public Editor putLong(String key, long value) {
                    return this;
                }

                @Override
                public Editor putFloat(String key, float value) {
                    return this;
                }

                @Override
                public Editor putBoolean(String key, boolean value) {
                    return this;
                }

                @Override
                public Editor remove(String key) {
                    return this;
                }

                @Override
                public Editor clear() {
                    return this;
                }

                @Override
                public boolean commit() {
                    values.putAll(pending);
                    return true;
                }

                @Override
                public void apply() {
                    values.putAll(pending);
                }
            };
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }
    }
}
