package eu.toldi.infinityforlemmy.utils;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import okhttp3.HttpUrl;

/** The lists of words, names and websites in filters, which people type separated by commas. */
public final class FilterList {

    private FilterList() {
    }

    private static List<String> entries(@Nullable String list) {
        if (list == null) {
            return Collections.emptyList();
        }
        List<String> entries = new ArrayList<>();
        for (String entry : list.split(",")) {
            if (!entry.trim().isEmpty()) {
                entries.add(entry.trim().toLowerCase(Locale.ROOT));
            }
        }
        return entries;
    }

    public static boolean isEmpty(@Nullable String list) {
        return entries(list).isEmpty();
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
     * Whether the list names this community or person. An entry such as news@lemmy.world means one of them, and news all
     * with that name. The signs around names, as in !news@lemmy.world, /c/news or @alice, do not matter.
     */
    public static boolean hasName(@Nullable String list, String fullName) {
        for (String entry : entries(list)) {
            String name = entry.replaceFirst("^(?:/?[cu]/|[!@])", "");
            if (name.equalsIgnoreCase(name.contains("@") ? fullName : LemmyUtils.splitFullName(fullName)[0])) {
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
