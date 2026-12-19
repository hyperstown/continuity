package eu.toldi.infinityforlemmy.activities;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ImgurLinkTest {
    @Test
    public void titleSlugsAreLeftOut() {
        assertEquals("AbC123", LinkResolverActivity.imgurId("funny-cat-AbC123"));
        assertEquals("AbC123", LinkResolverActivity.imgurId("AbC123"));
    }

    @Test
    public void aTrailingDashKeepsTheSegment() {
        assertEquals("odd-", LinkResolverActivity.imgurId("odd-"));
    }
}
