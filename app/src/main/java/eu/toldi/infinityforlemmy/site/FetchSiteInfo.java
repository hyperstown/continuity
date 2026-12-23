package eu.toldi.infinityforlemmy.site;

import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import retrofit2.Retrofit;

public class FetchSiteInfo {

    /** Asks an instance about itself. */
    public static void fetchSiteInfo(Retrofit retrofit, ApiCall.Listener<SiteInfo> listener) {
        fetchSiteInfo(retrofit, null, listener);
    }

    /** Asks an instance about itself and the owner of a token. There is no user when it does not accept the token. */
    public static void fetchSiteInfo(RetrofitHolder retrofit, String instance, String token, ApiCall.Listener<SiteInfo> listener) {
        fetchSiteInfo(retrofit.forAccount(instance, token), null, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(SiteInfo site) {
                if (site.getUser() == null && !site.supportsBearerAuth()) {
                    // Before Lemmy 0.19 the token had to be a parameter.
                    fetchSiteInfo(retrofit.forAccount(instance, null), token, listener);
                } else {
                    listener.onSuccess(site);
                }
            }

            @Override
            public void onFailure(LoadFailure failure) {
                listener.onFailure(failure);
            }
        });
    }

    private static void fetchSiteInfo(Retrofit retrofit, @Nullable String token, ApiCall.Listener<SiteInfo> listener) {
        ApiCall.start(retrofit.create(LemmyAPI.class).getSiteInfo(token), SiteInfo::parseSiteInfo, listener);
    }
}
