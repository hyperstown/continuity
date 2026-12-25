package eu.toldi.infinityforlemmy.media;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.ImgurAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.apis.RedgifsAPI;
import eu.toldi.infinityforlemmy.apis.StreamableAPI;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.utils.APIUtils;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.MediaKind;
import retrofit2.Call;
import retrofit2.Retrofit;

/** Asks websites for the files on their pages. */
@Singleton
public final class MediaLookup {
    /** What is on a page. */
    public static final class Found {
        /** Empty if the page has none. */
        public final String title;
        /** At least one */
        public final List<Media> media;

        Found(String title, List<Media> media) {
            this.title = title;
            this.media = media;
        }
    }

    private final Retrofit redgifs;
    private final Provider<StreamableAPI> streamable;
    private final Retrofit imgur;

    @Inject
    MediaLookup(@Named("redgifs") Retrofit redgifs, Provider<StreamableAPI> streamable, @Named("imgur") Retrofit imgur) {
        this.redgifs = redgifs;
        this.streamable = streamable;
        this.imgur = imgur;
    }

    /**
     * Looks for the file of a video that the post links to a page for, and lets the post remember it.
     *
     * @return the request. After it is cancelled, the listener is not called with a failure any more.
     */
    public Call<String> start(@NonNull Post post, ApiCall.Listener<Found> listener) {
        return start(post.getVideoPage(), new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Found found) {
                post.setVideoUrl(found.media.get(0).getAddress());
                listener.onSuccess(found);
            }

            @Override
            public void onFailure(LoadFailure failure) {
                listener.onFailure(failure);
            }
        });
    }

    /** @return the request, as above */
    public Call<String> start(MediaLink.Page page, ApiCall.Listener<Found> listener) {
        String id = page.getId();
        Call<String> call;
        switch (page.getWebsite()) {
            case REDGIFS:
                call = redgifs.create(RedgifsAPI.class).getRedgifsData(id);
                ApiCall.start(call, body -> readRedgifs(id, body), listener);
                return call;
            case STREAMABLE:
                call = streamable.get().getStreamableData(id);
                ApiCall.start(call, body -> readStreamable(id, body), listener);
                return call;
            case IMGUR_GALLERY:
                call = imgur.create(ImgurAPI.class).getGalleryImages(APIUtils.IMGUR_CLIENT_ID, id);
                break;
            case IMGUR_ALBUM:
                call = imgur.create(ImgurAPI.class).getAlbumImages(APIUtils.IMGUR_CLIENT_ID, id);
                break;
            default:
                call = imgur.create(ImgurAPI.class).getImage(APIUtils.IMGUR_CLIENT_ID, id);
        }
        ApiCall.start(call, MediaLookup::readImgur, listener);
        return call;
    }

    private static Found video(String title, String address, String fileName) {
        return new Found(title, Collections.singletonList(new Media(address, MediaKind.VIDEO, fileName, "")));
    }

    @VisibleForTesting
    static Found readRedgifs(String id, String body) throws JSONException {
        JSONObject addresses = new JSONObject(body).getJSONObject("gif").getJSONObject("urls");
        // Not every clip is there in HD.
        String address = addresses.has("hd") ? addresses.getString("hd") : addresses.getString("sd");
        // The HD address can be that of a copy without sound. The same name without "-silent" has it.
        int silent = address.indexOf("-silent");
        return video("", silent < 0 ? address : address.substring(0, silent) + ".mp4", "Redgifs-" + id + ".mp4");
    }

    @VisibleForTesting
    static Found readStreamable(String code, String body) throws JSONException {
        JSONObject page = new JSONObject(body);
        JSONObject files = page.getJSONObject("files");
        JSONObject file = files.optJSONObject("mp4");
        if (file == null || file.isNull("url")) {
            file = files.getJSONObject("mp4-mobile");
        }
        String address = file.getString("url");
        // Older answers leave out the protocol.
        return video(JSONUtils.text(page, "title"), address.startsWith("//") ? "https:" + address : address, "Streamable-" + code + ".mp4");
    }

    /** Reads an album, or a file of its own. Both can be in Imgur's gallery. */
    @VisibleForTesting
    static Found readImgur(String body) throws JSONException {
        JSONObject data = new JSONObject(body).getJSONObject("data");
        String title = JSONUtils.text(data, "title");
        JSONArray files = data.optJSONArray("images");
        if (files == null) {
            return new Found(title, Collections.singletonList(readImgurFile(data, JSONUtils.text(data, "description"))));
        }
        List<Media> media = new ArrayList<>();
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            media.add(readImgurFile(file, (JSONUtils.text(file, "title") + "\n" + JSONUtils.text(file, "description")).trim()));
        }
        if (media.isEmpty()) {
            throw new JSONException("There is nothing in this album");
        }
        return new Found(title, media);
    }

    private static Media readImgurFile(JSONObject file, String caption) throws JSONException {
        String name = "imgur-" + file.getString("id");
        // Imgur has its animations as videos, too, which are a lot smaller.
        String video = JSONUtils.text(file, "mp4");
        return video.isEmpty() ? new Media(file.getString("link"), MediaKind.IMAGE, name + ".jpg", caption)
                : new Media(video, MediaKind.VIDEO, name + ".mp4", caption);
    }
}
