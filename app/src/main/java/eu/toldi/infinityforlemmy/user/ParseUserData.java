package eu.toldi.infinityforlemmy.user;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

public final class ParseUserData {

    private ParseUserData() {
    }

    /** Reads the answer of GET /user. */
    public static UserData readUser(String body) throws JSONException {
        JSONObject answer = new JSONObject(body);
        UserData user = readPerson(answer.getJSONObject("person_view"));
        JSONArray moderated = answer.optJSONArray("moderates");
        List<String> names = new ArrayList<>();
        for (int i = 0; moderated != null && i < moderated.length(); i++) {
            JSONObject community = moderated.getJSONObject(i).getJSONObject("community");
            names.add(LemmyUtils.fullName(community.getString("name"), community.getString("actor_id")));
        }
        user.setModeratedCommunities(names);
        return user;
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
        user.setMatrixId(JSONUtils.text(person, "matrix_user_id"));
        return user;
    }
}
