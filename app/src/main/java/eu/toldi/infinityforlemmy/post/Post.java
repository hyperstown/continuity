package eu.toldi.infinityforlemmy.post;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Objects;

import eu.toldi.infinityforlemmy.community.BasicCommunityInfo;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;

public class Post implements Parcelable, Cloneable {
    public static final int TEXT_TYPE = 0;
    public static final int IMAGE_TYPE = 1;
    public static final int LINK_TYPE = 2;
    public static final int VIDEO_TYPE = 3;
    public static final int GIF_TYPE = 4;
    public static final int NO_PREVIEW_LINK_TYPE = 5;
    public static final int GALLERY_TYPE = 6;
    public static final Creator<Post> CREATOR = new Creator<Post>() {
        @Override
        public Post createFromParcel(Parcel in) {
            return new Post(in);
        }

        @Override
        public Post[] newArray(int size) {
            return new Post[size];
        }
    };
    private final int id;
    private final BasicCommunityInfo communityInfo;
    private final BasicUserInfo author;
    String title;
    String altText;
    String selfText;
    private String selfTextPlain;
    private String selfTextPlainTrimmed;
    String url;
    private String videoUrl;
    private String videoDownloadUrl;
    private String redgifsId;
    private String streamableShortCode;
    private boolean isImgur;
    private boolean isRedgifs;
    private boolean isStreamable;
    private boolean loadVideoSuccess;
    String permalink;
    long postTimeMillis;
    /** When the author last changed the post, 0 if never. */
    long editedTimeMillis;
    /** The votes of others: the own vote is only in voteType. */
    int downvotes;
    int upvotes;
    int postType;
    int voteType;
    int nComments;
    /** Comments that the user has not seen yet, as far as the instance knows. For a post that was never opened, all of them. */
    int newComments;
    int upvoteRatio;
    boolean hidden;
    /** Whether the post itself is marked as NSFW. */
    boolean nsfw;
    /** Whether everything in the community counts as NSFW. */
    boolean communityNsfw;
    boolean featuredInCommunity;
    boolean featuredOnInstance;
    boolean locked;
    boolean saved;
    private boolean isRead;
    boolean deleted;
    /** Whether a moderator or administrator removed the post. */
    boolean removed;
    boolean moderator;
    boolean admin;
    boolean authorBot;
    /** Whether the author is banned from the community or the whole instance. */
    boolean authorBanned;
    /** Whether the picture or the gallery comes from the text of the post. */
    boolean mediaInText;
    /** The address of the picture that the instance keeps for the link, "" without one. */
    String thumbnailUrl = "";
    /** The instance's number for the language of the post, 0 if nobody said which it is. */
    int languageId;
    private ArrayList<Preview> previews = new ArrayList<>();
    private ArrayList<Gallery> gallery = new ArrayList<>();

    Post(int id, BasicCommunityInfo communityInfo, BasicUserInfo author) {
        this.id = id;
        this.communityInfo = communityInfo;
        this.author = author;
    }

    protected Post(Parcel in) {
        id = in.readInt();
        communityInfo = in.readParcelable(BasicCommunityInfo.class.getClassLoader());
        author = in.readParcelable(BasicUserInfo.class.getClassLoader());
        postTimeMillis = in.readLong();
        editedTimeMillis = in.readLong();
        title = in.readString();
        altText = in.readString();
        selfText = in.readString();
        selfTextPlain = in.readString();
        selfTextPlainTrimmed = in.readString();
        url = in.readString();
        videoUrl = in.readString();
        videoDownloadUrl = in.readString();
        redgifsId = in.readString();
        streamableShortCode = in.readString();
        isImgur = in.readByte() != 0;
        isRedgifs = in.readByte() != 0;
        isStreamable = in.readByte() != 0;
        loadVideoSuccess = in.readByte() != 0;
        permalink = in.readString();
        downvotes = in.readInt();
        upvotes = in.readInt();
        postType = in.readInt();
        voteType = in.readInt();
        nComments = in.readInt();
        newComments = in.readInt();
        upvoteRatio = in.readInt();
        hidden = in.readByte() != 0;
        nsfw = in.readByte() != 0;
        communityNsfw = in.readByte() != 0;
        featuredInCommunity = in.readByte() != 0;
        featuredOnInstance = in.readByte() != 0;
        locked = in.readByte() != 0;
        saved = in.readByte() != 0;
        deleted = in.readByte() != 0;
        removed = in.readByte() != 0;
        isRead = in.readByte() != 0;
        moderator = in.readByte() != 0;
        admin = in.readByte() != 0;
        authorBot = in.readByte() != 0;
        authorBanned = in.readByte() != 0;
        mediaInText = in.readByte() != 0;
        thumbnailUrl = in.readString();
        languageId = in.readInt();
        in.readTypedList(previews, Preview.CREATOR);
        in.readTypedList(gallery, Gallery.CREATOR);
    }

