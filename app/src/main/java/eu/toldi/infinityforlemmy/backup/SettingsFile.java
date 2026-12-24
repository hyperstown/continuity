package eu.toldi.infinityforlemmy.backup;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamClass;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How a backup holds one file of settings: as a JSON object such as {"theme": {"string": "2"}}. The types are written because
 * Android insists on the right ones, and JSON does not tell its kinds of numbers apart.
 */
final class SettingsFile {

    /** What Java objects of settings consist of. Texts are always allowed. */
    private static final List<String> CLASSES = Arrays.asList("java.util.HashMap", "java.util.HashSet", "java.lang.Number",
            "java.lang.Integer", "java.lang.Long", "java.lang.Float", "java.lang.Boolean");

    private SettingsFile() {
    }

    static String write(Map<String, ?> settings) throws JSONException {
        JSONObject json = new JSONObject();
        for (Map.Entry<String, ?> setting : settings.entrySet()) {
            Object value = setting.getValue();
            JSONObject typed = new JSONObject();
            if (value instanceof String) {
                typed.put("string", value);
            } else if (value instanceof Integer) {
                typed.put("int", value);
            } else if (value instanceof Long) {
                typed.put("long", value);
            } else if (value instanceof Float) {
                typed.put("float", ((Float) value).doubleValue());
            } else if (value instanceof Boolean) {
                typed.put("boolean", value);
            } else {
                typed.put("set", new JSONArray((Set<?>) value));
            }
            json.put(setting.getKey(), typed);
        }
        return json.toString();
    }

    static Map<String, Object> read(String text) throws JSONException {
        JSONObject json = new JSONObject(text);
        Map<String, Object> settings = new HashMap<>();
        for (Iterator<String> names = json.keys(); names.hasNext(); ) {
            String name = names.next();
            settings.put(name, readValue(json.getJSONObject(name)));
        }
        return settings;
    }

    private static Object readValue(JSONObject typed) throws JSONException {
        String type = typed.keys().next();
        switch (type) {
            case "string":
                return typed.getString(type);
            case "int":
                return typed.getInt(type);
            case "long":
                return typed.getLong(type);
            case "float":
                return (float) typed.getDouble(type);
            case "boolean":
                return typed.getBoolean(type);
            case "set":
                Set<String> texts = new HashSet<>();
                JSONArray stored = typed.getJSONArray(type);
                for (int i = 0; i < stored.length(); i++) {
                    texts.add(stored.getString(i));
                }
                return texts;
            default:
                throw new JSONException("Unknown type " + type);
        }
    }

    /**
     * Reads what Eternity and the first versions of this app wrote: a Java object. Such a file could make the app create
     * objects of any class, so everything that does not belong to settings is refused.
     */
    @SuppressWarnings("unchecked")
    static Map<String, Object> readObject(InputStream stream) throws IOException {
        try (ObjectInputStream input = new ObjectInputStream(stream) {
            @Override
            protected Class<?> resolveClass(ObjectStreamClass description) throws IOException, ClassNotFoundException {
                if (!CLASSES.contains(description.getName())) {
                    throw new InvalidClassException(description.getName(), "does not belong to settings");
                }
                return super.resolveClass(description);
            }
        }) {
            return (Map<String, Object>) input.readObject();
        } catch (ClassNotFoundException | ClassCastException e) {
            throw new IOException(e);
        }
    }

    /** Takes over the settings. Those that are not among them stay as they are. */
    @SuppressWarnings("unchecked")
    static void apply(Map<String, Object> settings, SharedPreferences preferences) {
        SharedPreferences.Editor editor = preferences.edit();
        for (Map.Entry<String, Object> setting : settings.entrySet()) {
            String name = setting.getKey();
            Object value = setting.getValue();
            if (value instanceof String) {
                editor.putString(name, (String) value);
            } else if (value instanceof Integer) {
                editor.putInt(name, (Integer) value);
            } else if (value instanceof Long) {
                editor.putLong(name, (Long) value);
            } else if (value instanceof Float) {
                editor.putFloat(name, (Float) value);
            } else if (value instanceof Boolean) {
                editor.putBoolean(name, (Boolean) value);
            } else if (value instanceof Set) {
                editor.putStringSet(name, (Set<String>) value);
            }
        }
        editor.apply();
    }
}
