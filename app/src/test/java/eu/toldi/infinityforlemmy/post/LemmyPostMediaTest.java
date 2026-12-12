package eu.toldi.infinityforlemmy.post;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class LemmyPostMediaTest {
    private JSONObject view() throws Exception {
        JSONObject post = new JSONObject().put("id", 1).put("name", "Post").put("ap_id", "https://a.test/post/1")
                .put("nsfw", false).put("locked", false).put("deleted", false).put("body", "Caption");
        return new JSONObject().put("post", post).put("saved", false).put("creator_is_moderator", false)
                .put("creator", new JSONObject().put("id", 2).put("name", "alice").put("actor_id", "https://a.test/u/alice"))
                .put("community", new JSONObject().put("id", 3).put("name", "art").put("actor_id", "https://b.test/c/art"))
                .put("counts", new JSONObject().put("upvotes", 1).put("downvotes", 0).put("comments", 2));
    }

    @Test public void postsWithoutCreatorRoleFieldsRemainVisible() throws Exception {
        JSONObject view = view();
        view.remove("creator_is_moderator");
        Post post = ParsePost.parseBasicData(view);
        assertEquals("Post", post.getTitle());
        assertFalse(post.isModerator());
        assertFalse(post.isAdmin());
    }

    @Test public void videoWithLemmyThumbnailKeepsUploadAndCaption() throws Exception {
        JSONObject view = view();
        String url = "https://a.test/pictrs/123.MP4?download=1";
        view.getJSONObject("post").put("url", url).put("thumbnail_url", "https://a.test/thumb")
                .put("alt_text", "A passing train");
        Post post = ParsePost.parseBasicData(view);
        assertEquals(Post.VIDEO_TYPE, post.getPostType());
        assertEquals(url, post.getVideoDownloadUrl());
        assertEquals(url, post.getVideoUrl());
        assertEquals("https://a.test/thumb", post.getPreviews().get(0).getPreviewUrl());
        assertEquals("A passing train", post.getAltText());
        assertEquals("Caption", post.getSelfText());
    }

    @Test public void extensionlessMediaUsesServerTypeAndNullThumbnailIsValid() throws Exception {
        JSONObject view = view();
        JSONObject item = view.getJSONObject("post").put("url", "https://a.test/123").put("thumbnail_url", JSONObject.NULL);
        item.put("url_content_type", "video/webm");
        assertEquals(Post.VIDEO_TYPE, ParsePost.parseBasicData(view).getPostType());
        item.put("url_content_type", "image/png");
        assertEquals(Post.IMAGE_TYPE, ParsePost.parseBasicData(view).getPostType());
        item.put("url_content_type", "text/html");
        assertEquals(Post.NO_PREVIEW_LINK_TYPE, ParsePost.parseBasicData(view).getPostType());
    }

    @Test public void streamableSharesIgnoreQueryAndHandleTrailingSlash() throws Exception {
        JSONObject view = view();
        for (String path : new String[]{"/ab12?src=share", "/s/ab12/?src=share#t=1"}) {
            view.getJSONObject("post").put("url", "https://streamable.com" + path);
            assertEquals("ab12", ParsePost.parseBasicData(view).getStreamableShortCode());
        }
        view.getJSONObject("post").put("url", "https://streamable.com/");
        assertEquals(Post.NO_PREVIEW_LINK_TYPE, ParsePost.parseBasicData(view).getPostType());
    }

    @Test public void markdownGalleryKeepsTheOriginalBody() throws Exception {
        JSONObject view = view();
        String markdown = "![A](https://a.test/a.jpg) and ![B](https://a.test/b.jpg)";
        view.getJSONObject("post").put("url", JSONObject.NULL).put("body", markdown);
        Post post = ParsePost.parseBasicData(view);
        assertEquals(Post.GALLERY_TYPE, post.getPostType());
        assertEquals(2, post.getGallery().size());
        assertEquals(markdown, post.getSelfText());
    }
}
