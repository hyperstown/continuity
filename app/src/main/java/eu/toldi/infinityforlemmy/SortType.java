package eu.toldi.infinityforlemmy;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

public class SortType {

    @NonNull
    private final Type type;
    @Nullable
    private final Time time;

    public SortType(@NonNull Type type) {
        this(type, type.getTime());
    }

    public SortType(@NonNull Type type, @Nullable Time time) {
        this.type = type;
        this.time = time;
    }

    @NonNull
    public Type getType() {
        return type;
    }

    @Nullable
    public Time getTime() {
        return time;
    }

    public enum Type {
        ACTIVE("Active", R.string.sort_best),
        HOT("Hot", R.string.sort_hot),
        NEW("New", R.string.sort_new),
        OLD("Old", R.string.sort_old),
        TOP("Top", R.string.sort_top),
        MOST_COMMENTS("MostComments", R.string.sort_most_comments),
        NEW_COMMENTS("NewComments", R.string.sort_new_comments),

        TOP_HOUR("TopHour", R.string.sort_time_hour),
        TOP_SIX_HOURS("TopSixHour", R.string.sort_time_6hours),
        TOP_TWELVE_HOURS("TopTwelveHour", R.string.sort_time_12hours),
        TOP_DAY("TopDay", R.string.sort_time_day),
        TOP_WEEK("TopWeek", R.string.sort_time_week),
        TOP_MONTH("TopMonth", R.string.sort_time_month),
        TOP_THREE_MONTHS("TopThreeMonths", R.string.sort_time_3months),
        TOP_SIX_MONTHS("TopSixMonths", R.string.sort_time_6months),
        TOP_NINE_MONTHS("TopNineMonths", R.string.sort_time_9months),
        TOP_YEAR("TopYear", R.string.sort_time_year),
        TOP_ALL("TopAll", R.string.sort_time_all_time),

        SCALED("Scaled", R.string.sort_scaled),
        CONTROVERSIAL("Controversial", R.string.sort_controversial);

        /** What Lemmy calls it. */
        public final String value;
        /** What users read; only the period if it is the top of a period. */
        @StringRes
        public final int title;

        Type(String value, @StringRes int title) {
            this.value = value;
            this.title = title;
        }

        /** Whether it is the top of a period, such as the last week. */
        public boolean isTopOfPeriod() {
            return this != TOP && value.startsWith(TOP.value);
        }

        /** The full name for users, such as "Hot" or "Top: Week". */
        public String describe(Context context) {
            return isTopOfPeriod() ? context.getString(R.string.sort_top_of_period, context.getString(title)) : context.getString(title);
        }

        /** Reads a stored type, given by its value or, by older versions, by the name of its constant. */
        public static Type read(@Nullable String stored, Type otherwise) {
            for (Type type : values()) {
                if (type.value.equalsIgnoreCase(stored) || type.name().equalsIgnoreCase(stored)) {
                    return type;
                }
            }
            return otherwise;
        }

        /** The period of a "top" sort, such as the last week. */
        @Nullable
        Time getTime() {
            for (Time time : Time.values()) {
                if (value.equalsIgnoreCase(TOP.value + time.value)) {
                    return time;
                }
            }
            return null;
        }

        public static Type fromValue(String value) {
            for (Type type : values()) {
                if (type.value.equalsIgnoreCase(value)) {
                    return type;
                }
            }
            return null;
        }
    }

    public enum Time {
        HOUR("hour"),
        SIX_HOURS("SixHour"),
        TWELVE_HOURS("TwelveHour"),
        DAY("day"),
        WEEK("week"),
        MONTH("month"),
        THREE_MONTHS("ThreeMonths"),
        SIX_MONTHS("SixMonths"),
        NINE_MONTHS("NineMonths"),
        YEAR("year"),
        ALL("all");

        public final String value;

        Time(String value) {
            this.value = value;
        }

        public static Time fromValue(String value) {
            for (Time time : values()) {
                if (time.value.equalsIgnoreCase(value)) {
                    return time;
                }
            }
            return null;
        }
    }
}
