package eu.toldi.infinityforlemmy.post;

import static java.lang.Integer.max;

import android.graphics.BitmapFactory;
import android.os.Handler;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

import okhttp3.HttpUrl;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import eu.toldi.infinityforlemmy.community.BasicCommunityInfo;
import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown;
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher;
import eu.toldi.infinityforlemmy.postfilter.PostFilter;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.utils.DownloadFileName;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

/**
 * Created by alex on 3/21/18.
 */

public class ParsePost {
    private static final Pattern STREAMABLE_PATH = Pattern.compile("/(?:s/)?([A-Za-z0-9_]+)/?");

    public static LinkedHashSet<Post> parsePostsSync(String response, int nPosts, PostFilter postFilter,
                                                     List<String> readPostList, PostEnricher postEnricher) {
        LinkedHashSet<Post> newPosts = new LinkedHashSet<>();
        try {
            JSONObject jsonResponse = new JSONObject(response);
            JSONArray allPosts = jsonResponse.getJSONArray("posts");

            //Posts listing
            int size;
            if (nPosts < 0 || nPosts > allPosts.length()) {
                size = allPosts.length();
            } else {
                size = nPosts;
            }

            HashSet<String> readPostHashSet = null;
            if (readPostList != null) {
                readPostHashSet = new HashSet<>(readPostList);
            }
            for (int i = 0; i < size; i++) {
                try {

                    JSONObject data = allPosts.getJSONObject(i);
                    Post post = parseBasicData(data);
                    if (readPostHashSet != null && readPostHashSet.contains(String.valueOf(post.getId()))) {
                        post.markAsRead();
                    }
                    if (PostFilter.isPostAllowed(post, postFilter)) {
                        newPosts.add(post);
                    }

                } catch (JSONException e) {
                    e.printStackTrace();
                }
            }

            postEnricher.enrich(newPosts);

            return newPosts;
        } catch (JSONException e) {
            e.printStackTrace();
            return null;
        }
    }


    public static void parsePost(Executor executor, Handler handler, PostEnricher postEnricher,
                                 String response, ParsePostListener parsePostListener) {
        executor.execute(() -> {
            try {
                JSONObject allData = new JSONObject(response).getJSONObject("post_view");
                if (allData.length() == 0) {
                    handler.post(parsePostListener::onParsePostFail);
                    return;
                }

                Post post = parseBasicData(allData);
                postEnricher.enrich(List.of(post));
                handler.post(() -> parsePostListener.onParsePostSuccess(post));
            } catch (JSONException e) {
                e.printStackTrace();
                handler.post(parsePostListener::onParsePostFail);
            }
        });
    }

    public static void parseRandomPost(Executor executor, Handler handler, String response, boolean isNSFW,
                                       ParseRandomPostListener parseRandomPostListener) {
        executor.execute(() -> {
            try {
                JSONArray postsArray = new JSONObject(response).getJSONObject(JSONUtils.DATA_KEY).getJSONArray(JSONUtils.CHILDREN_KEY);
                if (postsArray.length() == 0) {
                    handler.post(parseRandomPostListener::onParseRandomPostFailed);
                } else {
                    JSONObject post = postsArray.getJSONObject(0).getJSONObject(JSONUtils.DATA_KEY);
                    String subredditName = post.getString(JSONUtils.SUBREDDIT_KEY);
                    String postId;
                    if (isNSFW) {
                        postId = post.getString(JSONUtils.ID_KEY);
                    } else {
                        postId = post.getString(JSONUtils.LINK_ID_KEY).substring("t3_".length());
                    }
                    handler.post(() -> parseRandomPostListener.onParseRandomPostSuccess(postId, subredditName));
                }
            } catch (JSONException e) {
                e.printStackTrace();
                handler.post(parseRandomPostListener::onParseRandomPostFailed);
            }
        });
    }

