package eu.toldi.infinityforlemmy.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import okhttp3.HttpUrl;

/** The lists of words, names and websites in filters, which people type separated by commas. */
public final class FilterList {

    private FilterList() {
    }

    /** The entries of a list, as they were typed. */
    @NonNull
    public static List<String> split(@Nullable String list) {
        List<String> entries = new ArrayList<>();
        if (list != null) {
            for (String entry : list.split(",")) {
                if (!entry.trim().isEmpty()) {
                    entries.add(entry.trim());
                }
            }
        }
        return entries;
    }

    private static List<String> entries(@Nullable String list) {
        return split(list == null ? null : list.toLowerCase(Locale.ROOT));
    }

    public static boolean isEmpty(@Nullable String list) {
        return split(list).isEmpty();
    }

    public static boolean has(@Nullable String list, String entry) {
        return entries(list).contains(entry.toLowerCase(Locale.ROOT));
    }

    /** The list with the entries of another one at its end, except those that it has already. */
    @NonNull
    public static String add(@Nullable String list, @Nullable String more) {
        String result = list == null ? "" : list;
        for (String entry : split(more)) {
            if (!has(result, entry)) {
                result = isEmpty(result) ? entry : result + "," + entry;
            }
        }
        return result;
    }

    /** Whether the text contains one of the listed words. */
    public static boolean hasWordOf(@Nullable String list, String text) {
        String lowerCase = text.toLowerCase(Locale.ROOT);
        for (String word : entries(list)) {
            if (lowerCase.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the list names this community or person. An entry such as news@lemmy.world means one of them, news all with
     * that name, and *@lemmy.world all on that instance. The signs in front of names do not matter, as in /c/news, @alice
     * or !news@lemmy.world.
     */
    public static boolean hasName(@Nullable String list, String fullName) {
        String[] nameAndHost = LemmyUtils.splitFullName(fullName);
        for (String entry : entries(list)) {
            String name = entry.replaceFirst("^(?:/?[cu]/|[!@])", "");
            if (name.startsWith("*@") ? name.substring(2).equalsIgnoreCase(nameAndHost[1])
                    : name.equalsIgnoreCase(name.contains("@") ? fullName : nameAndHost[0])) {
                return true;
            }
        }
        return false;
    }

    /** Whether the address belongs to one of the listed websites or to a part of one, such as old.example.com of example.com. */
    public static boolean hasWebsiteOf(@Nullable String list, @Nullable String address) {
        HttpUrl url = address == null ? null : HttpUrl.parse(address);
        if (url == null) {
            return false;
        }
        for (String entry : entries(list)) {
            String website = LemmyUtils.host(entry);
            // Without a dot, it is a part of a name, such as youtube.
            if (website.contains(".") ? url.host().equals(website) || url.host().endsWith("." + website) : url.host().contains(website)) {
                return true;
            }
        }
        return false;
    }
}
