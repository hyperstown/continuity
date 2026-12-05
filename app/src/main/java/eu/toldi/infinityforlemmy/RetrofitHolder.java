package eu.toldi.infinityforlemmy;

import eu.toldi.infinityforlemmy.network.SortTypeConverterFactory;
import eu.toldi.infinityforlemmy.utils.APIUtils;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.adapter.guava.GuavaCallAdapterFactory;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.converter.scalars.ScalarsConverterFactory;

public class RetrofitHolder {

    private volatile Retrofit retrofit;
    private OkHttpClient okHttpClient;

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
        okHttpClient = client;
        baseURL = instanceUrl;
        retrofit = accountRetrofit;
    }

    public synchronized void setBaseURL(String baseURL) {
        retrofit = createRetrofit(okHttpClient, baseURL);
        this.baseURL = baseURL;
    }

    public String getBaseURL() {
        String result = baseURL;
        if (baseURL.endsWith("/")) {
            result = baseURL.substring(0, baseURL.length() - 1);
        }
        return result;
    }

    public RetrofitHolder(OkHttpClient okHttpClient) {
        this.okHttpClient = okHttpClient;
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

    public synchronized void setAccessToken(String accessToken) {
        setAccount(baseURL, accessToken);
    }

    private OkHttpClient clientForToken(String instanceUrl, String accessToken) {
        if (accessToken == null || accessToken.isEmpty()) return okHttpClientBase;
        OkHttpClient.Builder builder = okHttpClientBase.newBuilder();
        builder.addInterceptor(APIUtils.getOAuthInterceptor(okhttp3.HttpUrl.get(instanceUrl), accessToken));
        return builder.build();
    }

}
