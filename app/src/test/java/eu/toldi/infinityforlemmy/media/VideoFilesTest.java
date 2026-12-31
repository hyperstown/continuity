package eu.toldi.infinityforlemmy.media;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;

import com.google.android.exoplayer2.upstream.DataSourceException;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

import kotlin.Unit;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.Okio;
import okio.Source;
import okio.Timeout;

public class VideoFilesTest {
    private static final String ADDRESS = "https://lemmy.test/pictrs/image/a.mp4";
    private static final byte[] FILE = new byte[600_000];
    private static final long PATIENCE = 150;
    private static final long FAR = 1L << 40;

    static {
        new Random(1).nextBytes(FILE);
    }

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final Server server = new Server();
    private final List<Boolean> kept = new CopyOnWriteArrayList<>();
    private VideoFiles files;

    @Before
    public void setUp() {
        files = files(FAR, FAR);
    }

    private VideoFiles files(long largest, long ahead) {
        return new VideoFiles(new OkHttpClient.Builder().addInterceptor(server).build(), getFolder(), address -> {
            // This is how it gets into the cache.
            try {
                kept.add(Arrays.equals(FILE, read(open(0))));
            } catch (IOException e) {
                kept.add(false);
            }
            return Unit.INSTANCE;
        }, new SharedDownload.Limits(largest, ahead, PATIENCE));
    }

    private File getFolder() {
        return new File(folder.getRoot(), "videos");
    }

    private VideoFiles.Part open(long position) throws IOException {
        return files.open(ADDRESS, position, null, FAR, () -> true);
    }

    private static byte[] read(VideoFiles.Part part) throws IOException {
        try (InputStream content = part.getContent()) {
            return read(content, Integer.MAX_VALUE);
        }
    }

