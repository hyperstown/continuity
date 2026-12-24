package eu.toldi.infinityforlemmy.post;

import android.os.Handler;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import eu.toldi.infinityforlemmy.community.BasicCommunityInfo;
import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown;
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.utils.DownloadFileName;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.MediaKind;
import okhttp3.HttpUrl;

/** Reads the posts in Lemmy's answers. */
public final class ParsePost {
    private static final Pattern STREAMABLE_PATH = Pattern.compile("/(?:s/)?([A-Za-z0-9_]+)/?");

    private ParsePost() {
    }

    public static void parsePost(Executor executor, Handler handler, PostEnricher postEnricher,
                                 String response, ParsePostListener parsePostListener) {
        executor.execute(() -> {
            try {
                Post post = readAnswer(response);
                postEnricher.enrich(Collections.singletonList(post));
                handler.post(() -> parsePostListener.onParsePostSuccess(post));
            } catch (JSONException e) {
                e.printStackTrace();
                handler.post(parsePostListener::onParsePostFail);
            }
        });
    }

    /** Reads Lemmy's answer to a change of a post. */
    public static Post readAnswer(String body) throws JSONException {
        return parseBasicData(new JSONObject(body).getJSONObject("post_view"));
    }

    /** Reads a post as it is in Lemmy's lists of posts. */
    public static Post parseBasicData(JSONObject view) throws JSONException {
        JSONObject post = view.getJSONObject("post");
        JSONObject creator = view.getJSONObject("creator");
        JSONObject community = view.getJSONObject("community");
        JSONObject counts = view.getJSONObject("counts");

        String author = creator.getString("name");
        String communityName = community.getString("name");
        Post result = new Post(post.getInt("id"),
                new BasicCommunityInfo(community.getInt("id"), communityName,
                        LemmyUtils.fullName(communityName, community.getString("actor_id")),
                        JSONUtils.text(community, "icon", ""), JSONUtils.text(community, "title", communityName)),
                new BasicUserInfo(creator.getInt("id"), author, LemmyUtils.fullName(author, creator.getString("actor_id")),
                        JSONUtils.text(creator, "avatar", ""), JSONUtils.text(creator, "display_name", author)));

        String body = JSONUtils.text(post, "body", "");
        result.title = post.getString("name");
        result.url = JSONUtils.text(post, "url", "");
        result.altText = JSONUtils.text(post, "alt_text", null);
        result.permalink = post.getString("ap_id");
        result.postTimeMillis = LemmyUtils.dateStringToMills(JSONUtils.text(post, "published", null));
        result.editedTimeMillis = LemmyUtils.dateStringToMills(JSONUtils.text(post, "updated", null));
        result.selfText = body;
        result.setSelfTextPlain(body);
        // Feeds show this as plain text, so drop the Markdown syntax and anything a spoiler hides.
        result.setSelfTextPlainTrimmed(LemmyMarkdown.toPreviewText(body));

        result.nsfw = post.optBoolean("nsfw");
        result.communityNsfw = community.optBoolean("nsfw");
        result.locked = post.optBoolean("locked");
        result.deleted = post.optBoolean("deleted");
        result.removed = post.optBoolean("removed");
        result.featuredInCommunity = post.optBoolean("featured_community");
        result.featuredOnInstance = post.optBoolean("featured_local");
        result.saved = view.optBoolean("saved");
        result.hidden = view.optBoolean("hidden");
        result.setRead(view.optBoolean("read"));

        result.moderator = view.optBoolean("creator_is_moderator");
        result.admin = view.optBoolean("creator_is_admin") || creator.optBoolean("admin");
        result.authorBot = creator.optBoolean("bot_account");
        result.authorBanned = view.optBoolean("creator_banned_from_community") || creator.optBoolean("banned");

        int upvotes = counts.getInt("upvotes");
        int downvotes = counts.getInt("downvotes");
        result.nComments = counts.getInt("comments");
        result.newComments = view.optInt("unread_comments");
        result.upvoteRatio = 100 * upvotes / Math.max(upvotes + downvotes, 1);
        result.voteType = view.optInt("my_vote", 0);
        result.upvotes = result.voteType == 1 ? upvotes - 1 : upvotes;
        result.downvotes = result.voteType == -1 ? downvotes - 1 : downvotes;

        readMedia(result, post, body, view.optJSONObject("image_details"));
        return result;
    }