    public static Post parseBasicData(JSONObject data) throws JSONException {
        JSONObject post = data.getJSONObject("post");
        JSONObject creator = data.getJSONObject("creator");
        JSONObject community = data.getJSONObject("community");
        JSONObject counts = data.getJSONObject("counts");
        boolean isModerator = data.optBoolean("creator_is_moderator");
        boolean isAdmin = creator.optBoolean("admin") || data.optBoolean("creator_is_admin");

        int id = post.getInt("id");
        String subredditName = community.getString("name");
        String subredditNamePrefixed = LemmyUtils.actorID2FullName(community.getString("actor_id"));
        String author = creator.getString("name");
        String authorFull = LemmyUtils.actorID2FullName(creator.getString("actor_id"));
        long postTimeMillis = LemmyUtils.dateStringToMills(post.optString("published"));
        String title = post.getString("name").replace("&amp;", "&");
        String permalink = post.getString("ap_id");
        int upvotes = counts.getInt("upvotes");
        int downvotes = counts.getInt("downvotes");
        int voteType = 0;
        int nComments = counts.getInt("comments");
        int upvoteRatio = 100 * counts.getInt("upvotes") / max(counts.getInt("upvotes") + counts.getInt("downvotes"), 1);
        boolean nsfw = post.getBoolean("nsfw");
        boolean locked = post.getBoolean("locked");
        boolean saved = data.getBoolean("saved");
        boolean deleted = post.getBoolean("deleted");

        BasicUserInfo authorInfo = new BasicUserInfo(creator.getInt("id"), author, authorFull,
                creator.optString("avatar", ""), creator.optString("display_name", author));
        BasicCommunityInfo communityInfo = new BasicCommunityInfo(community.getInt("id"), subredditName,
                subredditNamePrefixed, community.optString("icon", ""), community.optString("title", subredditName));

        String url = post.isNull("url") ? "" : post.getString("url");
        HttpUrl media = HttpUrl.parse(url);
        String path = media == null ? "" : media.encodedPath().toLowerCase(Locale.ROOT);
        String contentType = post.optString("url_content_type").toLowerCase(Locale.ROOT);
        String body = post.isNull("body") ? "" : post.getString("body");
        String thumbnail = post.isNull("thumbnail_url") ? "" : post.getString("thumbnail_url");
        String streamCode = streamableCode(media);
        String host = media == null ? "" : media.host();
        String lastSegment = media == null ? "" : media.pathSegments().get(media.pathSize() - 1);
        boolean redGifs = (host.equals("redgifs.com") || host.endsWith(".redgifs.com")) && !lastSegment.isEmpty();
        int type;
        if (url.isEmpty()) {
            type = Post.TEXT_TYPE;
        } else if (streamCode != null || redGifs || contentType.startsWith("video/")
                || path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".gifv")) {
            type = Post.VIDEO_TYPE;
        } else if (contentType.startsWith("image/gif") || path.endsWith(".gif")) {
            type = Post.GIF_TYPE;
        } else if (contentType.startsWith("image/") || path.endsWith(".jpg") || path.endsWith(".jpeg")
                || path.endsWith(".png") || path.endsWith(".webp") || path.endsWith(".avif")) {
            type = Post.IMAGE_TYPE;
        } else {
            type = thumbnail.isEmpty() ? Post.NO_PREVIEW_LINK_TYPE : Post.LINK_TYPE;
        }

        Post result = new Post(id, communityInfo, authorInfo, postTimeMillis, title, url, permalink,
                downvotes, upvotes, type, voteType, nComments, upvoteRatio, nsfw, locked, saved, deleted,
                isModerator, isAdmin, "");
        result.setSelfText(body);
        result.setSelfTextPlain(body);
        // Feeds show this as plain text, so drop the Markdown syntax and anything a spoiler hides.
        result.setSelfTextPlainTrimmed(LemmyMarkdown.toPreviewText(body));

        if (type == Post.VIDEO_TYPE) {
            String videoUrl = url;
            if ((host.equals("imgur.com") || host.endsWith(".imgur.com")) && path.endsWith(".gifv")) {
                videoUrl = media.newBuilder().setPathSegment(media.pathSize() - 1,
                        lastSegment.substring(0, lastSegment.length() - 5) + ".mp4").build().toString();
                result.setIsImgur(true);
            }
            result.setVideoUrl(videoUrl);
            result.setVideoDownloadUrl(videoUrl);
            if (streamCode != null) {
                result.setIsStreamable(true);
                result.setStreamableShortCode(streamCode);
            } else if (redGifs) {
                result.setIsRedgifs(true);
                result.setRedgifsId(lastSegment.split("-", 2)[0].toLowerCase(Locale.ROOT));
            }
        } else if (type == Post.GIF_TYPE) {
            result.setVideoUrl(url);
        } else if (type == Post.TEXT_TYPE) {
            List<ImageInfo> images = extractImages(body);
            if (images.size() == 1) {
                result.setPostType(Post.IMAGE_TYPE);
                result.setUrl(images.get(0).imageUrl);
            } else if (images.size() > 1) {
                result.setPostType(Post.GALLERY_TYPE);
                ArrayList<Post.Gallery> gallery = new ArrayList<>();
                for (ImageInfo image : images) {
                    String fileName = DownloadFileName.fromUrl(image.imageUrl, "image.jpg");
                    gallery.add(new Post.Gallery("image/jpeg", image.imageUrl, "", fileName, image.caption, ""));
                }
                result.setGallery(gallery);
            }
            if (thumbnail.isEmpty() && !images.isEmpty()) thumbnail = images.get(0).imageUrl;
        }