    private static byte[] read(InputStream content, int most) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[10_000];
        int count;
        while (result.size() < most && (count = content.read(buffer, 0, Math.min(buffer.length, most - result.size()))) >= 0) {
            result.write(buffer, 0, count);
        }
        return result.toByteArray();
    }

    private static byte[] part(int from, int to) {
        return Arrays.copyOfRange(FILE, from, to);
    }

    /** Until the download has ended. */
    private void awaitEnd() throws InterruptedException {
        while (getFolder().list().length > 0) {
            Thread.sleep(10);
        }
    }

    @Test(timeout = 10_000)
    public void aServerThatGivesPartsIsAskedForThem() throws Exception {
        server.givesParts = true;
        assertFalse(files.comesInParts(ADDRESS));
        VideoFiles.Part end = open(FILE.length - 1000);
        assertTrue(files.comesInParts(ADDRESS));
        assertEquals(1000, (long) end.getLength());
        assertArrayEquals(part(FILE.length - 1000, FILE.length), read(end));
        VideoFiles.Part beginning = files.open(ADDRESS, 0, 5000L, 0, () -> true);
        assertEquals(5000, (long) beginning.getLength());
        assertArrayEquals(part(0, 5000), read(beginning));
        assertEquals(Arrays.asList("bytes=599000-", "bytes=0-4999"), server.ranges);
        assertTrue(kept.isEmpty());
    }

    @Test(timeout = 10_000)
    public void aFileThatOnlyComesAsAWholeIsLoadedOnce() throws Exception {
        VideoFiles.Part beginning = open(0);
        assertNull("The server does not say", beginning.getLength());
        assertArrayEquals(part(0, 100), read(beginning.getContent(), 100));
        // What is in a video is at its end.
        VideoFiles.Part index = open(FILE.length - 1000);
        assertArrayEquals(part(FILE.length - 1000, FILE.length), read(index));
        beginning.getContent().close();
        VideoFiles.Part pictures = open(48);
        assertEquals("Now it is known", FILE.length - 48, (long) pictures.getLength());
        assertArrayEquals(part(48, FILE.length), read(pictures));
        awaitEnd();
        assertEquals("The players' cache has got it", List.of(true), kept);
        assertEquals(List.of("bytes=0-"), server.ranges);
        assertFalse(files.comesInParts(ADDRESS));
        read(open(0));
        assertEquals(2, server.ranges.size());
    }

    @Test(timeout = 10_000)
    public void theAnswerToALaterPartAlsoCountsForTheFirst() throws Exception {
        server.saysSize = true;
        VideoFiles.Part later = open(300_000);
        assertEquals(300_000, (long) later.getLength());
        assertArrayEquals(part(300_000, FILE.length), read(later));
        assertArrayEquals(FILE, read(open(0)));
        assertEquals(List.of("bytes=300000-"), server.ranges);
        awaitEnd();
        assertEquals(List.of(true), kept);
    }

    @Test(timeout = 10_000)
    public void itEndsWhenNobodyReads() throws Exception {
        files = files(FAR, 100_000);
        VideoFiles.Part beginning = open(0);
        read(beginning.getContent(), 10);
        beginning.getContent().close();
        awaitEnd();
        assertTrue("Only whole files are kept", kept.isEmpty());
        read(open(0));
        assertEquals(2, server.ranges.size());
    }

    @Test(timeout = 10_000)
    public void itDoesNotGoFarAheadOfItsReaders() throws Exception {
        files = files(FAR, 100_000);
        VideoFiles.Part beginning = open(0);
        read(beginning.getContent(), 1000);
        Thread.sleep(2 * PATIENCE);
        assertTrue("" + server.sent, server.sent >= 100_000 && server.sent < 200_000);
        read(beginning.getContent(), 150_000);
        assertTrue("" + server.sent, server.sent >= 151_000);
        beginning.getContent().close();
    }

    @Test(timeout = 10_000)
    public void readersWaitForWhatIsOnItsWay() throws Exception {
        server.pauseAt = 200_000;
        VideoFiles.Part beginning = open(0);
        assertEquals(200_000, read(beginning.getContent(), 200_000).length);
        Thread.sleep(50);
        new Thread(() -> server.pauseAt = Long.MAX_VALUE).start();
        assertArrayEquals(part(200_000, FILE.length), read(beginning));
    }

    @Test(timeout = 10_000)
    public void readersCanGiveUp() throws Exception {
        server.pauseAt = 1000;
        boolean[] isWanted = {true};
        VideoFiles.Part end = files.open(ADDRESS, 300_000, null, FAR, () -> isWanted[0]);
        new Thread(() -> isWanted[0] = false).start();
        assertThrows(IOException.class, () -> read(end));
        // Others go on.
        server.pauseAt = Long.MAX_VALUE;
        assertArrayEquals(FILE, read(open(0)));
        assertEquals(1, server.ranges.size());
    }

    @Test(timeout = 10_000)
    public void anInterruptedReaderStops() throws Exception {
        server.pauseAt = 1000;
        VideoFiles.Part beginning = open(0);
        read(beginning.getContent(), 1000);
        Thread.currentThread().interrupt();
        assertThrows(IOException.class, () -> read(beginning));
        server.pauseAt = Long.MAX_VALUE;
    }

    @Test(timeout = 10_000)
    public void readersAreToldWhenTheConnectionBreaks() throws Exception {
        server.breaksAt = 250_000;
        VideoFiles.Part beginning = open(0);
        assertArrayEquals("What is there can be read", part(0, 200_000), read(beginning.getContent(), 200_000));
        assertThrows(IOException.class, () -> read(beginning));
        awaitEnd();
        assertTrue(kept.isEmpty());
        server.breaksAt = Long.MAX_VALUE;
        assertArrayEquals(FILE, read(open(0)));
        assertEquals(2, server.ranges.size());
    }

    @Test(timeout = 10_000)
    public void aFileThatIsTooLargeIsNotStored() throws Exception {
        files = files(100_000, FAR);
        assertThrows("Nobody knew", IOException.class, () -> read(open(0)));
        awaitEnd();
        assertArrayEquals(part(500_000, FILE.length), read(open(500_000)));
        assertArrayEquals(part(500_000, FILE.length), read(open(500_000)));
        assertEquals("Each part has its own request", 3, server.ranges.size());

        files = files(100_000, FAR);
        server.saysSize = true;
        assertEquals(100_000, (long) open(500_000).getLength());
        assertArrayEquals(FILE, read(open(0)));
        assertTrue(kept.isEmpty());
    }

    @Test(timeout = 10_000)
    public void itOnlyGoesAsFarIntoAWholeFileAsItMay() throws Exception {
        assertThrows(IOException.class, () -> files.open(ADDRESS, 300_000, null, 200_000, () -> true));
        assertArrayEquals(FILE, read(files.open(ADDRESS, 0, null, 200_000, () -> true)));
        server.givesParts = true;
        awaitEnd();
        assertArrayEquals(part(300_000, FILE.length), read(files.open(ADDRESS, 300_000, null, 200_000, () -> true)));
    }

    @Test(timeout = 10_000)
    public void aServerIsOnlyBelievedToGivePartsIfItKnowsTheSize() throws Exception {
        server.saysThatItGivesParts = true;
        read(open(0));
        read(open(100));
        assertEquals("Like lemmy.world", 1, server.ranges.size());
        awaitEnd();
        server.saysSize = true;
        read(open(0));
        read(open(0));
        assertEquals(3, server.ranges.size());
    }

    @Test(timeout = 10_000)
    public void nothingFollowsAfterTheEnd() throws Exception {
        server.givesParts = true;
        VideoFiles.Part end = open(FILE.length);
        assertEquals(0, (long) end.getLength());
        assertEquals(0, read(end).length);
        IOException error = assertThrows(IOException.class, () -> open(FILE.length + 1));
        assertTrue(DataSourceException.isCausedByPositionOutOfRange(error));
        server.givesParts = false;
        server.saysSize = true;
        error = assertThrows(IOException.class, () -> open(FILE.length + 1));
        assertTrue(DataSourceException.isCausedByPositionOutOfRange(error));
        assertEquals(0, read(open(FILE.length)).length);
    }

    @Test(timeout = 10_000)
    public void errorsAreReported() {
        server.code = 404;
        IOException error = assertThrows(IOException.class, () -> open(0));
        assertTrue(error.getMessage(), error.getMessage().contains("404"));
        assertThrows(IOException.class, () -> files.open("not an address", 0, null, FAR, () -> true));
    }

    @Test(timeout = 10_000)
    public void leftoversAreDeleted() throws Exception {
        File leftover = new File(getFolder(), "video1.tmp");
        assertTrue(getFolder().mkdirs() && leftover.createNewFile());
        read(open(0));
        assertFalse(leftover.exists());
        awaitEnd();
    }

    private static class Server implements Interceptor {
        final List<String> ranges = new CopyOnWriteArrayList<>();
        volatile int code = 200;
        volatile boolean givesParts;
        volatile boolean saysThatItGivesParts;
        volatile boolean saysSize;
        /** Where in the file it stops to send for a while. */
        volatile long pauseAt = Long.MAX_VALUE;
        volatile long breaksAt = Long.MAX_VALUE;
        volatile long sent;

        @NonNull
        @Override
        public Response intercept(Chain chain) {
            String range = chain.request().header("Range");
            ranges.add(range);
            String[] ends = range.substring("bytes=".length()).split("-");
            int first = Integer.parseInt(ends[0]);
            int last = ends.length > 1 ? Integer.parseInt(ends[1]) + 1 : FILE.length;
            Response.Builder answer = new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("").code(code);
            if (saysThatItGivesParts) {
                answer.header("Accept-Ranges", "bytes");
            }
            if (code != 200) {
                return answer.body(ResponseBody.create("", null)).build();
            }
            if (givesParts && first >= FILE.length) {
                return answer.code(416).header("Content-Range", "bytes */" + FILE.length).body(ResponseBody.create("", null)).build();
            }
            if (givesParts) {
                return answer.code(206).header("Content-Range", "bytes " + first + "-" + (last - 1) + "/" + FILE.length)
                        .body(ResponseBody.create(part(first, last), null)).build();
            }
            sent = 0;
            return answer.body(ResponseBody.create(Okio.buffer(new WholeFile()), null, saysSize ? FILE.length : -1)).build();
        }

        private class WholeFile implements Source {
            private int position;

            @Override
            public long read(@NonNull Buffer sink, long most) throws IOException {
                while (position >= pauseAt) {
                    try {
                        Thread.sleep(5);
                    } catch (InterruptedException e) {
                        throw new IOException(e);
                    }
                }
                if (position >= breaksAt) {
                    throw new IOException("Connection reset");
                }
                if (position == FILE.length) {
                    return -1;
                }
                int count = (int) Math.min(Math.min(most, 1000), FILE.length - position);
                sink.write(FILE, position, count);
                position += count;
                sent = position;
                return count;
            }

            @NonNull
            @Override
            public Timeout timeout() {
                return Timeout.NONE;
            }

            @Override
            public void close() {
            }
        }
    }
}
