package eu.toldi.infinityforlemmy.utils;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import androidx.annotation.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;

import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okio.BufferedSink;
import okio.Okio;
import okio.Source;
import retrofit2.Response;
import retrofit2.Retrofit;

public final class LemmyMediaUploader {
    private LemmyMediaUploader() { }

    public static String upload(Retrofit retrofit, String accessToken, ContentResolver resolver, Uri uri,
                                boolean allowVideo) throws IOException, JSONException {
        if (accessToken == null || accessToken.isEmpty() || uri == null) {
            throw new IOException("Sign in and select a file to upload.");
        }
        String mime = resolver.getType(uri);
        if (mime == null || !(mime.startsWith("image/") || (allowVideo && mime.startsWith("video/")))) {
            throw new IOException(allowVideo ? "Choose an image or video file." : "Choose an image file.");
        }
        MediaType type = MediaType.get(mime);
        String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
        String filename = extension == null ? "attachment" : "attachment." + extension;
        long length = sizeOf(resolver, uri);
        RequestBody body = new RequestBody() {
            @Override
            public MediaType contentType() {
                return type;
            }

            @Override
            public long contentLength() {
                return length;
            }

            @Override
            public void writeTo(@NonNull BufferedSink sink) throws IOException {
                InputStream stream = resolver.openInputStream(uri);
                if (stream == null) {
                    throw new IOException("Could not read the selected file.");
                }
                try (Source source = Okio.source(stream)) {
                    sink.writeAll(source);
                }
            }
        };

        MultipartBody.Part part = MultipartBody.Part.createFormData("images[]", filename, body);
        Response<String> response = retrofit.create(LemmyAPI.class).uploadMedia("Bearer " + accessToken, part).execute();
        if (!response.isSuccessful() || response.body() == null) {
            if (response.errorBody() != null) response.errorBody().close();
            throw new IOException(response.code() == 413 ? "The file is larger than this instance allows."
                    : "The instance rejected the upload (HTTP " + response.code() + ").");
        }
        String uploaded = new JSONObject(response.body()).getJSONArray("files").getJSONObject(0).getString("file");
        return retrofit.baseUrl().newBuilder("/pictrs/image/").addPathSegment(uploaded).build().toString();
    }

    private static long sizeOf(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            return cursor != null && cursor.moveToFirst() && !cursor.isNull(0) ? cursor.getLong(0) : -1;
        }
    }
}