        if (thumbnail.isEmpty() && (type == Post.IMAGE_TYPE || type == Post.GIF_TYPE || type == Post.VIDEO_TYPE)) {
            thumbnail = url;
        }
        if (!thumbnail.isEmpty()) result.getPreviews().add(new Post.Preview(thumbnail, 0, 0, "", ""));
        if (data.optBoolean("read")) result.markAsRead();
        int myVote = data.optInt("my_vote", 0);
        result.setVoteType(myVote);
        if (myVote == 1) result.setUpvotes(upvotes - 1);
        if (myVote == -1) result.setDownvotes(downvotes - 1);
        result.setFeaturedInCommunity(post.optBoolean("featured_community"));
        result.setFeaturedOnInstance(post.optBoolean("featured_local"));
        result.setAltText(post.isNull("alt_text") ? null : post.getString("alt_text"));
        result.setHidden(data.optBoolean("hidden"));
        return result;
    }

    public static String streamableCode(HttpUrl url) {
        if (url == null || !url.host().equals("streamable.com")) return null;
        Matcher match = STREAMABLE_PATH.matcher(url.encodedPath());
        return match.matches() ? match.group(1) : null;
    }

    private boolean isModerator(JSONArray moderators, String username) {
        for (int i = 0; i < moderators.length(); i++) {
            try {
                if (moderators.getJSONObject(i).getString("name").equals(username)) {
                    return true;
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return false;
    }

    public interface ParsePostsListingListener {
        void onParsePostsListingSuccess(LinkedHashSet<Post> newPostData, String lastItem);
        void onParsePostsListingFail();
    }

    public interface ParsePostListener {
        void onParsePostSuccess(Post post);

        void onParsePostFail();
    }

    public interface ParseRandomPostListener {
        void onParseRandomPostSuccess(String postId, String subredditName);

        void onParseRandomPostFailed();
    }

    public static int[] getImageDimension(String imageUrl) {


        HttpURLConnection urlConnection = null;
        try {
            URL url = new URL(imageUrl);
            urlConnection = (HttpURLConnection) url.openConnection();
            urlConnection.setDoInput(true);
            urlConnection.connect();
            InputStream input = urlConnection.getInputStream();

            //Just decode image size, not the image itself
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(input, null, options);

            return new int[]{options.outWidth, options.outHeight};
        } catch (IOException e) {
            Log.e("getImageDimension", "Error reading image dimensions", e);
            return new int[]{0, 0};
        } finally {
            if (urlConnection != null) {
                urlConnection.disconnect();
            }
        }
    }

    static class ImageInfo {
        private String caption;
        private String imageUrl;

        public ImageInfo(String caption, String imageUrl) {
            this.caption = caption;
            this.imageUrl = imageUrl;
        }

        public String getCaption() {
            return caption;
        }

        public String getImageUrl() {
            return imageUrl;
        }
    }


    public static List<ImageInfo> extractImages(String markdown) {
        List<ImageInfo> images = new ArrayList<>();

        // Regular expression to match markdown image syntax ![alt text](image URL)
        Pattern pattern = Pattern.compile("!\\[(.*?)\\]\\((.*?)\\)");
        Matcher matcher = pattern.matcher(markdown);

        // Find all matches and extract image URLs and captions
        while (matcher.find()) {
            String caption = matcher.group(1);
            String imageUrl = matcher.group(2);
            images.add(new ImageInfo(caption, imageUrl));
        }

        return images;
    }
}
