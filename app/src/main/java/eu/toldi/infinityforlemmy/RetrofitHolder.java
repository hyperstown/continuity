package eu.toldi.infinityforlemmy;

import android.content.SharedPreferences;
import eu.toldi.infinityforlemmy.network.SortTypeConverterFactory;
import eu.toldi.infinityforlemmy.utils.APIUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.adapter.guava.GuavaCallAdapterFactory;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.converter.scalars.ScalarsConverterFactory;

public class RetrofitHolder {

    private volatile Retrofit retrofit;

    private final OkHttpClient okHttpClientBase;
    private volatile String baseURL = APIUtils.API_BASE_URI;

    public Retrofit getRetrofit() {
        return retrofit;
    }

    public Retrofit forAccount(String instanceUrl, String token) {
        return createRetrofit(clientForToken(instanceUrl, token), instanceUrl);
    }

    public synchronized void setAccount(String instanceUrl, String token) {
        OkHttpClient client = clientForToken(instanceUrl, token);
        Retrofit accountRetrofit = createRetrofit(client, instanceUrl);
        baseURL = instanceUrl;
        retrofit = accountRetrofit;
    }

    /** From now on, asks the instance of the current account, or the one that the user chose for reading without one. */
    public void useCurrentAccount(SharedPreferences settings, SharedPreferences currentAccount) {
        String token = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        String instance = token == null
                ? settings.getString(SharedPreferencesUtils.ANONYMOUS_ACCOUNT_INSTANCE, APIUtils.API_BASE_URI)
                : currentAccount.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, APIUtils.API_BASE_URI);
        boolean bearer = currentAccount.getBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, true);
        setAccount(instance, bearer ? token : null);
    }

    public String getBaseURL() {
        String result = baseURL;
        if (baseURL.endsWith("/")) {
            result = baseURL.substring(0, baseURL.length() - 1);
        }
        return result;
    }

    public RetrofitHolder(OkHttpClient okHttpClient) {
        this.okHttpClientBase = okHttpClient;
        this.retrofit = createRetrofit(okHttpClient, APIUtils.API_BASE_URI);
    }

    private static Retrofit createRetrofit(OkHttpClient okHttpClient, String baseUrl) {
        return new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(okHttpClient)
                .addConverterFactory(ScalarsConverterFactory.create())
                .addConverterFactory(SortTypeConverterFactory.create())
                .addCallAdapterFactory(GuavaCallAdapterFactory.create())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }

    private OkHttpClient clientForToken(String instanceUrl, String accessToken) {
        if (accessToken == null || accessToken.isEmpty()) return okHttpClientBase;
        OkHttpClient.Builder builder = okHttpClientBase.newBuilder();
        builder.addInterceptor(APIUtils.getOAuthInterceptor(okhttp3.HttpUrl.get(instanceUrl), accessToken));
        return builder.build();
    }

}
