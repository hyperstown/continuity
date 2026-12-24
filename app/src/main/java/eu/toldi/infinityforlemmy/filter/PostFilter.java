package eu.toldi.infinityforlemmy.filter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;

import com.google.gson.annotations.SerializedName;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.utils.FilterList;

/** Leaves out posts. */
@Entity(tableName = "post_filters")
public class PostFilter extends Filter {
    public enum Type {
        TEXT, LINK, IMAGE, GIF, VIDEO, GALLERY;

        /** @param type as given by the constants of {@link Post} */
        @Nullable
        static Type of(int type) {
            switch (type) {
                case Post.TEXT_TYPE:
                    return TEXT;
                case Post.LINK_TYPE:
                case Post.NO_PREVIEW_LINK_TYPE:
                    return LINK;
                case Post.IMAGE_TYPE:
                    return IMAGE;
                case Post.GIF_TYPE:
                    return GIF;
                case Post.VIDEO_TYPE:
                    return VIDEO;
                case Post.GALLERY_TYPE:
                    return GALLERY;
                default:
                    return null;
            }
        }
    }

    /** A list of names of {@link Type}. */
    @NonNull
    @ColumnInfo(name = "excluded_types")
    public String excludedTypes = "";
    @NonNull
    @ColumnInfo(name = "excluded_communities")
    @SerializedName(value = "excludedCommunities", alternate = "excludeSubreddits")
    public String excludedCommunities = "";
    @NonNull
    @ColumnInfo(name = "excluded_websites")
    @SerializedName(value = "excludedWebsites", alternate = "excludeDomains")
    public String excludedWebsites = "";
    /** A regular expression for titles. */
    @NonNull
    @ColumnInfo(name = "excluded_pattern")
    @SerializedName(value = "excludedPattern", alternate = "postTitleExcludesRegex")
    public String excludedPattern = "";
    @NonNull
    @ColumnInfo(name = "required_words")
    @SerializedName(value = "requiredWords", alternate = "postTitleContainsStrings")
    public String requiredWords = "";
    @NonNull
    @ColumnInfo(name = "required_websites")
    @SerializedName(value = "requiredWebsites", alternate = "containDomains")
    public String requiredWebsites = "";
    @NonNull
    @ColumnInfo(name = "required_pattern")
    @SerializedName(value = "requiredPattern", alternate = "postTitleContainsRegex")
    public String requiredPattern = "";
    @ColumnInfo(name = "only_nsfw")
    @SerializedName(value = "onlyNsfw", alternate = "onlyNSFW")
    public boolean onlyNsfw;
    @Nullable
    @ColumnInfo(name = "min_comments")
    public Integer minComments;
    @Nullable
    @ColumnInfo(name = "max_comments")
    public Integer maxComments;

    public boolean excludes(Type type) {
        return FilterList.has(excludedTypes, type.name());
    }

    public void exclude(Type type) {
        excludedTypes = FilterList.add(excludedTypes, type.name());
    }

    /** Lets only the posts of one type pass, as given by the constants of {@link Post}. */
    public void allowOnlyType(int type) {
        excludedTypes = "";
        for (Type other : Type.values()) {
            if (other != Type.of(type)) {
                exclude(other);
            }
        }
    }

    /** Whether a post passes this filter. */
    public boolean allows(Post post) {
        Type type = Type.of(post.getPostType());
        return allows(post.getTitle(), post.getAuthorNamePrefixed(), post.getScore() + post.getVoteType())
                && isWithin(post.getNComments(), minComments, maxComments)
                && (!onlyNsfw || post.isNSFW())
                && (type == null || !excludes(type))
                && !matches(excludedPattern, post.getTitle(), false)
                && matches(requiredPattern, post.getTitle(), true)
                && (FilterList.isEmpty(requiredWords) || FilterList.hasWordOf(requiredWords, post.getTitle()))
                && !FilterList.hasName(excludedCommunities, post.getSubredditNamePrefixed())
                && !FilterList.hasWebsiteOf(excludedWebsites, post.getUrl())
                && (FilterList.isEmpty(requiredWebsites) || FilterList.hasWebsiteOf(requiredWebsites, post.getUrl()));
    }

    private static boolean matches(String pattern, String title, boolean otherwise) {
        if (pattern.isEmpty()) {
            return otherwise;
        }
        try {
            return Pattern.compile(pattern).matcher(title).find();
        } catch (PatternSyntaxException e) {
            // The form does not accept such a pattern, but a backup can bring one.
            return otherwise;
        }
    }

    @Override
    public void add(Filter other) {
        super.add(other);
        if (other instanceof PostFilter) {
            PostFilter filter = (PostFilter) other;
            excludedCommunities = FilterList.add(excludedCommunities, filter.excludedCommunities);
            excludedWebsites = FilterList.add(excludedWebsites, filter.excludedWebsites);
            requiredWebsites = FilterList.add(requiredWebsites, filter.requiredWebsites);
        }
    }

    /** A filter with the same conditions, or one without conditions if there is none. */
    @NonNull
    public static PostFilter copyOf(@Nullable PostFilter filter) {
        return filter == null ? new PostFilter() : (PostFilter) filter.copy();
    }
}
