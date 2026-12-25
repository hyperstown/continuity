package eu.toldi.infinityforlemmy.post;

import android.content.SharedPreferences;
import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import java.util.Objects;

/** Which posts a list shows, and under which names the settings of that list are stored. */
public final class PostFeed implements Parcelable {

    public enum Kind {HOME, COMMUNITY, PERSON, GROUP, SEARCH}

    /** The feeds of the home screen. */
    public static final String SUBSCRIBED = "subscribed";
    public static final String LOCAL = "local";
    public static final String ALL = "all";
    public static final String MODERATED = "moderated";

    /** The lists of a person's posts. All but the first are only there for the own account. */
    public static final String SUBMITTED = "submitted";
    public static final String UPVOTED = "upvoted";
    public static final String DOWNVOTED = "downvoted";
    public static final String HIDDEN = "hidden";
    public static final String SAVED = "saved";

    /** In the settings for default orders: the one that the account has chosen on its instance. */
    private static final String SORT_OF_ACCOUNT = "account";

    @NonNull
    public final Kind kind;
    /**
     * Which home feed; the full name of the community or person; the id of the group; or the full name of the community
     * to search in, null to search everywhere.
     */
    @Nullable
    public final String name;
    /** Which list of a person's posts. */
    @Nullable
    public final String list;
    @Nullable
    public final String query;
    /** In a search: the id of the person whose posts to search, 0 for everyone. */
    public final int creatorId;

    private PostFeed(@NonNull Kind kind, @Nullable String name, @Nullable String list, @Nullable String query, int creatorId) {
        this.kind = kind;
        this.name = name;
        this.list = list;
        this.query = query;
        this.creatorId = creatorId;
    }

    public static PostFeed home(@NonNull String name) {
        return new PostFeed(Kind.HOME, name, null, null, 0);
    }

    public static PostFeed community(@NonNull String fullName) {
        return new PostFeed(Kind.COMMUNITY, fullName, null, null, 0);
    }

    public static PostFeed person(@NonNull String fullName, @NonNull String list) {
        return new PostFeed(Kind.PERSON, fullName, list, null, 0);
    }

    public static PostFeed group(@NonNull String id) {
        return new PostFeed(Kind.GROUP, id, null, null, 0);
    }

    public static PostFeed search(@NonNull String query, @Nullable String communityFullName, int creatorId) {
        return new PostFeed(Kind.SEARCH, communityFullName, null, query, creatorId);
    }

    public boolean isHome(String name) {
        return kind == Kind.HOME && name.equals(this.name);
    }

    public boolean isList(String list) {
        return kind == Kind.PERSON && list.equals(this.list);
    }

    /** Whether the same link should not be there again and again, as on Lemmy's website. */
    public boolean canMergeCrossposts() {
        // Moderators have to see every post.
        return (kind == Kind.HOME || kind == Kind.COMMUNITY || kind == Kind.GROUP) && !isHome(MODERATED);
    }

    /** Whether the user can choose the order. Saved posts always come in the order of saving, for example. */
    public boolean isSortable() {
        return kind != Kind.PERSON || SUBMITTED.equals(list);
    }

    @NonNull
    private String sortKey() {
        switch (kind) {
            case COMMUNITY:
                return SharedPreferencesUtils.SORT_TYPE_SUBREDDIT_POST_BASE + name;
            case PERSON:
                return SharedPreferencesUtils.SORT_TYPE_USER_POST_BASE + name;
            case GROUP:
                return SharedPreferencesUtils.SORT_TYPE_MULTI_REDDIT_POST_BASE + name;
            case SEARCH:
                return SharedPreferencesUtils.SORT_TYPE_SEARCH_POST;
            default:
                return SharedPreferencesUtils.SORT_TYPE_BEST_POST + "_" + name;
        }
    }

    /**
     * The order chosen for this feed, or the default for feeds of its kind.
     *
     * @param ofAccount what the account has chosen on its instance, or null if that is not known
     */
    @NonNull
    public SortType readSortType(SharedPreferences sortTypes, SharedPreferences settings, @Nullable String ofAccount) {
        if (!isSortable()) {
            return new SortType(SortType.Type.NEW);
        }
        SortType.Type otherwise;
        switch (kind) {
            case COMMUNITY:
            case PERSON:
                otherwise = readDefaultSort(kind, settings);
                break;
            case GROUP:
                otherwise = SortType.Type.HOT;
                break;
            case SEARCH:
                otherwise = SortType.Type.TOP_ALL;
                break;
            default:
                // All home feeds shared one order in older versions.
                otherwise = SortType.Type.read(sortTypes.getString(SharedPreferencesUtils.SORT_TYPE_BEST_POST, null), null);
        }
        if (otherwise == null) {
            otherwise = SortType.Type.read(ofAccount, SortType.Type.ACTIVE);
        }
        return new SortType(withPeriod(SortType.Type.read(sortTypes.getString(sortKey(), null), otherwise), null));
    }

