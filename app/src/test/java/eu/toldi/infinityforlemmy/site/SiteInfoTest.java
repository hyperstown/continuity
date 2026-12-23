package eu.toldi.infinityforlemmy.site;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SiteInfoTest {
    private static String site(String version, String more) {
        return "{\"site_view\":{\"site\":{\"id\":1,\"name\":\"Garden\",\"sidebar\":null},"
                + "\"local_site\":{\"enable_downvotes\":false,\"enable_nsfw\":true},"
                + "\"counts\":{\"users\":5,\"posts\":4,\"comments\":3,\"communities\":2,\"users_active_month\":1}},"
                + "\"version\":\"" + version + "\"" + more + "}";
    }

    @Test
    public void readsASiteWithoutOptionalFields() throws Exception {
        SiteInfo site = SiteInfo.parseSiteInfo(site("0.19.21", ""));
        assertEquals("Garden", site.getName());
        assertNull(site.getSidebar());
        assertNull(site.getDescription());
        assertNull(site.getUser());
        assertTrue(site.getAdmins().isEmpty());
        assertFalse(site.isEnable_downvotes());
        assertEquals(5, site.getSiteStatistics().getUsers());
    }

    @Test
    public void readsTheAdministrators() throws Exception {
        SiteInfo site = SiteInfo.parseSiteInfo(site("0.19.21", ",\"admins\":[{\"person\":{\"id\":2,\"name\":\"ann\","
                + "\"actor_id\":\"https://garden.test/u/ann\",\"display_name\":null}}]"));
        assertEquals(1, site.getAdmins().size());
        assertEquals("ann@garden.test", site.getAdmins().get(0).getQualifiedName());
        assertEquals("ann", site.getAdmins().get(0).getDisplayName());
        assertEquals("", site.getAdmins().get(0).getAvatar());
    }

    @Test
    public void knowsWhichVersionsReadTheTokenFromAHeader() throws Exception {
        assertTrue(SiteInfo.parseSiteInfo(site("0.19.0", "")).supportsBearerAuth());
        assertTrue(SiteInfo.parseSiteInfo(site("1.0.0-alpha.5", "")).supportsBearerAuth());
        assertFalse(SiteInfo.parseSiteInfo(site("0.18.5", "")).supportsBearerAuth());
        assertFalse(SiteInfo.parseSiteInfo(site("unknown", "")).supportsBearerAuth());
    }
}
