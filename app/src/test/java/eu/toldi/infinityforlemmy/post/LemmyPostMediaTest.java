package eu.toldi.infinityforlemmy.post;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;

import eu.toldi.infinityforlemmy.media.Media;
import eu.toldi.infinityforlemmy.media.MediaLink;
import eu.toldi.infinityforlemmy.utils.MediaKind;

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
            Post post = ParsePost.parseBasicData(view);
            assertEquals(Post.VIDEO_TYPE, post.getPostType());
            assertEquals(new MediaLink.Page(MediaLink.Website.STREAMABLE, "ab12"), post.getVideoPage());
            assertNull(post.getVideoUrl());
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
        assertEquals(Arrays.asList(new Media("https://a.test/a.jpg", MediaKind.IMAGE, "a.jpg", "A"),
                new Media("https://a.test/b.jpg", MediaKind.IMAGE, "b.jpg", "B")), post.getGallery());
        assertEquals(markdown, post.getSelfText());
    }

    @Test public void picturesInTheTextAreToldFromPicturesOfTheirOwn() throws Exception {
        JSONObject view = view();
        JSONObject item = view.getJSONObject("post").put("url", JSONObject.NULL);
        assertFalse(ParsePost.parseBasicData(view).isMediaInText());
        item.put("body", "Look: ![A](https://a.test/a.jpg)");
        Post post = ParsePost.parseBasicData(view);
        assertEquals(Post.IMAGE_TYPE, post.getPostType());
        assertTrue(post.isMediaInText());
        item.put("url", "https://a.test/b.jpg");
        assertFalse(ParsePost.parseBasicData(view).isMediaInText());
    }

    @Test public void aGifInTheTextIsAGif() throws Exception {
        JSONObject view = view();
        view.getJSONObject("post").put("url", JSONObject.NULL).put("body", "![A](https://a.test/a.gif)");
        Post post = ParsePost.parseBasicData(view);
        assertEquals(Post.GIF_TYPE, post.getPostType());
        assertEquals("https://a.test/a.gif", post.getVideoUrl());
    }

    @Test public void aTextCanShowVideos() throws Exception {
        JSONObject view = view();
        JSONObject item = view.getJSONObject("post").put("url", JSONObject.NULL).put("body", "![A](https://a.test/a.mp4)");
        Post post = ParsePost.parseBasicData(view);
        assertEquals(Post.VIDEO_TYPE, post.getPostType());
        assertEquals("https://a.test/a.mp4", post.getVideoUrl());
        assertEquals("A", post.getAltText());
        assertTrue(post.getPreviews().isEmpty());
        item.put("body", "![A](https://a.test/a.mp4) ![](https://a.test/b.jpg)");
        post = ParsePost.parseBasicData(view);
        assertEquals(Post.GALLERY_TYPE, post.getPostType());
        assertEquals(Arrays.asList(new Media("https://a.test/a.mp4", MediaKind.VIDEO, "a.mp4", "A"),
                new Media("https://a.test/b.jpg", MediaKind.IMAGE, "b.jpg", "")), post.getGallery());
        assertTrue(post.getPreviews().isEmpty());
    }

    @Test public void aPostKnowsThePageItLinksToAndItsCrossposts() throws Exception {
        JSONObject view = view();
        view.getJSONObject("post").put("embed_title", "A page").put("embed_description", JSONObject.NULL);
        JSONObject other = view();
        other.getJSONObject("post").put("id", 77);
        other.getJSONObject("counts").put("comments", 5);
        Post post = ParsePost.readAnswer(new JSONObject().put("post_view", view).put("cross_posts", new JSONArray().put(other)).toString());
        assertEquals("A page", post.getPageTitle());
        assertEquals("", post.getPageDescription());
        assertEquals(1, post.getCrossposts().size());
        assertEquals(77, post.getCrossposts().get(0).id);
        assertEquals(5, post.getCrossposts().get(0).comments);
        // The answer to a vote does not name them.
        post.update(ParsePost.readAnswer(new JSONObject().put("post_view", view).toString()));
        assertEquals(1, post.getCrossposts().size());
    }

    @Test public void imgursVideosAreLinkedByTheirPages() throws Exception {
        JSONObject view = view();
        view.getJSONObject("post").put("url", "https://i.imgur.com/AbC123.gifv");
        Post post = ParsePost.parseBasicData(view);
        assertEquals(Post.VIDEO_TYPE, post.getPostType());
        assertEquals("https://i.imgur.com/AbC123.mp4", post.getVideoUrl());
        assertEquals("https://i.imgur.com/AbC123.gifv", post.getUrl());
        assertNull(post.getVideoPage());
        // An album is for its own screen.
        view.getJSONObject("post").put("url", "https://imgur.com/a/AbC123");
        assertEquals(Post.NO_PREVIEW_LINK_TYPE, ParsePost.parseBasicData(view).getPostType());
    }

    @Test public void aVideoWithoutThumbnailHasNoPreview() throws Exception {
        JSONObject view = view();
        view.getJSONObject("post").put("url", "https://a.test/a.mp4");
        assertTrue(ParsePost.parseBasicData(view).getPreviews().isEmpty());
        view.getJSONObject("post").put("url", "https://a.test/a.jpg");
        assertEquals("https://a.test/a.jpg", ParsePost.parseBasicData(view).getPreviews().get(0).getPreviewUrl());
    }

    @Test public void theSizeOfAThumbnailIsOnlyTakenFromItsOwnDetails() throws Exception {
        JSONObject view = view();
        view.getJSONObject("post").put("url", "https://a.test/a.jpg").put("thumbnail_url", "https://a.test/thumb");
        JSONObject details = new JSONObject().put("link", "https://a.test/thumb").put("width", 512).put("height", 256);
        Post.Preview preview = ParsePost.parseBasicData(view.put("image_details", details)).getPreviews().get(0);
        assertEquals(512, preview.getPreviewWidth());
        assertEquals(256, preview.getPreviewHeight());
        details.put("link", "https://a.test/other");
        assertEquals(0, ParsePost.parseBasicData(view).getPreviews().get(0).getPreviewWidth());
    }

    @Test public void unreadCommentsAreCountedWhereTheInstanceDoesSo() throws Exception {
        assertEquals(0, ParsePost.parseBasicData(view()).getNewComments());
        assertEquals(1, ParsePost.parseBasicData(view().put("unread_comments", 1)).getNewComments());
    }
}
