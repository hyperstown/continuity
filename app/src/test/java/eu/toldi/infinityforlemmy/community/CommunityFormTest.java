package eu.toldi.infinityforlemmy.community;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class CommunityFormTest {
    private static String response(String visibility) {
        return "{\"community_view\":{\"community\":{\"id\":7,\"name\":\"gardening\",\"title\":\"Gardening\","
                + "\"description\":null,\"icon\":\"https://lemmy.test/pictrs/image/i.png\",\"nsfw\":false,"
                + "\"posting_restricted_to_mods\":true,\"deleted\":false" + visibility + "}},"
                + "\"discussion_languages\":[37],"
                + "\"moderators\":[{\"moderator\":{\"id\":2,\"name\":\"alice\",\"actor_id\":\"https://lemmy.test/u/alice\"}},"
                + "{\"moderator\":{\"id\":9,\"name\":\"bob\",\"actor_id\":\"https://other.test/u/bob\"}}]}";
    }

    @Test
    public void parsesCommunitySettingsAndModerators() throws Exception {
        JSONObject json = new JSONObject(response(",\"visibility\":\"LocalOnly\""));
        CommunityForm form = CommunityForm.parse(json);
        assertEquals(7, form.getId());
        assertEquals("", form.getDescription());
        assertTrue(form.getPostingRestrictedToMods());
        assertEquals(Boolean.TRUE, form.getLocalOnly());
        assertEquals(Arrays.asList(37), form.getLanguages());
        List<CommunityModerator> moderators = CommunityForm.moderators(json);
        assertEquals("alice@lemmy.test", moderators.get(0).getQualifiedName());
        assertEquals(9, moderators.get(1).getId());
    }

    @Test
    public void olderInstancesReportNoVisibility() throws Exception {
        CommunityForm form = CommunityForm.parse(new JSONObject(response("")));
        assertNull(form.getLocalOnly());
        assertFalse(form.editForm(form).containsKey("visibility"));
    }

    @Test
    public void editSendsOnlyChangesWithTheCommunityId() throws Exception {
        CommunityForm saved = CommunityForm.parse(new JSONObject(response(",\"visibility\":\"Public\"")));
        assertTrue(saved.editForm(saved).isEmpty());
        CommunityForm edited = saved.copy(saved.getId(), saved.getName(), "Gardens", "Grow things", "",
                saved.getBanner(), true, saved.getPostingRestrictedToMods(), true, saved.getLanguages(), false);
        Map<String, Object> form = edited.editForm(saved);
        assertEquals(7, form.get("community_id"));
        assertEquals("Gardens", form.get("title"));
        assertEquals("Grow things", form.get("description"));
        assertEquals("", form.get("icon"));
        assertEquals(true, form.get("nsfw"));
        assertEquals("LocalOnly", form.get("visibility"));
        assertEquals(6, form.size());
    }

    @Test
    public void createRequiresALemmyName() {
        assertTrue(CommunityForm.validName("rust_lang2"));
        assertFalse(CommunityForm.validName("Rust"));
        assertFalse(CommunityForm.validName("ab"));
        assertFalse(CommunityForm.validName("my-community"));
        CommunityForm form = new CommunityForm(0, " books ", "Books", "", "", "", false, false, null,
                Arrays.asList(40, 37), false);
        Map<String, Object> create = form.createForm();
        assertEquals("books", create.get("name"));
        assertEquals(Arrays.asList(37, 40), create.get("discussion_languages"));
        assertFalse(create.containsKey("description"));
        assertFalse(create.containsKey("visibility"));
    }
}
