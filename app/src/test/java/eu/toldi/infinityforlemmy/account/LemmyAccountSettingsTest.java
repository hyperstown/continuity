package eu.toldi.infinityforlemmy.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;

import eu.toldi.infinityforlemmy.utils.LemmyFormModel;
import org.junit.Test;

import java.util.Arrays;
import java.util.Map;

public class LemmyAccountSettingsTest {
    private static final String SITE = "{"
            + "\"all_languages\":[{\"id\":0,\"code\":\"und\",\"name\":\"Undetermined\"},"
            + "{\"id\":37,\"code\":\"en\",\"name\":\"English\"},{\"id\":40,\"code\":\"fi\",\"name\":\"Suomi\"}],"
            + "\"my_user\":{\"discussion_languages\":[0,37],"
            + "\"local_user_view\":{"
            + "\"person\":{\"id\":2,\"name\":\"alice\",\"display_name\":null,\"bio\":\"Hello\","
            + "\"avatar\":\"https://lemmy.test/pictrs/image/a.png\",\"bot_account\":false},"
            + "\"local_user\":{\"email\":\"alice@example.org\",\"show_nsfw\":true,\"blur_nsfw\":false,"
            + "\"show_bot_accounts\":false,\"show_read_posts\":true,\"show_scores\":true,\"show_avatars\":true,"
            + "\"send_notifications_to_email\":false,\"default_sort_type\":\"TopDay\","
            + "\"default_listing_type\":\"Subscribed\",\"totp_2fa_enabled\":true,\"email_verified\":true}}}}";

    @Test
    public void countsTheSignsOfAPassword() {
        String nine = "123456789";
        assertFalse(LemmyAccountSettingsKt.isPasswordLengthAllowed(nine));
        assertTrue(LemmyAccountSettingsKt.isPasswordLengthAllowed(nine + "0"));
        assertTrue(LemmyAccountSettingsKt.isPasswordLengthAllowed(nine + "\uD83C\uDF75"));
        assertTrue(LemmyAccountSettingsKt.isPasswordLengthAllowed((nine + "0").repeat(6)));
        assertFalse(LemmyAccountSettingsKt.isPasswordLengthAllowed((nine + "0").repeat(6) + "1"));
    }

    @Test
    public void parsesTheSignedInUsersSettings() throws Exception {
        LemmyAccountSettings settings = LemmyAccountSettings.parse(new JSONObject(SITE));
        assertEquals("alice", settings.getName());
        assertEquals("", settings.getDisplayName());
        assertEquals("Hello", settings.getBio());
        assertEquals("", settings.getBanner());
        assertEquals("alice@example.org", settings.getEmail());
        assertTrue(settings.getShowNsfw());
        assertFalse(settings.getBlurNsfw());
        assertFalse(settings.getShowBotAccounts());
        assertEquals("TopDay", settings.getDefaultSortType());
        assertEquals("Subscribed", settings.getDefaultListingType());
        assertEquals(Arrays.asList(0, 37), settings.getDiscussionLanguages());
        assertTrue(settings.getTotpEnabled());
        assertEquals(3, LemmyAccountSettings.languages(new JSONObject(SITE)).size());
    }

    @Test
    public void knowsWhichLanguagesTheInstanceAllows() throws Exception {
        JSONObject site = new JSONObject(SITE);
        assertEquals(3, LemmyAccountSettings.allowedLanguages(site).size());
        site.put("discussion_languages", new JSONArray(Arrays.asList(40, 0)));
        assertEquals(Arrays.asList(new LemmyLanguage(0, "und", "Undetermined"), new LemmyLanguage(40, "fi", "Suomi")),
                LemmyAccountSettings.allowedLanguages(site));
    }

    @Test
    public void guestsHaveNoSettings() throws Exception {
        assertNull(LemmyAccountSettings.parse(new JSONObject("{\"all_languages\":[]}")));
    }

    @Test
    public void sendsOnlyChangedFieldsAndClearsWithEmptyStrings() throws Exception {
        LemmyAccountSettings saved = LemmyAccountSettings.parse(new JSONObject(SITE));
        assertTrue(saved.changesFrom(saved).isEmpty());

        LemmyAccountSettings edited = saved.copy(saved.getName(), " Alice ", saved.getBio(), "", saved.getBanner(),
                saved.getMatrixUserId(), saved.getEmail(), saved.getBotAccount(), false, saved.getBlurNsfw(),
                saved.getShowBotAccounts(), saved.getShowReadPosts(), saved.getShowScores(), saved.getShowAvatars(),
                saved.getSendNotificationsToEmail(), "New", saved.getDefaultListingType(), Arrays.asList(37, 0, 40),
                saved.getTotpEnabled(), saved.getEmailVerified());
        Map<String, Object> changes = edited.changesFrom(saved);
        assertEquals("Alice", changes.get("display_name"));
        assertEquals("", changes.get("avatar"));
        assertEquals(false, changes.get("show_nsfw"));
        assertEquals("New", changes.get("default_sort_type"));
        assertEquals(Arrays.asList(0, 37, 40), changes.get("discussion_languages"));
        assertEquals(5, changes.size());
    }

    @Test
    public void reordersLanguagesWithoutReportingAChange() throws Exception {
        LemmyAccountSettings saved = LemmyAccountSettings.parse(new JSONObject(SITE));
        LemmyAccountSettings reordered = saved.copy(saved.getName(), saved.getDisplayName(), saved.getBio(),
                saved.getAvatar(), saved.getBanner(), saved.getMatrixUserId(), saved.getEmail(), saved.getBotAccount(),
                saved.getShowNsfw(), saved.getBlurNsfw(), saved.getShowBotAccounts(), saved.getShowReadPosts(),
                saved.getShowScores(), saved.getShowAvatars(), saved.getSendNotificationsToEmail(),
                saved.getDefaultSortType(), saved.getDefaultListingType(), Arrays.asList(37, 0),
                saved.getTotpEnabled(), saved.getEmailVerified());
        assertTrue(reordered.changesFrom(saved).isEmpty());
    }

    @Test
    public void readsLemmyErrorCodes() {
        assertEquals("incorrect_login", LemmyFormModel.errorCode("{\"error\":\"incorrect_login\"}"));
        assertEquals("Too large", LemmyFormModel.errorCode("{\"msg\":\"Too large\"}"));
        assertNull(LemmyFormModel.errorCode("<html>"));
        assertNull(LemmyFormModel.errorCode(null));
    }
}