    /** The order for communities or people that the user has not sorted yet; null for the one that the account has chosen. */
    @Nullable
    public static SortType.Type readDefaultSort(Kind kind, SharedPreferences settings) {
        boolean isPerson = kind == Kind.PERSON;
        String stored = settings.getString(isPerson ? SharedPreferencesUtils.USER_DEFAULT_SORT_TYPE : SharedPreferencesUtils.SUBREDDIT_DEFAULT_SORT_TYPE, null);
        if (SORT_OF_ACCOUNT.equals(stored)) {
            return null;
        }
        // Older versions stored the period of "top" on its own.
        String period = settings.getString(isPerson ? SharedPreferencesUtils.USER_DEFAULT_SORT_TIME : SharedPreferencesUtils.SUBREDDIT_DEFAULT_SORT_TIME, null);
        return withPeriod(SortType.Type.read(stored, isPerson ? SortType.Type.NEW : SortType.Type.HOT), period);
    }

    public static void saveDefaultSort(Kind kind, SharedPreferences settings, @Nullable SortType.Type type) {
        settings.edit().putString(kind == Kind.PERSON ? SharedPreferencesUtils.USER_DEFAULT_SORT_TYPE : SharedPreferencesUtils.SUBREDDIT_DEFAULT_SORT_TYPE,
                type == null ? SORT_OF_ACCOUNT : type.value).apply();
    }

    /** Lemmy only knows "top" together with a period. */
    private static SortType.Type withPeriod(SortType.Type type, @Nullable String period) {
        return type == SortType.Type.TOP ? SortType.Type.read(SortType.Type.TOP.value + period, SortType.Type.TOP_ALL) : type;
    }

    public void saveSortType(SharedPreferences sortTypes, SortType sortType) {
        sortTypes.edit().putString(sortKey(), sortType.getType().value).apply();
    }

    /** Where the chosen layout of the posts is stored. */
    @NonNull
    public String layoutKey() {
        switch (kind) {
            case COMMUNITY:
                return SharedPreferencesUtils.POST_LAYOUT_SUBREDDIT_POST_BASE + name;
            case PERSON:
                return SharedPreferencesUtils.POST_LAYOUT_USER_POST_BASE + name;
            case GROUP:
                return SharedPreferencesUtils.POST_LAYOUT_MULTI_REDDIT_POST_BASE + name;
            case SEARCH:
                return SharedPreferencesUtils.POST_LAYOUT_SEARCH_POST;
            default:
                return SharedPreferencesUtils.POST_LAYOUT_FRONT_PAGE_POST;
        }
    }

    /** Whether the settings ask to leave out the posts that were read before. The names of the settings start with the account. */
    boolean leavesOutReadPosts(SharedPreferences history, @NonNull String account) {
        if (!history.getBoolean(account + SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_BASE, false)) {
            return false;
        }
        switch (kind) {
            case COMMUNITY:
                return history.getBoolean(account + SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_IN_COMMUNITIES_BASE, false);
            case SEARCH:
                return history.getBoolean(account + SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_IN_SEARCH_BASE, false);
            case PERSON:
                return history.getBoolean(account + SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_IN_USERS_BASE, false)
                        // Someone who voted on a post or hid it has seen it.
                        && !isList(UPVOTED) && !isList(DOWNVOTED) && !isList(HIDDEN)
                        && !(isList(SAVED) && history.getBoolean(account + SharedPreferencesUtils.DONT_HIDE_SAVED_READ_POSTS, false))
                        && !(account.equals(name) && history.getBoolean(account + SharedPreferencesUtils.DONT_HIDE_OWN_READ_POSTS, false));
            default:
                return true;
        }
    }

    @Override
    public boolean equals(@Nullable Object other) {
        if (!(other instanceof PostFeed)) {
            return false;
        }
        PostFeed feed = (PostFeed) other;
        return kind == feed.kind && Objects.equals(name, feed.name) && Objects.equals(list, feed.list)
                && Objects.equals(query, feed.query) && creatorId == feed.creatorId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, name, list, query, creatorId);
    }

    private PostFeed(Parcel in) {
        kind = Kind.valueOf(in.readString());
        name = in.readString();
        list = in.readString();
        query = in.readString();
        creatorId = in.readInt();
    }

    @Override
    public void writeToParcel(Parcel parcel, int flags) {
        parcel.writeString(kind.name());
        parcel.writeString(name);
        parcel.writeString(list);
        parcel.writeString(query);
        parcel.writeInt(creatorId);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<PostFeed> CREATOR = new Creator<>() {
        @Override
        public PostFeed createFromParcel(Parcel in) {
            return new PostFeed(in);
        }

        @Override
        public PostFeed[] newArray(int size) {
            return new PostFeed[size];
        }
    };
}
