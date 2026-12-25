package eu.toldi.infinityforlemmy.customtheme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThemeJsonTest {
    private final ThemeJson json = new ThemeJson(ThemeJsonTest::create);

    /** @return a theme in which every colour is another one */
    private static CustomTheme create(int type) {
        CustomTheme theme = new CustomTheme("Default " + type);
        for (int i = 0; i < ThemeItem.COLORS.size(); i++) {
            ThemeItem.COLORS.get(i).getField().set(theme, 0x80010000 * (type + 1) + i);
        }
        theme.isLightNavBar = true;
        return theme;
    }

    @Test
    public void readsWhatItHasWritten() {
        CustomTheme theme = create(CustomThemeWrapper.LIGHT);
        theme.name = "Mine";
        theme.isAmoledTheme = true;
        theme.isLightStatusBar = true;

        CustomTheme read = json.read(json.write(theme));

        assertEquals("Mine", read.name);
        assertTrue(ThemeItemKt.looksLike(theme, read));
        assertFalse(read.isLightTheme);
        assertFalse(read.isDarkTheme);
        assertTrue(read.isAmoledTheme);
    }

    @Test
    public void readsBackupsOfEarlierVersions() {
        CustomTheme read = json.read("{\"name\": \"Old\", \"isDarkTheme\": true, \"colorPrimary\": -16777216, \"flairTextColor\": 5,"
                + " \"isLightNavBar\": false}");

        assertEquals("Old", read.name);
        assertTrue(read.isDarkTheme);
        assertEquals(0xFF000000, read.colorPrimary);
        assertFalse(read.isLightNavBar);
    }

    @Test
    public void takesWhatIsMissingFromTheThemeOfTheSameType() {
        CustomTheme read = json.read("{\"name\": \"Few\", \"isDarkTheme\": true, \"colorAccent\": \"#123456\"}");

        assertEquals(0xFF123456, read.colorAccent);
        assertEquals(create(CustomThemeWrapper.DARK).admin, read.admin);
        assertTrue(read.isLightNavBar);
    }

    @Test
    public void refusesWhatIsNoTheme() {
        for (String text : new String[]{"", "null", "{}", "[]", "hello", "{\"name\": \" \"}", "{\"name\": null}", "{\"name\": {}}",
                "{\"name\": \"X\", \"colorAccent\": \"red\"}", "{\"name\": \"X\", \"colorAccent\": \"#red\"}",
                "{\"name\": \"X\", \"colorAccent\": {}}", "{\"name\": \"X\"} and more"}) {
            assertNull(text, json.read(text));
        }
    }
}
