package eu.toldi.infinityforlemmy.post;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import org.json.JSONException;
import org.json.JSONObject;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.apis.RedgifsAPI;
import eu.toldi.infinityforlemmy.apis.StreamableAPI;
import retrofit2.Call;
import retrofit2.Retrofit;

/** Finds the files of videos of which only the page is linked, on Redgifs and Streamable. */
@Singleton
public final class VideoLookup {
    public static final class Video {
        public final String address;
        /** Empty if the page does not name it. */
        public final String title;

        Video(String address, String title) {
            this.address = address;
            this.title = title;
        }
    }

    private final Provider<StreamableAPI> streamable;
    private final Retrofit redgifs;

    @Inject
    VideoLookup(@Named("redgifs") Retrofit redgifs, Provider<StreamableAPI> streamable) {
        this.redgifs = redgifs;
        this.streamable = streamable;
    }

    /** Whether the file of the post's video is not known yet. */
    public static boolean isNeededFor(Post post) {
        return (post.isRedgifs() || post.isStreamable()) && !post.isLoadVideoSuccess();
    }

    /**
     * Looks for the file of the post's video, and lets the post remember it.
     *
     * @return the request. After it is cancelled, the listener is not called with a failure any more.
     */
    public Call<String> start(@NonNull Post post, ApiCall.Listener<Video> listener) {
        ApiCall.Listener<Video> finder = new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Video video) {
                post.setVideoUrl(video.address);
                post.setVideoDownloadUrl(video.address);
                post.setLoadVideoSuccess(true);
                listener.onSuccess(video);
            }

            @Override
            public void onFailure(LoadFailure failure) {
                listener.onFailure(failure);
            }
        };
        return post.isRedgifs() ? findOnRedgifs(post.getRedgifsId(), finder) : findOnStreamable(post.getStreamableShortCode(), finder);
    }

    public Call<String> findOnRedgifs(String id, ApiCall.Listener<Video> listener) {
        Call<String> call = redgifs.create(RedgifsAPI.class).getRedgifsData(id);
        ApiCall.start(call, VideoLookup::readRedgifs, listener);
        return call;
    }

    public Call<String> findOnStreamable(String code, ApiCall.Listener<Video> listener) {
        Call<String> call = streamable.get().getStreamableData(code);
        ApiCall.start(call, VideoLookup::readStreamable, listener);
        return call;
    }

    @VisibleForTesting
    static Video readRedgifs(String body) throws JSONException {
        JSONObject addresses = new JSONObject(body).getJSONObject("gif").getJSONObject("urls");
        // Not every clip is there in HD.
        String address = addresses.has("hd") ? addresses.getString("hd") : addresses.getString("sd");
        // The HD address can be that of a copy without sound. The same name without "-silent" has it.
        int silent = address.indexOf("-silent");
        return new Video(silent < 0 ? address : address.substring(0, silent) + ".mp4", "");
    }

    @VisibleForTesting
    static Video readStreamable(String body) throws JSONException {
        JSONObject page = new JSONObject(body);
        JSONObject files = page.getJSONObject("files");
        JSONObject file = files.optJSONObject("mp4");
        if (file == null || file.isNull("url")) {
            file = files.getJSONObject("mp4-mobile");
        }
        String address = file.getString("url");
        // Older answers leave out the protocol.
        return new Video(address.startsWith("//") ? "https:" + address : address, page.isNull("title") ? "" : page.optString("title"));
    }
}
