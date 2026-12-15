package eu.toldi.infinityforlemmy.account;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

import java.util.List;

import okhttp3.HttpUrl;

public class UploadedImageTest {
    @Test
    public void readsUploadsAndBuildsTheirAddresses() throws Exception {
        List<UploadedImage> images = UploadedImage.parse(new JSONObject("{\"images\":[{\"local_image\":{"
                + "\"local_user_id\":2,\"pictrs_alias\":\"a1b2.png\",\"pictrs_delete_token\":\"tok\","
                + "\"published\":\"2026-12-01T10:00:00Z\"},\"person\":{\"id\":2}}]}"));
        assertEquals(1, images.size());
        assertEquals("tok", images.get(0).getDeleteToken());
        assertEquals("https://lemmy.test/pictrs/image/a1b2.png",
                images.get(0).url(HttpUrl.get("https://lemmy.test/")));
        assertEquals(0, UploadedImage.parse(new JSONObject("{}")).size());
    }
}
