package eu.toldi.infinityforlemmy.postfilter;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.utils.FilterList;

@Entity(tableName = "post_filter")
public class PostFilter implements Parcelable {
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "name")
    public String name = "New Filter";
    @ColumnInfo(name = "max_vote")
    public int maxVote = -1;
    @ColumnInfo(name = "min_vote")
    public int minVote = -1;
    @ColumnInfo(name = "max_comments")
    public int maxComments = -1;
    @ColumnInfo(name = "min_comments")
    public int minComments = -1;
    @ColumnInfo(name = "max_awards")
    public int maxAwards = -1;
    @ColumnInfo(name = "min_awards")
    public int minAwards = -1;
    @ColumnInfo(name = "only_nsfw")
    public boolean onlyNSFW;
    @ColumnInfo(name = "only_spoiler")
    public boolean onlySpoiler;
    @ColumnInfo(name = "post_title_excludes_regex")
    public String postTitleExcludesRegex;
    @ColumnInfo(name = "post_title_contains_regex")
    public String postTitleContainsRegex;
    @ColumnInfo(name = "post_title_excludes_strings")
    public String postTitleExcludesStrings;
    @ColumnInfo(name = "post_title_contains_strings")
    public String postTitleContainsStrings;
    @ColumnInfo(name = "exclude_subreddits")
    public String excludeSubreddits;
    @ColumnInfo(name = "exclude_users")
    public String excludeUsers;
    @ColumnInfo(name = "contain_flairs")
    public String containFlairs;
    @ColumnInfo(name = "exclude_flairs")
    public String excludeFlairs;
    @ColumnInfo(name =  "exclude_domains")
    public String excludeDomains;
    @ColumnInfo(name =  "contain_domains")
    public String containDomains;
    @ColumnInfo(name = "contain_text_type")
    public boolean containTextType = true;
    @ColumnInfo(name = "contain_link_type")
    public boolean containLinkType = true;
    @ColumnInfo(name = "contain_image_type")
    public boolean containImageType = true;
    @ColumnInfo(name = "contain_gif_type")
    public boolean containGifType = true;
    @ColumnInfo(name = "contain_video_type")
    public boolean containVideoType = true;
    @ColumnInfo(name = "contain_gallery_type")
    public boolean containGalleryType = true;

    public PostFilter() {

    }

    protected PostFilter(Parcel in) {
        name = in.readString();
        maxVote = in.readInt();
        minVote = in.readInt();
        maxComments = in.readInt();
        minComments = in.readInt();
        maxAwards = in.readInt();
        minAwards = in.readInt();
        onlyNSFW = in.readByte() != 0;
        onlySpoiler = in.readByte() != 0;
        postTitleExcludesRegex = in.readString();
        postTitleContainsRegex = in.readString();
        postTitleExcludesStrings = in.readString();
        postTitleContainsStrings = in.readString();
        excludeSubreddits = in.readString();
        excludeUsers = in.readString();
        containFlairs = in.readString();
        excludeFlairs = in.readString();
        excludeDomains = in.readString();
        containDomains = in.readString();
        containTextType = in.readByte() != 0;
        containLinkType = in.readByte() != 0;
        containImageType = in.readByte() != 0;
        containGifType = in.readByte() != 0;
        containVideoType = in.readByte() != 0;
        containGalleryType = in.readByte() != 0;
    }

    public static final Creator<PostFilter> CREATOR = new Creator<PostFilter>() {
        @Override
        public PostFilter createFromParcel(Parcel in) {
            return new PostFilter(in);
        }

        @Override
        public PostFilter[] newArray(int size) {
            return new PostFilter[size];
        }
    };

    /** A filter with the same conditions, or one without conditions if there is none. */
    public static PostFilter copyOf(@Nullable PostFilter filter) {
        if (filter == null) {
            return new PostFilter();
        }
        Parcel parcel = Parcel.obtain();
        filter.writeToParcel(parcel, 0);
        parcel.setDataPosition(0);
        PostFilter copy = new PostFilter(parcel);
        parcel.recycle();
        return copy;
    }

    /** Whether a post passes this filter. */
    public boolean allows(Post post) {
        int votes = post.getScore() + post.getVoteType();
        return (maxVote < 0 || votes <= maxVote)
                && (minVote < 0 || votes >= minVote)
                && (maxComments < 0 || post.getNComments() <= maxComments)
                && (minComments < 0 || post.getNComments() >= minComments)
                && (!onlyNSFW || post.isNSFW())
                && allowsType(post.getPostType())
                && !matches(postTitleExcludesRegex, post.getTitle(), false)
                && matches(postTitleContainsRegex, post.getTitle(), true)
                && !FilterList.hasWordOf(postTitleExcludesStrings, post.getTitle())
                && (FilterList.isEmpty(postTitleContainsStrings) || FilterList.hasWordOf(postTitleContainsStrings, post.getTitle()))
                && !FilterList.hasName(excludeSubreddits, post.getSubredditNamePrefixed())
                && !FilterList.hasName(excludeUsers, post.getAuthorNamePrefixed())
                && !FilterList.hasWebsiteOf(excludeDomains, post.getUrl())
                && (FilterList.isEmpty(containDomains) || FilterList.hasWebsiteOf(containDomains, post.getUrl()));
    }

    private boolean allowsType(int type) {
        switch (type) {
            case Post.TEXT_TYPE:
                return containTextType;
            case Post.LINK_TYPE:
            case Post.NO_PREVIEW_LINK_TYPE:
                return containLinkType;
            case Post.IMAGE_TYPE:
                return containImageType;
            case Post.GIF_TYPE:
                return containGifType;
            case Post.VIDEO_TYPE:
                return containVideoType;
            case Post.GALLERY_TYPE:
                return containGalleryType;
            default:
                return true;
        }
    }

    /** Lets only the posts of one type pass, as given by the constants of {@link Post}. */
    public void allowOnlyType(int type) {
        containTextType = type == Post.TEXT_TYPE;
        containLinkType = type == Post.LINK_TYPE || type == Post.NO_PREVIEW_LINK_TYPE;
        containImageType = type == Post.IMAGE_TYPE;
        containGifType = type == Post.GIF_TYPE;
        containVideoType = type == Post.VIDEO_TYPE;
        containGalleryType = type == Post.GALLERY_TYPE;
    }

    private static boolean matches(String pattern, String title, boolean otherwise) {
        if (pattern == null || pattern.isEmpty()) {
            return otherwise;
        }
        try {
            return Pattern.compile(pattern).matcher(title).find();
        } catch (PatternSyntaxException e) {
            // A pattern that cannot be read is ignored until the user edits it.
            return otherwise;
        }
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel parcel, int i) {
        parcel.writeString(name);
        parcel.writeInt(maxVote);
        parcel.writeInt(minVote);
        parcel.writeInt(maxComments);
        parcel.writeInt(minComments);
        parcel.writeInt(maxAwards);
        parcel.writeInt(minAwards);
        parcel.writeByte((byte) (onlyNSFW ? 1 : 0));
        parcel.writeByte((byte) (onlySpoiler ? 1 : 0));
        parcel.writeString(postTitleExcludesRegex);
        parcel.writeString(postTitleContainsRegex);
        parcel.writeString(postTitleExcludesStrings);
        parcel.writeString(postTitleContainsStrings);
        parcel.writeString(excludeSubreddits);
        parcel.writeString(excludeUsers);
        parcel.writeString(containFlairs);
        parcel.writeString(excludeFlairs);
        parcel.writeString(excludeDomains);
        parcel.writeString(containDomains);
        parcel.writeByte((byte) (containTextType ? 1 : 0));
        parcel.writeByte((byte) (containLinkType ? 1 : 0));
        parcel.writeByte((byte) (containImageType ? 1 : 0));
        parcel.writeByte((byte) (containGifType ? 1 : 0));
        parcel.writeByte((byte) (containVideoType ? 1 : 0));
        parcel.writeByte((byte) (containGalleryType ? 1 : 0));
    }
}
