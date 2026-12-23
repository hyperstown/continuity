package eu.toldi.infinityforlemmy;

import android.app.Application;

import android.content.SharedPreferences;

import java.util.concurrent.TimeUnit;

import javax.inject.Named;
import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;
import eu.toldi.infinityforlemmy.apis.RedgifsAPI;
import eu.toldi.infinityforlemmy.apis.StreamableAPI;
import eu.toldi.infinityforlemmy.comment.LemmyCommentAPI;
import eu.toldi.infinityforlemmy.network.ImageProxyFallback;
import eu.toldi.infinityforlemmy.post.LemmyPostAPI;
import eu.toldi.infinityforlemmy.privatemessage.LemmyPrivateMessageAPI;
import eu.toldi.infinityforlemmy.utils.APIUtils;
import eu.toldi.infinityforlemmy.utils.ProxySettings;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import okhttp3.ConnectionPool;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;

@Module(includes = AppModule.class)
abstract class NetworkModule {


    @Provides
    @Named("base")
    @Singleton
    static OkHttpClient provideBaseOkhttp(Application application) {
        // Every API, media and Glide client derives from this one, so they all follow the proxy setting.
        return ProxySettings.apply(new OkHttpClient.Builder(), ProxySettings.preferences(application))
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    @Provides
    @Named("glide")
    @Singleton
    static OkHttpClient provideGlideOkHttp(@Named("base") OkHttpClient baseOkHttp,
                                           @Named("RedgifsAccessTokenAuthenticator") Interceptor redGifsAuthenticator) {
        return baseOkHttp.newBuilder()
                .addInterceptor(chain -> chain.proceed(
                        chain.request()
                                .newBuilder()
                                .header("User-Agent", APIUtils.USER_AGENT)
                                .build()
                ))
                .addInterceptor(new ImageProxyFallback())
                .addInterceptor(redGifsAuthenticator)
                .build();
    }

    @Provides
    @Named("base")
    @Singleton
    static RetrofitHolder provideBaseRetrofitHolder(@Named("base") OkHttpClient okHttpClient,
                                                    @Named("current_account") SharedPreferences currentAccountSharedPreferences,
                                                    @Named("default") SharedPreferences sharedPreferences) {
        RetrofitHolder holder = new RetrofitHolder(okHttpClient);
        // Screens also start without MainActivity, for example when Android restores one after it stopped the app,
        // so the client starts on the current account's instance, as MainActivity would set it.
        String token = currentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        String instance = token == null
                ? sharedPreferences.getString(SharedPreferencesUtils.ANONYMOUS_ACCOUNT_INSTANCE, APIUtils.API_BASE_URI)
                : currentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null);
        boolean bearer = currentAccountSharedPreferences.getBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, true);
        holder.setAccount(instance == null ? APIUtils.API_BASE_URI : instance, bearer ? token : null);
        return holder;
    }

    /*@Provides
    @Named("base")
    @Singleton
    static Retrofit provideBaseRetrofit(@Named("base") OkHttpClient okHttpClient) {
        return new Retrofit.Builder()
                .baseUrl(APIUtils.API_BASE_URI)
                .client(okHttpClient)
                .addConverterFactory(ScalarsConverterFactory.create())
                .addConverterFactory(SortTypeConverterFactory.create())
                .addCallAdapterFactory(GuavaCallAdapterFactory.create())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }*/

    @Provides
    static ConnectionPool provideConnectionPool() {
        return new ConnectionPool(0, 1, TimeUnit.NANOSECONDS);
    }

    @Provides
    @Named("no_oauth")
    static RetrofitHolder provideRetrofit(@Named("base") RetrofitHolder retrofit) {
        return retrofit;
    }

    /**
     * The current account's Lemmy instance, with the access token authenticator. Infinity pointed this client at
     * oauth.reddit.com; Continuity keeps every request that may carry the user's token on the instance that issued it.
     */
    @Provides
    @Named("oauth")
    static Retrofit provideOAuthRetrofit(@Named("base") RetrofitHolder retrofit,
                                         @Named("default") OkHttpClient okHttpClient) {
        return retrofit.getRetrofit().newBuilder()
                .client(okHttpClient)
                .build();
    }

    @Provides
    @Named("default")
    @Singleton
    static OkHttpClient provideOkHttpClient(@Named("base") OkHttpClient httpClient,
                                            @Named("base") RetrofitHolder retrofit,
                                            RedditDataRoomDatabase accountRoomDatabase,
                                            @Named("current_account") SharedPreferences currentAccountSharedPreferences,
                                            ConnectionPool connectionPool) {
        return httpClient.newBuilder()
                .authenticator(new AccessTokenAuthenticator(retrofit.getRetrofit(), accountRoomDatabase, currentAccountSharedPreferences))
                .connectionPool(connectionPool)
                .build();
    }

    @Provides
    @Named("oauth_without_authenticator")
    @Singleton
    static Retrofit provideOauthWithoutAuthenticatorRetrofit(@Named("base") RetrofitHolder retrofit) {
        // The current account's instance, like @Named("oauth").
        return retrofit.getRetrofit();
    }

    @Provides
    @Named("upload_media")
    @Singleton
    static Retrofit provideUploadMediaRetrofit(@Named("base") RetrofitHolder retrofit) {
        // Infinity uploaded to Reddit's S3 buckets. Continuity uploads through Lemmy's pict-rs, so nothing needs
        // this client; it stays on the current instance so no request can reach Reddit.
        return retrofit.getRetrofit();
    }

    @Provides
    @Named("upload_video")
    @Singleton
    static Retrofit provideUploadVideoRetrofit(@Named("base") RetrofitHolder retrofit) {
        // Infinity uploaded to Reddit's S3 buckets. Continuity uploads through Lemmy's pict-rs, so nothing needs
        // this client; it stays on the current instance so no request can reach Reddit.
        return retrofit.getRetrofit();
    }

    @Provides
    @Named("download_media")
    @Singleton
    static Retrofit provideDownloadRedditVideoRetrofit(@Named("base") RetrofitHolder retrofit) {
        return retrofit.getRetrofit().newBuilder()
                .baseUrl("http://localhost/")
                .build();
    }

    @Provides
    @Named("RedgifsAccessTokenAuthenticator")
    static Interceptor redgifsAccessTokenAuthenticator(@Named("current_account") SharedPreferences currentAccountSharedPreferences) {
        return new RedgifsAccessTokenAuthenticator(currentAccountSharedPreferences);
    }

    @Provides
    @Named("redgifs")
    @Singleton
    static Retrofit provideRedgifsRetrofit(@Named("RedgifsAccessTokenAuthenticator") Interceptor accessTokenAuthenticator,
                                           @Named("base") OkHttpClient httpClient,
                                           @Named("base") RetrofitHolder retrofit,
                                           ConnectionPool connectionPool) {
        OkHttpClient.Builder okHttpClientBuilder = httpClient.newBuilder()
                .addInterceptor(chain -> chain.proceed(
                        chain.request()
                                .newBuilder()
                                .header("User-Agent", APIUtils.USER_AGENT)
                                .build()
                ))
                .addInterceptor(accessTokenAuthenticator)
                .connectionPool(connectionPool);

        return retrofit.getRetrofit().newBuilder()
                .baseUrl(APIUtils.REDGIFS_API_BASE_URI)
                .client(okHttpClientBuilder.build())
                .build();
    }

    @Provides
    @Singleton
    static RedgifsAPI provideRedgifsAPI(@Named("redgifs") Retrofit redgifsRetrofit) {
        return redgifsRetrofit.create(RedgifsAPI.class);
    }

    @Provides
    @Named("imgur")
    @Singleton
    static Retrofit provideImgurRetrofit(@Named("base") RetrofitHolder retrofit) {
        return retrofit.getRetrofit().newBuilder()
                .baseUrl(APIUtils.IMGUR_API_BASE_URI)
                .build();
    }

    @Provides
    @Named("vReddIt")
    @Singleton
    static Retrofit provideVReddItRetrofit(@Named("base") RetrofitHolder retrofit) {
        return retrofit.getRetrofit().newBuilder()
                .baseUrl("http://localhost/")
                .build();
    }

    @Provides
    @Named("streamable")
    @Singleton
    static Retrofit provideStreamableRetrofit(@Named("base") RetrofitHolder retrofit) {
        return retrofit.getRetrofit().newBuilder()
                .baseUrl(APIUtils.STREAMABLE_API_BASE_URI)
                .build();
    }

    @Provides
    @Singleton
    static StreamableAPI provideStreamableApi(@Named("streamable") Retrofit streamableRetrofit) {
        return streamableRetrofit.create(StreamableAPI.class);
    }

    @Provides
    @Singleton
    static LemmyPostAPI providePostAPI(@Named("no_oauth") RetrofitHolder retrofitHolder) {
        return new LemmyPostAPI(retrofitHolder);
    }

    @Provides
    @Singleton
    static LemmyCommentAPI provideCommentAPI(@Named("no_oauth") RetrofitHolder retrofitHolder) {
        return new LemmyCommentAPI(retrofitHolder);
    }

    @Provides
    static LemmyPrivateMessageAPI provideLemmyPrivateMessageAPI(@Named("base") RetrofitHolder holder,
            @Named("current_account") SharedPreferences account) {
        String instance = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null);
        String token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        String name = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        boolean bearer = account.getBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, true);
        return new LemmyPrivateMessageAPI(name, instance == null || token == null ? null :
                holder.forAccount(instance, bearer ? token : null), bearer ? null : token);
    }

    @Provides
    @Named("lemmyVerse")
    @Singleton
    static Retrofit provideLemmyVerseRetrofit(@Named("base") RetrofitHolder retrofit) {
        return retrofit.getRetrofit().newBuilder()
                .baseUrl(APIUtils.LEMMYVERSE_API_BASE_URI)
                .build();
    }
}
