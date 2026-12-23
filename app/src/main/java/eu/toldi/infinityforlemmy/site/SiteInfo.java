package eu.toldi.infinityforlemmy.site;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.user.MyUserInfo;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

public class SiteInfo {

    private int id;
    private String name;
    private String sidebar;
    private String description;
    private boolean enable_downvotes;
    private boolean enable_nsfw;
    private boolean community_creation_admin_only;

    private String version;

    private List<BasicUserInfo> admins;

    SiteStatistics siteStatistics;

    private final MyUserInfo user;

    public SiteInfo(int id, String name, String version, String sidebar, String description, boolean enable_downvotes, boolean enable_nsfw, boolean community_creation_admin_only, List<BasicUserInfo> admins, SiteStatistics siteStatistics, MyUserInfo user) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.sidebar = sidebar;
        this.description = description;
        this.enable_downvotes = enable_downvotes;
        this.enable_nsfw = enable_nsfw;
        this.community_creation_admin_only = community_creation_admin_only;
        this.admins = admins;
        this.siteStatistics = siteStatistics;
        this.user = user;
    }

    /** Who asked, or null when signed out. */
    public MyUserInfo getUser() {
        return user;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSidebar() {
        return sidebar;
    }

    public String getDescription() {
        return description;
    }

    public boolean isEnable_downvotes() {
        return enable_downvotes;
    }

    public boolean isEnable_nsfw() {
        return enable_nsfw;
    }

    public boolean isCommunity_creation_admin_only() {
        return community_creation_admin_only;
    }

    public List<BasicUserInfo> getAdmins() {
        return admins;
    }

    public SiteStatistics getSiteStatistics() {
        return siteStatistics;
    }

    public String getVersion() {
        return version;
    }

    public boolean supportsBearerAuth() {
        String[] parts = version == null ? new String[0] : version.split("\\.", 3);
        if (parts.length < 2) return false;
        try {
            int major = Integer.parseInt(parts[0]);
            return major > 0 || (major == 0 && Integer.parseInt(parts[1]) >= 19);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static SiteInfo parseSiteInfo(String siteInfoJson) throws JSONException {
        JSONObject siteInfo = new JSONObject(siteInfoJson);
        JSONObject siteView = siteInfo.getJSONObject("site_view");
        JSONObject site = siteView.getJSONObject("site");
        JSONObject localSite = siteView.getJSONObject("local_site");

        int id = site.getInt("id");
        String name = site.getString("name");
        String sidebar = JSONUtils.text(site, "sidebar", null);
        String version = siteInfo.getString("version");
        String description = JSONUtils.text(site, "description", null);

        boolean enable_downvotes = localSite.optBoolean("enable_downvotes", true);
        boolean enable_nsfw = localSite.optBoolean("enable_nsfw");
        boolean community_creation_admin_only = localSite.optBoolean("community_creation_admin_only");

        JSONObject counts = siteView.getJSONObject("counts");
        List<BasicUserInfo> admins = new ArrayList<>();
        if (siteInfo.has("admins")) {
            JSONArray adminsJson = siteInfo.getJSONArray("admins");
            for (int i = 0; i < adminsJson.length(); i++) {
                JSONObject adminJson = adminsJson.getJSONObject(i).getJSONObject("person");
                admins.add(new BasicUserInfo(adminJson.getInt("id"), adminJson.getString("name"),
                        LemmyUtils.fullName(adminJson.getString("name"), adminJson.getString("actor_id")),
                        JSONUtils.text(adminJson, "avatar"),
                        JSONUtils.text(adminJson, "display_name", adminJson.getString("name")))
                );
            }
        }

        return new SiteInfo(id, name, version, sidebar, description, enable_downvotes, enable_nsfw, community_creation_admin_only, admins, SiteStatistics.parseSiteStatistics(counts),
                MyUserInfo.parse(siteInfo.optJSONObject("my_user")));
    }
}
