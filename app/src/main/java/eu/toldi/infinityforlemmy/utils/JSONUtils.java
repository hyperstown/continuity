package eu.toldi.infinityforlemmy.utils;

import org.json.JSONObject;

/**
 * Created by alex on 2/25/18.
 */

public class JSONUtils {
    public static final String KIND_KEY = "kind";
    public static final String TITLE_KEY = "title";
    public static final String NAME_KEY = "name";
    public static final String LINK_KEY = "link";
    public static final String NSFW_KEY = "over_18";
    public static final String WIDTH_KEY = "width";
    public static final String HEIGHT_KEY = "height";
    public static final String URL_KEY = "url";
    public static final String ID_KEY = "id";
    public static final String TEXT_KEY = "text";
    public static final String SPOILER_KEY = "spoiler";
    public static final String SUBJECT_KEY = "subject";
    public static final String GIFS_KEY = "gifs";
    public static final String THUMBNAIL_KEY = "thumbnail";
    public static final String STATE_KEY = "state";
    public static final String URLS_KEY = "urls";

    /** The text of a field, or nothing when it is missing or null, for which optString() would return "null". */
    public static String text(JSONObject object, String key) {
        return text(object, key, "");
    }

    public static String text(JSONObject object, String key, String otherwise) {
        String text = object.isNull(key) ? "" : object.optString(key);
        return text.isEmpty() ? otherwise : text;
    }
}
