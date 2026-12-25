package eu.toldi.infinityforlemmy.post;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import eu.toldi.infinityforlemmy.community.BasicCommunityInfo;
import eu.toldi.infinityforlemmy.media.Media;
import eu.toldi.infinityforlemmy.media.MediaLink;
import eu.toldi.infinityforlemmy.moderation.ModeratorAction;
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
    private String selfTextPlainTrimmed;
    String url;
    /** The file of the video or GIF. For a video on a page, it is null until somebody has looked it up. */
    @Nullable
    private String videoUrl;
    /** The page that the video is on, or null if the post links to the video itself. */
    @Nullable
    private MediaLink.Page videoPage;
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
    boolean authorBannedFromCommunity;
    boolean authorBannedFromInstance;
    /** Whether to show that the user follows the community. */
    private boolean communityMarked;
    /** Whether the picture or the gallery comes from the text of the post. */
    boolean mediaInText;
    /** The address of the picture that the instance keeps for the link, "" without one. */
    String thumbnailUrl = "";
    /** The instance's number for the language of the post, 0 if nobody said which it is. */
    int languageId;
    /** What the page that the post links to says about itself, "" for nothing. */
    String pageTitle = "";
    String pageDescription = "";
    /** Other posts with the same link, as far as they are known. The list never changes, but another one can take its place. */
    private volatile List<Crosspost> crossposts = Collections.emptyList();
    private ArrayList<Preview> previews = new ArrayList<>();
    private ArrayList<Media> gallery = new ArrayList<>();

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
        selfTextPlainTrimmed = in.readString();
        url = in.readString();
        videoUrl = in.readString();
        videoPage = in.readParcelable(MediaLink.Page.class.getClassLoader());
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
        authorBannedFromCommunity = in.readByte() != 0;
        authorBannedFromInstance = in.readByte() != 0;
        communityMarked = in.readByte() != 0;
        mediaInText = in.readByte() != 0;
        thumbnailUrl = in.readString();
        languageId = in.readInt();
        pageTitle = in.readString();
        pageDescription = in.readString();
        crossposts = in.createTypedArrayList(Crosspost.CREATOR);
        in.readTypedList(previews, Preview.CREATOR);
        in.readTypedList(gallery, Media.CREATOR);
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

    @Nullable
    public String getVideoUrl() {
        return videoUrl;
    }

    public void setVideoUrl(@Nullable String videoUrl) {
        this.videoUrl = videoUrl;
    }

    @Nullable
    public MediaLink.Page getVideoPage() {
        return videoPage;
    }

    public void setVideoPage(@Nullable MediaLink.Page videoPage) {
        this.videoPage = videoPage;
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

    public String getPageTitle() {
        return pageTitle;
    }

    public String getPageDescription() {
        return pageDescription;
    }

    public List<Crosspost> getCrossposts() {
        return crossposts;
    }

    public void setCrossposts(List<Crosspost> crossposts) {
        this.crossposts = crossposts;
    }

    /** Takes note of another post with the same link. */
    void addCrosspost(Post other) {
        List<Crosspost> all = new ArrayList<>(crossposts);
        all.add(new Crosspost(other.id, other.getSubredditNamePrefixed(), other.nComments));
        crossposts = all;
    }

    public long getEditedTimeMillis() {
        return editedTimeMillis;
    }

    public boolean isAuthorBot() {
        return authorBot;
    }

    /** Whether the author is banned from the community or the whole instance. */
    public boolean isAuthorBanned() {
        return authorBannedFromCommunity || authorBannedFromInstance;
    }

    public boolean isAuthorBannedFromCommunity() {
        return authorBannedFromCommunity;
    }

    public boolean isAuthorBannedFromInstance() {
        return authorBannedFromInstance;
    }

    public boolean isCommunityMarked() {
        return communityMarked;
    }

    void setCommunityMarked(boolean marked) {
        communityMarked = marked;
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
        selfTextPlainTrimmed = newer.selfTextPlainTrimmed;
        url = newer.url;
        // Only this device looks for the files of some videos and the sizes of their pictures.
        if (!isSameLink || newer.videoUrl != null) {
            videoUrl = newer.videoUrl;
        }
        if (!isSameLink || !newer.previews.isEmpty()) {
            previews = newer.previews;
        }
        // Lemmy only names them when it is asked for the post itself.
        if (!isSameLink || !newer.crossposts.isEmpty()) {
            crossposts = newer.crossposts;
        }
        pageTitle = newer.pageTitle;
        pageDescription = newer.pageDescription;
        gallery = newer.gallery;
        mediaInText = newer.mediaInText;
        thumbnailUrl = newer.thumbnailUrl;
        languageId = newer.languageId;
        postType = newer.postType;
        videoPage = newer.videoPage;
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
        authorBannedFromCommunity = newer.authorBannedFromCommunity;
        authorBannedFromInstance = newer.authorBannedFromInstance;
    }

    /**
     * Takes note of what a moderator has done with the post or its author.
     *
     * @param isOn          false if it was undone
     * @param isWithContent whether a ban has removed everything that the author has written, too
     */
    void moderate(ModeratorAction action, boolean isOn, boolean isWithContent) {
        switch (action) {
            case REMOVE:
                removed = isOn;
                break;
            case PURGE:
                removed = true;
                break;
            case LOCK:
                locked = isOn;
                break;
            case PIN:
                featuredInCommunity = isOn;
                break;
            case PIN_ON_INSTANCE:
                featuredOnInstance = isOn;
                break;
            case BAN:
                authorBannedFromCommunity = isOn;
                removed |= isOn && isWithContent;
                break;
            case BAN_FROM_INSTANCE:
                authorBannedFromInstance = isOn;
                removed |= isOn && isWithContent;
                break;
            case APPOINT:
                moderator = isOn;
                break;
            case DISTINGUISH:
                // Only for comments.
        }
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

    public ArrayList<Media> getGallery() {
        return gallery;
    }

    public void setGallery(ArrayList<Media> gallery) {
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
        parcel.writeString(selfTextPlainTrimmed);
        parcel.writeString(url);
        parcel.writeString(videoUrl);
        parcel.writeParcelable(videoPage, i);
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
        parcel.writeByte((byte) (authorBannedFromCommunity ? 1 : 0));
        parcel.writeByte((byte) (authorBannedFromInstance ? 1 : 0));
        parcel.writeByte((byte) (communityMarked ? 1 : 0));
        parcel.writeByte((byte) (mediaInText ? 1 : 0));
        parcel.writeString(thumbnailUrl);
        parcel.writeInt(languageId);
        parcel.writeString(pageTitle);
        parcel.writeString(pageDescription);
        parcel.writeTypedList(crossposts);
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

    public static class Preview implements Parcelable {
        private final String previewUrl;
        /** In pixels, 0 if the size is unknown. */
        private final int previewWidth;
        private final int previewHeight;

        public Preview(String previewUrl, int previewWidth, int previewHeight) {
            this.previewUrl = previewUrl;
            this.previewWidth = previewWidth;
            this.previewHeight = previewHeight;
        }

        protected Preview(Parcel in) {
            this(in.readString(), in.readInt(), in.readInt());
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

        public int getPreviewWidth() {
            return previewWidth;
        }

        public int getPreviewHeight() {
            return previewHeight;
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
        }
    }
}
