package eu.toldi.infinityforlemmy.user;

import org.json.JSONException;
import org.json.JSONObject;

import eu.toldi.infinityforlemmy.utils.JSONUtils;

public final class ParseUserData {

    private ParseUserData() {
    }

    /** Reads the answer of GET /user. */
    public static UserData readUser(String body) throws JSONException {
        return readPerson(new JSONObject(body).getJSONObject("person_view"));
    }

    /** Reads a person view, as in a profile or in the results of a search. */
    public static UserData readPerson(JSONObject view) throws JSONException {
        JSONObject person = view.getJSONObject("person");
        JSONObject counts = view.getJSONObject("counts");
        UserStats stats = new UserStats(counts.optInt("post_count"), counts.optInt("post_score"),
                counts.optInt("comment_count"), counts.optInt("comment_score"));
        UserData user = new UserData(person.getInt("id"), person.getString("name"), JSONUtils.text(person, "display_name"),
                JSONUtils.text(person, "avatar"), person.getBoolean("banned"), person.getString("published"),
                person.getString("actor_id"), person.getBoolean("local"), person.getBoolean("deleted"),
                // Lemmy 0.19 reports the role on the person view; older versions put it on the person.
                view.optBoolean("is_admin", person.optBoolean("admin")), person.getBoolean("bot_account"),
                person.getInt("instance_id"), stats);
        user.setBanner(JSONUtils.text(person, "banner"));
        user.setBio(JSONUtils.text(person, "bio"));
        return user;
    }
}
