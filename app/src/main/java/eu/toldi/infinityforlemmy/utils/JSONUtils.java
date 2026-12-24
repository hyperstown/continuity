package eu.toldi.infinityforlemmy.utils;

import org.json.JSONObject;

/**
 * Created by alex on 2/25/18.
 */

public class JSONUtils {
    public static final String KIND_KEY = "kind";
    public static final String KIND_VALUE_MORE = "more";
    public static final String DATA_KEY = "data";
    public static final String CHILDREN_KEY = "children";
    public static final String COUNT_KEY = "count";
    public static final String TITLE_KEY = "title";
    public static final String NAME_KEY = "name";
    public static final String T_KEY = "t";
    public static final String U_KEY = "u";
    public static final String LINK_KEY = "link";
    public static final String NSFW_KEY = "over_18";
    public static final String IMAGES_KEY = "images";
    public static final String WIDTH_KEY = "width";
    public static final String HEIGHT_KEY = "height";
    public static final String URL_KEY = "url";
    public static final String DEPTH_KEY = "depth";
    public static final String ID_KEY = "id";
    public static final String JSON_KEY = "json";
    public static final String PARENT_ID_KEY = "parent_id";
    public static final String ERRORS_KEY = "errors";
    public static final String ARGS_KEY = "args";
    public static final String FIELDS_KEY = "fields";
    public static final String VALUE_KEY = "value";
    public static final String TEXT_KEY = "text";
    public static final String SPOILER_KEY = "spoiler";
    public static final String DESCRIPTION_KEY = "description";
    public static final String TEXT_EDITABLE_KEY = "text_editable";
    public static final String SUBJECT_KEY = "subject";
    public static final String TYPE_KEY = "type";
    public static final String MP4_KEY = "mp4";
    public static final String S_KEY = "s";
    public static final String GIF_KEY = "gif";
    public static final String GIFS_KEY = "gifs";
    public static final String THUMBNAIL_KEY = "thumbnail";
    public static final String STATE_KEY = "state";
    public static final String FILES_KEY = "files";
    public static final String MP4_MOBILE_KEY = "mp4-mobile";
    public static final String STATUS_KEY = "status";
    public static final String URLS_KEY = "urls";
    public static final String HD_KEY = "hd";

    /** The text of a field, or nothing when it is missing or null, for which optString() would return "null". */
    public static String text(JSONObject object, String key) {
        return text(object, key, "");
    }

    public static String text(JSONObject object, String key, String otherwise) {
        String text = object.isNull(key) ? "" : object.optString(key);
        return text.isEmpty() ? otherwise : text;
    }
}
