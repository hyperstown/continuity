package eu.toldi.infinityforlemmy.filter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.PrimaryKey;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.Serializable;

import eu.toldi.infinityforlemmy.utils.FilterList;

/**
 * What filters for posts and for comments have in common. An empty list and a limit that is null stand for no condition.
 * The other names are those in the backups of older versions, see {@link FilterBackup}.
 */
public abstract class Filter implements Serializable, Cloneable {
    private static final Gson GSON = new Gson();

    @PrimaryKey
    @NonNull
    public String name = "";
    /** Where it applies, see {@link FilterPlace}. */
    @NonNull
    public String places = FilterPlace.EVERYWHERE;
    /** For posts, these are words of the title. */
    @NonNull
    @ColumnInfo(name = "excluded_words")
    @SerializedName(value = "excludedWords", alternate = {"postTitleExcludesStrings", "excludeStrings"})
    public String excludedWords = "";
    @NonNull
    @ColumnInfo(name = "excluded_people")
    @SerializedName(value = "excludedPeople", alternate = "excludeUsers")
    public String excludedPeople = "";
    @Nullable
    @ColumnInfo(name = "min_score")
    @SerializedName(value = "minScore", alternate = "minVote")
    public Integer minScore;
    @Nullable
    @ColumnInfo(name = "max_score")
    @SerializedName(value = "maxScore", alternate = "maxVote")
    public Integer maxScore;

    static boolean isWithin(int number, @Nullable Integer min, @Nullable Integer max) {
        return (min == null || number >= min) && (max == null || number <= max);
    }

    boolean allows(String text, String author, int score) {
        return isWithin(score, minScore, maxScore)
                && !FilterList.hasWordOf(excludedWords, text)
                && !FilterList.hasName(excludedPeople, author);
    }

    /** Takes over the lists of another filter, besides its own. */
    public void add(Filter other) {
        excludedWords = FilterList.add(excludedWords, other.excludedWords);
        excludedPeople = FilterList.add(excludedPeople, other.excludedPeople);
    }

    @NonNull
    public Filter copy() {
        try {
            // All fields are texts, numbers and the like, which cannot change.
            return (Filter) clone();
        } catch (CloneNotSupportedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether both have the same name, places and conditions. */
    public boolean isSame(Filter other) {
        return getClass() == other.getClass() && GSON.toJson(this).equals(GSON.toJson(other));
    }
}
