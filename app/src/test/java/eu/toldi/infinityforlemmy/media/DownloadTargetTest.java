package eu.toldi.infinityforlemmy.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

public class DownloadTargetTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private String create(String name) throws IOException {
        File file = DownloadTarget.createFile(folder.getRoot(), name);
        assertTrue(file.isFile());
        return file.getName();
    }

    @Test
    public void aFileNeverTakesThePlaceOfAnother() throws IOException {
        assertEquals("art-1.jpg", create("art-1.jpg"));
        assertEquals("art-1 (1).jpg", create("art-1.jpg"));
        assertEquals("art-1 (2).jpg", create("art-1.jpg"));
        assertEquals("art-1.png", create("art-1.png"));
    }

    @Test
    public void theNumberIsBeforeTheEnding() throws IOException {
        create("Dr. Who.tar.gz");
        assertEquals("Dr. Who.tar (1).gz", create("Dr. Who.tar.gz"));
        create("no ending");
        assertEquals("no ending (1)", create("no ending"));
        create(".hidden");
        assertEquals(".hidden (1)", create(".hidden"));
    }

    @Test
    public void aMissingFolderIsAnError() {
        assertThrows(IOException.class, () -> DownloadTarget.createFile(new File(folder.getRoot(), "gone"), "a.jpg"));
    }
}
