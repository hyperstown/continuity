package eu.toldi.infinityforlemmy;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

import eu.toldi.infinityforlemmy.utils.APIUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Signs Redgifs API requests with a temporary token from {@code /v2/auth/temporary}, which Redgifs hands out without
 * client credentials, and gets a new one when Redgifs rejects the stored token.
 *
 * <p>Redgifs ties a temporary token to the address and user agent that asked for it, so the token is requested
 * through the same chain as the API calls: the same proxy, and the User-Agent the client set.
 */
public class RedgifsAccessTokenAuthenticator implements Interceptor {
    private static final HttpUrl API = HttpUrl.get(APIUtils.REDGIFS_API_BASE_URI);
    static final String TEMPORARY_TOKEN_PATH = "/v2/auth/temporary";

    private final SharedPreferences mCurrentAccountSharedPreferences;

    public RedgifsAccessTokenAuthenticator(SharedPreferences currentAccountSharedPreferences) {
        this.mCurrentAccountSharedPreferences = currentAccountSharedPreferences;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        // Only the API takes the token; media hosts never need it.
        if (!request.url().host().equals(API.host())) {
            return chain.proceed(request);
        }

        String token;
        synchronized (this) {
            token = storedToken();
            if (token.isEmpty()) {
                token = fetchToken(chain);
            }
        }
        Response response = chain.proceed(signed(request, token));
        if (response.code() != 401 && response.code() != 400) {
            return response;
        }

        String freshToken;
        synchronized (this) {
            // Another request may have replaced the token while this one waited.
            String stored = storedToken();
            freshToken = stored.equals(token) ? fetchToken(chain) : stored;
        }
        if (freshToken.isEmpty() || freshToken.equals(token)) {
            return response;
        }
        response.close();
        return chain.proceed(signed(request, freshToken));
    }

    private String storedToken() {
        return mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.REDGIFS_ACCESS_TOKEN, "");
    }

    private static Request signed(Request request, String token) {
        if (token.isEmpty()) {
            return request;
        }
        return request.newBuilder().header(APIUtils.AUTHORIZATION_KEY, APIUtils.AUTHORIZATION_BASE + token).build();
    }

    /** Asks Redgifs for a temporary token and stores it; returns "" when that fails. */
    private String fetchToken(Chain chain) throws IOException {
        Request.Builder tokenRequest = new Request.Builder()
                .url(API.newBuilder().encodedPath(TEMPORARY_TOKEN_PATH).build());
        String userAgent = chain.request().header("User-Agent");
        if (userAgent != null) {
            tokenRequest.header("User-Agent", userAgent);
        }
        try (Response response = chain.proceed(tokenRequest.build())) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return "";
            }
            String token = new JSONObject(body.string()).optString("token", "");
            if (!token.isEmpty()) {
                mCurrentAccountSharedPreferences.edit().putString(SharedPreferencesUtils.REDGIFS_ACCESS_TOKEN, token).apply();
            }
            return token;
        } catch (JSONException e) {
            return "";
        }
    }
}
