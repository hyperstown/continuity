package eu.toldi.infinityforlemmy.media;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class MovingPictureTest {
    /** The first bytes of a WebP file. */
    private static byte[] webp(String kind, int flags) {
        byte[] start = Arrays.copyOf(("RIFF....WEBP" + kind + "....").getBytes(StandardCharsets.ISO_8859_1), 21);
        start[20] = (byte) flags;
        return start;
    }

    @Test
    public void allGifsCount() {
        assertTrue(MovingPicture.isStartOfOne("GIF89a and more".getBytes(StandardCharsets.ISO_8859_1)));
        assertTrue(MovingPicture.isStartOfOne("GIF87a and more".getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    public void onlySomeWebpFilesMove() {
        assertTrue(MovingPicture.isStartOfOne(webp("VP8X", 0x02)));
        assertTrue(MovingPicture.isStartOfOne(webp("VP8X", 0x12)));
        // It is transparent, but does not move.
        assertFalse(MovingPicture.isStartOfOne(webp("VP8X", 0x10)));
        assertFalse(MovingPicture.isStartOfOne(webp("VP8 ", 0x02)));
        assertFalse(MovingPicture.isStartOfOne(webp("VP8L", 0x02)));
    }

    @Test
    public void otherFilesDoNot() {
        assertFalse(MovingPicture.isStartOfOne(new byte[0]));
        assertFalse(MovingPicture.isStartOfOne("GIF".getBytes(StandardCharsets.ISO_8859_1)));
        assertFalse(MovingPicture.isStartOfOne("\u0089PNG and a lot more after that".getBytes(StandardCharsets.ISO_8859_1)));
        assertFalse(MovingPicture.isStartOfOne("RIFF....WAVE and a lot more".getBytes(StandardCharsets.ISO_8859_1)));
    }
}