    public int getId() {
        return id;
    }

    public String getSubredditName() {
        return communityInfo.getDisplayName();
    }

    public String getSubredditNamePrefixed() {
        return communityInfo.getQualifiedName();
    }

    public String getSubredditIconUrl() {
        return communityInfo.getIcon();
    }

    public String getAuthor() {
        return author.getDisplayName();
    }

    public String getAuthorNamePrefixed() {
        return author.getQualifiedName();
    }

    public String getAuthorIconUrl() {
        return (author.getAvatar() == null) ? "" : author.getAvatar();
    }

    public long getPostTimeMillis() {
        return postTimeMillis;
    }

    public String getTitle() {
        return title;
    }

    public String getAltText() {
        return altText;
    }

    public void setAltText(String altText) {
        this.altText = altText;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSelfText() {
        return selfText;
    }

    public void setSelfText(String selfText) {
        this.selfText = selfText;
    }

    public String getSelfTextPlain() {
        return selfTextPlain;
    }

    public void setSelfTextPlain(String selfTextPlain) {
        this.selfTextPlain = selfTextPlain;
    }

    public String getSelfTextPlainTrimmed() {
        return selfTextPlainTrimmed;
    }

    public void setSelfTextPlainTrimmed(String selfTextPlainTrimmed) {
        this.selfTextPlainTrimmed = selfTextPlainTrimmed;
    }

    public int getDownvotes() {
        return downvotes;
    }

    public void setDownvotes(int downvotes) {
        this.downvotes = downvotes;
    }

    public int getUpvotes() {
        return upvotes;
    }

    public void setUpvotes(int upvotes) {
        this.upvotes = upvotes;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    /** What the post links to as its author entered it: empty if its picture only comes from its text. */
    public String getLink() {
        return mediaInText ? "" : url;
    }

    public String getVideoUrl() {
        return videoUrl;
    }

    public void setVideoUrl(String videoUrl) {
        this.videoUrl = videoUrl;
    }

    public String getVideoDownloadUrl() {
        return videoDownloadUrl;
    }

    public void setVideoDownloadUrl(String videoDownloadUrl) {
        this.videoDownloadUrl = videoDownloadUrl;
    }

    public String getRedgifsId() {
        return redgifsId;
    }

    public void setRedgifsId(String redgifsId) {
        this.redgifsId = redgifsId;
    }

    public String getStreamableShortCode() {
        return streamableShortCode;
    }

    public void setStreamableShortCode(String shortCode) {
        this.streamableShortCode = shortCode;
    }

    public void setIsImgur(boolean isImgur) {
        this.isImgur = isImgur;
    }

    public boolean isImgur() {
        return isImgur;
    }

    public boolean isRedgifs() {
        return isRedgifs;
    }

    public void setIsRedgifs(boolean isRedgifs) {
        this.isRedgifs = isRedgifs;
    }

    public boolean isStreamable() {
        return isStreamable;
    }

    public void setIsStreamable(boolean isStreamable) {
        this.isStreamable = isStreamable;
    }

    public boolean isLoadVideoSuccess() {
        return loadVideoSuccess;
    }

    public void setLoadVideoSuccess(boolean loadVideoSuccess) {
        this.loadVideoSuccess = loadVideoSuccess;
    }

    public String getPermalink() {
        return permalink;
    }

    public boolean isModerator() {
        return moderator;
    }

    public boolean isAdmin() {
        return admin;
    }

    public int getScore() {
        return upvotes - downvotes;
    }

    public int getPostType() {
        return postType;
    }

    public void setPostType(int postType) {
        this.postType = postType;
    }

    public int getVoteType() {
        return voteType;
    }

    public void setVoteType(int voteType) {
        this.voteType = voteType;
    }

    public int getNComments() {
        return nComments;
    }

    public void setNComments(int nComments) {
        this.nComments = nComments;
    }

    public int getNewComments() {
        return newComments;
    }

    public void setNewComments(int newComments) {
        this.newComments = newComments;
    }

    public int getUpvoteRatio() {
        return upvoteRatio;
    }

    public void setUpvoteRatio(int upvoteRatio) {
        this.upvoteRatio = upvoteRatio;
    }

    public boolean isHidden() {
        return hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    /** Whether to treat the post as NSFW, for its own sake or for its community's. */
    public boolean isNSFW() {
        return nsfw || communityNsfw;
    }

    public boolean isMarkedAsNSFW() {
        return nsfw;
    }

    public boolean isCommunityNsfw() {
        return communityNsfw;
    }

    public boolean isMediaInText() {
        return mediaInText;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public int getLanguageId() {
        return languageId;
    }

    public long getEditedTimeMillis() {
        return editedTimeMillis;
    }

    public boolean isAuthorBot() {
        return authorBot;
    }

    public boolean isAuthorBanned() {
        return authorBanned;
    }

    public boolean isRemoved() {
        return removed;
    }

    public void setNSFW(boolean nsfw) {
        this.nsfw = nsfw;
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public boolean isFeaturedInCommunity() {
        return featuredInCommunity;
    }

    public void setFeaturedInCommunity(boolean featuredInCommunity) {
        this.featuredInCommunity = featuredInCommunity;
    }

    public boolean isFeaturedOnInstance() {
        return featuredOnInstance;
    }

    public void setFeaturedOnInstance(boolean featuredOnInstance) {
        this.featuredOnInstance = featuredOnInstance;
    }

    public boolean isLocked() {
        return locked;
    }

    public boolean isSaved() {
        return saved;
    }

    public void setSaved(boolean saved) {
        this.saved = saved;
    }

    public void setRead(boolean read) {
        isRead = read;
    }

    public boolean isRead() {
        return isRead;
    }

    /** Takes over a newer state of the same post. */
    public void update(Post newer) {
        boolean isSameLink = Objects.equals(url, newer.url);
        title = newer.title;
        altText = newer.altText;
        selfText = newer.selfText;
        selfTextPlain = newer.selfTextPlain;
        selfTextPlainTrimmed = newer.selfTextPlainTrimmed;
        url = newer.url;
        // Only this device looks for the files of some videos and the sizes of their pictures.
        if (!isSameLink || !loadVideoSuccess) {
            videoUrl = newer.videoUrl;
            videoDownloadUrl = newer.videoDownloadUrl;
            loadVideoSuccess = newer.loadVideoSuccess;
        }
        if (!isSameLink || !newer.previews.isEmpty()) {
            previews = newer.previews;
        }
        gallery = newer.gallery;
        mediaInText = newer.mediaInText;
        thumbnailUrl = newer.thumbnailUrl;
        languageId = newer.languageId;
        postType = newer.postType;
        redgifsId = newer.redgifsId;
        streamableShortCode = newer.streamableShortCode;
        isImgur = newer.isImgur;
        isRedgifs = newer.isRedgifs;
        isStreamable = newer.isStreamable;
        editedTimeMillis = newer.editedTimeMillis;
        downvotes = newer.downvotes;
        upvotes = newer.upvotes;
        voteType = newer.voteType;
        upvoteRatio = newer.upvoteRatio;
        nComments = newer.nComments;
        newComments = newer.newComments;
        hidden = newer.hidden;
        nsfw = newer.nsfw;
        communityNsfw = newer.communityNsfw;
        featuredInCommunity = newer.featuredInCommunity;
        featuredOnInstance = newer.featuredOnInstance;
        locked = newer.locked;
        saved = newer.saved;
        isRead = newer.isRead;
        deleted = newer.deleted;
        removed = newer.removed;
        moderator = newer.moderator;
        admin = newer.admin;
        authorBot = newer.authorBot;
        authorBanned = newer.authorBanned;
    }

    /** Another object with the same state. */
    public Post copy() {
        try {
            return (Post) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }

    public ArrayList<Preview> getPreviews() {
        return previews;
    }

    public void setPreviews(ArrayList<Preview> previews) {
        this.previews = previews;
    }

    public ArrayList<Gallery> getGallery() {
        return gallery;
    }

    public void setGallery(ArrayList<Gallery> gallery) {
        this.gallery = gallery;
    }

    public BasicCommunityInfo getCommunityInfo() {
        return communityInfo;
    }

    public BasicUserInfo getAuthorInfo() {
        return author;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    @Override
    public void writeToParcel(Parcel parcel, int i) {
        parcel.writeInt(id);
        parcel.writeParcelable(communityInfo, i);
        parcel.writeParcelable(author, i);
        parcel.writeLong(postTimeMillis);
        parcel.writeLong(editedTimeMillis);
        parcel.writeString(title);
        parcel.writeString(altText);
        parcel.writeString(selfText);
        parcel.writeString(selfTextPlain);
        parcel.writeString(selfTextPlainTrimmed);
        parcel.writeString(url);
        parcel.writeString(videoUrl);
        parcel.writeString(videoDownloadUrl);
        parcel.writeString(redgifsId);
        parcel.writeString(streamableShortCode);
        parcel.writeByte((byte) (isImgur ? 1 : 0));
        parcel.writeByte((byte) (isRedgifs ? 1 : 0));
        parcel.writeByte((byte) (isStreamable ? 1 : 0));
        parcel.writeByte((byte) (loadVideoSuccess ? 1 : 0));
        parcel.writeString(permalink);
        parcel.writeInt(downvotes);
        parcel.writeInt(upvotes);
        parcel.writeInt(postType);
        parcel.writeInt(voteType);
        parcel.writeInt(nComments);
        parcel.writeInt(newComments);
        parcel.writeInt(upvoteRatio);
        parcel.writeByte((byte) (hidden ? 1 : 0));
        parcel.writeByte((byte) (nsfw ? 1 : 0));
        parcel.writeByte((byte) (communityNsfw ? 1 : 0));
        parcel.writeByte((byte) (featuredInCommunity ? 1 : 0));
        parcel.writeByte((byte) (featuredOnInstance ? 1 : 0));
        parcel.writeByte((byte) (locked ? 1 : 0));
        parcel.writeByte((byte) (saved ? 1 : 0));
        parcel.writeByte((byte) (deleted ? 1 : 0));
        parcel.writeByte((byte) (removed ? 1 : 0));
        parcel.writeByte((byte) (isRead ? 1 : 0));
        parcel.writeByte((byte) (moderator ? 1 : 0));
        parcel.writeByte((byte) (admin ? 1 : 0));
        parcel.writeByte((byte) (authorBot ? 1 : 0));
        parcel.writeByte((byte) (authorBanned ? 1 : 0));
        parcel.writeByte((byte) (mediaInText ? 1 : 0));
        parcel.writeString(thumbnailUrl);
        parcel.writeInt(languageId);
        parcel.writeTypedList(previews);
        parcel.writeTypedList(gallery);
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (!(obj instanceof Post)) {
            return false;
        }
        return ((Post) obj).id == id;
    }

    @Override
    public int hashCode() {
        return Integer.valueOf(id).hashCode();
    }

    public static class Gallery implements Parcelable {
        public static final int TYPE_IMAGE = 0;
        public static final int TYPE_GIF = 1;
        public static final int TYPE_VIDEO = 2;

        public String mimeType;
        public String url;
        public String fallbackUrl;
        private boolean hasFallback;
        public String fileName;
        public int mediaType;
        public String caption;
        public String captionUrl;

        public Gallery(String mimeType, String url, String fallbackUrl, String fileName, String caption, String captionUrl) {
            this.mimeType = mimeType;
            this.url = url;
            this.fallbackUrl = fallbackUrl;
            this.fileName = fileName;
            if (mimeType.equals("image/gif")) {
                mediaType = TYPE_GIF;
            } else if (mimeType.startsWith("image/")) {
                mediaType = TYPE_IMAGE;
            } else {
                mediaType = TYPE_VIDEO;
            }
            this.caption = caption;
            this.captionUrl = captionUrl;
        }

        protected Gallery(Parcel in) {
            mimeType = in.readString();
            url = in.readString();
            fallbackUrl = in.readString();
            hasFallback = in.readByte() != 0;
            fileName = in.readString();
            mediaType = in.readInt();
            caption = in.readString();
            captionUrl = in.readString();
        }

        public static final Creator<Gallery> CREATOR = new Creator<Gallery>() {
            @Override
            public Gallery createFromParcel(Parcel in) {
                return new Gallery(in);
            }

            @Override
            public Gallery[] newArray(int size) {
                return new Gallery[size];
            }
        };

        @Override
        public int describeContents() {
            return 0;
        }

        @Override
        public void writeToParcel(Parcel parcel, int i) {
            parcel.writeString(mimeType);
            parcel.writeString(url);
            parcel.writeString(fallbackUrl);
            parcel.writeByte((byte) (hasFallback ? 1 : 0));
            parcel.writeString(fileName);
            parcel.writeInt(mediaType);
            parcel.writeString(caption);
            parcel.writeString(captionUrl);
        }

        public void setFallbackUrl(String fallbackUrl) { this.fallbackUrl = fallbackUrl; }

        public void setHasFallback(boolean hasFallback) { this.hasFallback = hasFallback; }

        public boolean hasFallback() { return this.hasFallback; }
    }

    public static class Preview implements Parcelable {
        private String previewUrl;
        private int previewWidth;
        private int previewHeight;
        private String previewCaption;
        private String previewCaptionUrl;

        public Preview(String previewUrl, int previewWidth, int previewHeight, String previewCaption, String previewCaptionUrl) {
            this.previewUrl = previewUrl;
            this.previewWidth = previewWidth;
            this.previewHeight = previewHeight;
            this.previewCaption = previewCaption;
            this.previewCaptionUrl = previewCaptionUrl;
        }

        protected Preview(Parcel in) {
            previewUrl = in.readString();
            previewWidth = in.readInt();
            previewHeight = in.readInt();
            previewCaption = in.readString();
            previewCaptionUrl = in.readString();
        }

        public static final Creator<Preview> CREATOR = new Creator<Preview>() {
            @Override
            public Preview createFromParcel(Parcel in) {
                return new Preview(in);
            }

            @Override
            public Preview[] newArray(int size) {
                return new Preview[size];
            }
        };

        public String getPreviewUrl() {
            return previewUrl;
        }

        public void setPreviewUrl(String previewUrl) {
            this.previewUrl = previewUrl;
        }

        public int getPreviewWidth() {
            return previewWidth;
        }

        public void setPreviewWidth(int previewWidth) {
            this.previewWidth = previewWidth;
        }

        public int getPreviewHeight() {
            return previewHeight;
        }

        public void setPreviewHeight(int previewHeight) {
            this.previewHeight = previewHeight;
        }

        public String getPreviewCaption() {
            return previewCaption;
        }

        public void setPreviewCaption(String previewCaption) { this.previewCaption = previewCaption; }

        public String getPreviewCaptionUrl() {
            return previewCaptionUrl;
        }

        public void setPreviewCaptionUrl(String previewCaptionUrl) {
            this.previewCaptionUrl = previewCaptionUrl;
        }

        @Override
        public int describeContents() {
            return 0;
        }

        @Override
        public void writeToParcel(Parcel parcel, int i) {
            parcel.writeString(previewUrl);
            parcel.writeInt(previewWidth);
            parcel.writeInt(previewHeight);
            parcel.writeString(previewCaption);
            parcel.writeString(previewCaptionUrl);
        }
    }
}