    /**
     * Finds out what the post shows: a picture, a video, a page, or only its text.
     *
     * @param details what the instance knows about the thumbnail, if anything
     */
    private static void readMedia(Post result, JSONObject post, String body, @Nullable JSONObject details) {
        String url = result.url;
        String thumbnail = JSONUtils.text(post, "thumbnail_url", "");
        if (url.isEmpty()) {
            result.postType = Post.TEXT_TYPE;
            List<LemmyMarkdown.Picture> pictures = LemmyMarkdown.getPictures(body);
            if (pictures.size() == 1) {
                LemmyMarkdown.Picture picture = pictures.get(0);
                result.postType = Post.IMAGE_TYPE;
                result.url = picture.url;
                result.altText = picture.altText;
                if (MediaKind.of(null, picture.url) == MediaKind.GIF) {
                    result.postType = Post.GIF_TYPE;
                    result.setVideoUrl(picture.url);
                }
            } else if (pictures.size() > 1) {
                result.postType = Post.GALLERY_TYPE;
                ArrayList<Post.Gallery> gallery = new ArrayList<>();
                for (LemmyMarkdown.Picture picture : pictures) {
                    gallery.add(new Post.Gallery(MediaKind.of(null, picture.url) == MediaKind.GIF ? "image/gif" : "image/jpeg",
                            picture.url, "", DownloadFileName.fromUrl(picture.url, "image.jpg"), picture.altText, ""));
                }
                result.setGallery(gallery);
            }
            result.mediaInText = !pictures.isEmpty();
            if (thumbnail.isEmpty() && !pictures.isEmpty()) {
                thumbnail = pictures.get(0).url;
            }
        } else {
            HttpUrl address = HttpUrl.parse(url);
            MediaKind kind = MediaKind.of(JSONUtils.text(post, "url_content_type", null), url);
            String streamable = streamableCode(address);
            String host = address == null ? "" : address.host();
            String lastSegment = address == null ? "" : address.pathSegments().get(address.pathSize() - 1);
            boolean isRedgifs = (host.equals("redgifs.com") || host.endsWith(".redgifs.com")) && !lastSegment.isEmpty();
            if (streamable != null || isRedgifs || kind == MediaKind.VIDEO) {
                result.postType = Post.VIDEO_TYPE;
                String video = url;
                if (host.equals("imgur.com") || host.endsWith(".imgur.com")) {
                    video = imgurVideo(address).toString();
                    result.setIsImgur(true);
                } else if (streamable != null) {
                    result.setIsStreamable(true);
                    result.setStreamableShortCode(streamable);
                } else if (isRedgifs) {
                    result.setIsRedgifs(true);
                    result.setRedgifsId(lastSegment.split("-", 2)[0].toLowerCase(Locale.ROOT));
                }
                result.setVideoUrl(video);
                result.setVideoDownloadUrl(video);
            } else if (kind == MediaKind.GIF) {
                result.postType = Post.GIF_TYPE;
                result.setVideoUrl(url);
            } else if (kind == MediaKind.IMAGE) {
                result.postType = Post.IMAGE_TYPE;
            } else {
                result.postType = thumbnail.isEmpty() ? Post.NO_PREVIEW_LINK_TYPE : Post.LINK_TYPE;
            }
            if (thumbnail.isEmpty() && (result.postType == Post.IMAGE_TYPE || result.postType == Post.GIF_TYPE)) {
                thumbnail = url;
            }
        }
        if (!thumbnail.isEmpty()) {
            boolean isDescribed = details != null && thumbnail.equals(details.optString("link"));
            result.getPreviews().add(new Post.Preview(thumbnail, isDescribed ? details.optInt("width") : 0,
                    isDescribed ? details.optInt("height") : 0, "", ""));
        }
    }

    /** Imgur shows a page at its .gifv addresses. The video itself has the same address with .mp4. */
    public static HttpUrl imgurVideo(HttpUrl url) {
        int last = url.pathSize() - 1;
        return url.newBuilder().setPathSegment(last, url.pathSegments().get(last).replaceFirst("(?i)\\.gifv$", ".mp4")).build();
    }

    @Nullable
    public static String streamableCode(@Nullable HttpUrl url) {
        if (url == null || !url.host().equals("streamable.com")) return null;
        Matcher match = STREAMABLE_PATH.matcher(url.encodedPath());
        return match.matches() ? match.group(1) : null;
    }

    public interface ParsePostListener {
        void onParsePostSuccess(Post post);

        void onParsePostFail();
    }
}
