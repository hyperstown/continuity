package eu.toldi.infinityforlemmy.customtheme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class PredefinedThemesTest {
    private static final int THEMES = 14;
    private Map<String, int[]> table;

    @Before
    public void readTable() throws IOException {
        try (InputStream file = new FileInputStream("src/main/res/raw/themes.txt")) {
            table = PredefinedThemes.read(file);
        }
    }

    @Test
    public void saysEverythingAboutEveryTheme() {
        Set<String> fields = new HashSet<>();
        ThemeItem.USES.forEach(item -> fields.add(item.getField().getName()));
        ThemeItem.COLORS.forEach(item -> fields.add(item.getField().getName()));
        ThemeItem.BARS.forEach(item -> fields.add(item.getField().getName()));
        assertEquals(fields, table.keySet());
        table.forEach((field, values) -> assertEquals(field, THEMES, values.length));
    }

    @Test
    public void startsWithOneThemeForEachType() {
        for (int type = CustomThemeWrapper.LIGHT; type <= CustomThemeWrapper.AMOLED; type++) {
            for (int use = CustomThemeWrapper.LIGHT; use <= CustomThemeWrapper.AMOLED; use++) {
                assertEquals(type == use ? 1 : 0, table.get(ThemeItem.USES.get(use).getField().getName())[type]);
            }
        }
    }

    @Test
    public void understandsColorsWithAndWithoutOpacity() {
        assertEquals(0xFF0336FF, table.get("colorPrimary")[0]);
        assertEquals(0x8A000000, table.get("secondaryTextColor")[0]);
    }

    /** Somebody has to be able to read what stands on it. */
    @Test
    public void hasNoTransparentBackgrounds() {
        for (String background : new String[]{"backgroundColor", "cardViewBackgroundColor", "readPostCardViewBackgroundColor",
                "filledCardViewBackgroundColor", "readPostFilledCardViewBackgroundColor", "commentBackgroundColor"}) {
            for (int color : table.get(background)) {
                assertEquals(background, 0xFF, color >>> 24);
            }
        }
    }

    @Test
    public void hasReadableTextsAndIcons() {
        String page = "backgroundColor", card = "cardViewBackgroundColor", comment = "commentBackgroundColor";
        assertContrast(page, "primaryTextColor", "secondaryTextColor", "primaryIconColor", "colorAccent", "sendMessageIconColor");
        assertContrast(card, "primaryTextColor", "secondaryTextColor", "postTitleColor", "postContentColor", "postIconAndInfoColor",
                "colorAccent", "linkColor", "subreddit", "username", "moderator", "admin", "upvoted", "downvoted", "lockedIconTint",
                "stickiedPostIconTint", "upvoteRatioIconTint");
        assertContrast(comment, "commentColor", "commentIconAndInfoColor", "colorAccent", "linkColor", "username", "submitter",
                "moderator", "admin", "currentUser", "upvoted", "downvoted");
        assertContrast("filledCardViewBackgroundColor", "postTitleColor", "postContentColor", "postIconAndInfoColor");
        assertContrast("readPostCardViewBackgroundColor", "readPostTitleColor", "readPostContentColor");
        assertContrast("readPostFilledCardViewBackgroundColor", "readPostTitleColor", "readPostContentColor");
        assertContrast("fullyCollapsedCommentBackgroundColor", "commentColor");
        assertContrast("singleCommentThreadBackgroundColor", "commentColor", "commentIconAndInfoColor");
        assertContrast("unreadMessageBackgroundColor", "commentColor", "secondaryTextColor");
        assertContrast("receivedMessageBackgroundColor", "receivedMessageTextColor");
        assertContrast("sentMessageBackgroundColor", "sentMessageTextColor");
        assertContrast("colorPrimary", "toolbarPrimaryTextAndIconColor", "toolbarSecondaryTextColor");
        assertContrast("colorPrimaryLightTheme", "buttonTextColor");
        assertContrast("colorAccent", "fabIconColor");
        assertContrast("bottomAppBarBackgroundColor", "bottomAppBarIconColor");
        assertContrast("tabLayoutWithExpandedCollapsingToolbarTabBackground",
                "tabLayoutWithExpandedCollapsingToolbarTextColor", "tabLayoutWithExpandedCollapsingToolbarTabIndicator");
        assertContrast("tabLayoutWithCollapsedCollapsingToolbarTabBackground",
                "tabLayoutWithCollapsedCollapsingToolbarTextColor", "tabLayoutWithCollapsedCollapsingToolbarTabIndicator");
        assertContrast("subscribed", "chipTextColor");
        assertContrast("unsubscribed", "chipTextColor");
        assertContrast("postTypeBackgroundColor", "postTypeTextColor");
        assertContrast("nsfwBackgroundColor", "nsfwTextColor");
        assertContrast("mediaIndicatorBackgroundColor", "mediaIndicatorIconColor");
        assertContrast("noPreviewPostTypeBackgroundColor", "noPreviewPostTypeIconTint");
    }

    /** What only sets something apart may be fainter, or just as bright but of another colour. */
    @Test
    public void hasVisibleLinesAndMarks() {
        assertDifference("backgroundColor", "dividerColor", "receivedMessageBackgroundColor", "sentMessageBackgroundColor");
        assertDifference("cardViewBackgroundColor", "dividerColor", "voteAndReplyUnavailableButtonColor");
        assertDifference("commentBackgroundColor", "dividerColor", "voteAndReplyUnavailableButtonColor",
                "singleCommentThreadBackgroundColor", "unreadMessageBackgroundColor", "fullyCollapsedCommentBackgroundColor",
                "commentVerticalBarColor1", "commentVerticalBarColor2", "commentVerticalBarColor3", "commentVerticalBarColor4",
                "commentVerticalBarColor5", "commentVerticalBarColor6", "commentVerticalBarColor7");
    }

    private void assertDifference(String background, String... colors) {
        for (String color : colors) {
            for (int theme = 0; theme < THEMES; theme++) {
                int first = table.get(color)[theme], second = table.get(background)[theme], difference = 0;
                for (int shift = 0; shift < 24; shift += 8) {
                    difference = Math.max(difference, Math.abs((first >> shift & 0xFF) - (second >> shift & 0xFF)));
                }
                assertTrue(color + " on " + background + " in theme " + theme + ": " + difference, difference >= 24);
            }
        }
    }

    /** Checks in every theme that the colours can be told from the one behind them. */
    private void assertContrast(String background, String... colors) {
        for (String color : colors) {
            for (int theme = 0; theme < THEMES; theme++) {
                int behind = table.get(background)[theme];
                double contrast = contrast(table.get(color)[theme], behind);
                assertTrue(color + " on " + background + " in theme " + theme + ": " + contrast, contrast >= 2);
            }
        }
    }

    /** From 1 (the same) to 21 (black and white), as the Web Content Accessibility Guidelines measure it. */
    private static double contrast(int color, int background) {
        double first = luminance(color, background) + 0.05, second = luminance(background, background) + 0.05;
        return Math.max(first, second) / Math.min(first, second);
    }

    private static double luminance(int color, int background) {
        double opacity = (color >>> 24) / 255.0, sum = 0;
        double[] weights = {0.2126, 0.7152, 0.0722};
        for (int i = 0; i < weights.length; i++) {
            int shift = 16 - 8 * i;
            double part = (opacity * (color >> shift & 0xFF) + (1 - opacity) * (background >> shift & 0xFF)) / 255;
            sum += weights[i] * (part <= 0.03928 ? part / 12.92 : Math.pow((part + 0.055) / 1.055, 2.4));
        }
        return sum;
    }
}
