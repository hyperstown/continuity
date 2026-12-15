package eu.toldi.infinityforlemmy.user;

import org.json.JSONException;
import org.json.JSONObject;

import eu.toldi.infinityforlemmy.utils.LemmyUtils;

public class MyUserInfo {

    private final String qualifiedName;
    private final String name;
    private final String displayName;
    private final String profileImageUrl;
    private final String bannerImageUrl;
    private final boolean admin;

    private MyUserInfo(String qualifiedName, String name, String displayName, String profileImageUrl, String bannerImageUrl,
                       boolean admin) {
        this.qualifiedName = qualifiedName;
        this.name = name;
        this.displayName = displayName;
        this.profileImageUrl = profileImageUrl;
        this.bannerImageUrl = bannerImageUrl;
        this.admin = admin;
    }

    /** Whether the signed-in user administers their instance. */
    public boolean isAdmin() {
        return admin;
    }

    public String getQualifiedName() {
        return qualifiedName;
    }

    public String getName() {
        return name;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getProfileImageUrl() {
        return profileImageUrl;
    }

    public String getBannerImageUrl() {
        return bannerImageUrl;
    }

    public static MyUserInfo parseFromSiteInfo(String siteInfoJson) throws JSONException {
        JSONObject siteInfo = new JSONObject(siteInfoJson);
        JSONObject myUser = siteInfo.optJSONObject("my_user");
        if (myUser == null) {
            return null;
        }
        JSONObject localUserView = myUser.getJSONObject("local_user_view");
        JSONObject person = localUserView.getJSONObject("person");

        String qualifiedName = LemmyUtils.actorID2FullName(person.getString("actor_id"));
        String name = person.getString("name");
        String displayName = person.isNull("display_name") || person.optString("display_name").isEmpty()
                ? name : person.getString("display_name");
        String avatar = person.optString("avatar");
        String banner = person.optString("banner");

        boolean admin = localUserView.optJSONObject("local_user") != null && localUserView.getJSONObject("local_user").optBoolean("admin")
                || person.optBoolean("admin");
        return new MyUserInfo(qualifiedName, name, displayName, avatar, banner, admin);
    }
}
