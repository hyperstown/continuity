package eu.toldi.infinityforlemmy.blocks;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;

import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.community.BasicCommunityInfo;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.user.UserData;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

/** A community, a person or a whole instance that an account does not want to see. */
@Entity(tableName = "blocks", primaryKeys = {"account_name", "kind", "id"},
        foreignKeys = @ForeignKey(entity = Account.class, parentColumns = "username",
                childColumns = "account_name", onDelete = ForeignKey.CASCADE))
public final class Block {

    public enum Kind {
        COMMUNITY,
        USER,
        INSTANCE
    }

    @NonNull
    @ColumnInfo(name = "account_name")
    public final String accountName;
    @NonNull
    @ColumnInfo(name = "kind")
    public final Kind kind;
    /** What the account's instance calls it. */
    @ColumnInfo(name = "id")
    public final int id;
    @Nullable
    @ColumnInfo(name = "name")
    public final String name;
    /** Such as "name@example.org", or the domain of an instance. */
    @NonNull
    @ColumnInfo(name = "full_name")
    public final String fullName;
    @Nullable
    @ColumnInfo(name = "icon")
    public final String icon;

    public Block(@NonNull String accountName, @NonNull Kind kind, int id, @Nullable String name, @NonNull String fullName,
                 @Nullable String icon) {
        this.accountName = accountName;
        this.kind = kind;
        this.id = id;
        this.name = name;
        this.fullName = fullName;
        this.icon = icon;
    }

    /** Whether the account does not see the post because of this. */
    public boolean covers(Post post) {
        switch (kind) {
            case COMMUNITY:
                return post.getCommunityInfo().getId() == id;
            case USER:
                return post.getAuthorInfo().getId() == id;
            default:
                // People from a blocked instance can still be seen in other communities.
                return LemmyUtils.splitFullName(post.getSubredditNamePrefixed())[1].equals(fullName);
        }
    }

    public static Block of(String accountName, SubredditData community) {
        return new Block(accountName, Kind.COMMUNITY, community.getId(), community.getTitle(), community.getFullName(),
                community.getIconUrl());
    }

    public static Block of(String accountName, BasicCommunityInfo community) {
        return new Block(accountName, Kind.COMMUNITY, community.getId(), community.getDisplayName(),
                community.getQualifiedName(), community.getIcon());
    }

    public static Block of(String accountName, UserData person) {
        return new Block(accountName, Kind.USER, person.getId(), person.getShownName(), person.getFullName(), person.getIconUrl());
    }

    public static Block of(String accountName, BasicUserInfo person) {
        return new Block(accountName, Kind.USER, person.getId(), person.getDisplayName(), person.getQualifiedName(),
                person.getAvatar());
    }
}
