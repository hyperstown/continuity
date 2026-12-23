package eu.toldi.infinityforlemmy.utils;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.network.ImageProxyFallback;
import okhttp3.HttpUrl;

/** The text in place of an image that did not load, and what a tap on it allows. */
public final class ImageLoadError {
    private ImageLoadError() {
    }

    /**
     * Shows the error. If the user's instance could not get the image, the text offers to load it from the server that
     * has it, and says what that server learns.
     *
     * @param image the image's address, as it was given to Glide
     */
    public static void show(@NonNull TextView view, @Nullable Object image) {
        Context context = view.getContext();
        String url = image instanceof String ? (String) image : null;
        String server = ImageProxyFallback.nextServer(url);
        if (server == null) {
            view.setTag(R.id.image_load_error, null);
            view.setText(R.string.error_loading_image_tap_to_retry);
        } else {
            view.setTag(R.id.image_load_error, url);
            view.setText(context.getString(R.string.instance_could_not_load_image, HttpUrl.get(url).host(), server));
        }
        view.setVisibility(View.VISIBLE);
    }

    /** Hides the error after a tap on it. The caller then loads the image again, now also from the server it offered. */
    public static void onTap(@NonNull TextView view) {
        Object url = view.getTag(R.id.image_load_error);
        if (url != null) {
            view.setTag(R.id.image_load_error, null);
            ImageProxyFallback.agree((String) url);
        }
        view.setVisibility(View.GONE);
    }
}
