package eu.toldi.infinityforlemmy.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static eu.toldi.infinityforlemmy.inbox.Messages.deleted;
import static eu.toldi.infinityforlemmy.inbox.Messages.ids;
import static eu.toldi.infinityforlemmy.inbox.Messages.received;
import static eu.toldi.infinityforlemmy.inbox.Messages.sent;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MessageHistoryTest {
    private final MessageHistory history = new MessageHistory();

    private void renew(List<PrivateMessage> page) {
        history.renew(page, Collections.emptySet());
    }

    @Test
    public void growsAtBothEnds() {
        renew(received(50, 26));
        assertFalse(history.isComplete());
        assertEquals(2, history.getNextPage());
        history.addOlder(received(25, 11));
        assertTrue(history.isComplete());
        renew(received(52, 28));
        assertTrue(history.isComplete());
        assertEquals(ids(received(52, 11)), ids(history.getAll()));
    }

    @Test
    public void asksForThePageThatHasSomethingNew() {
        renew(received(50, 26));
        // Three messages came meanwhile, so that the second page has moved on.
        renew(received(53, 29));
        assertEquals(2, history.getNextPage());
        history.addOlder(received(28, 4));
        assertEquals(ids(received(53, 4)), ids(history.getAll()));
        assertEquals(3, history.getNextPage());
    }

    @Test
    public void doesNotAskForTheSamePageForever() {
        renew(received(50, 26));
        history.addOlder(received(50, 26));
        assertEquals(3, history.getNextPage());
        assertFalse(history.isComplete());
    }

    @Test
    public void forgetsWhatWasDeletedElsewhere() {
        renew(Arrays.asList(received(5), sent(4), received(3)));
        renew(Arrays.asList(received(5), received(3)));
        assertEquals(Arrays.asList(5, 3), ids(history.getAll()));
    }

    @Test
    public void keepsWhatTheUserHasDeletedHere() {
        renew(Arrays.asList(received(5), sent(4), received(3)));
        history.put(deleted(sent(4)));
        renew(Arrays.asList(received(6), received(5), received(3)));
        assertEquals(Arrays.asList(6, 5, 4, 3), ids(history.getAll()));
        assertTrue(history.get(4).isDeleted());
        // The instance does not count it.
        assertEquals(1, history.getNextPage());
    }

    @Test
    public void keepsWhatWasSentWhileThePageWasOnItsWay() {
        renew(received(30, 6));
        history.put(sent(31));
        history.renew(received(30, 6), Collections.singleton(31));
        assertEquals(31, history.getAll().get(0).getId());
        renew(received(30, 6));
        assertEquals(30, history.getAll().get(0).getId());
    }

    @Test
    public void startsAgainWhenSomethingMayBeMissingInBetween() {
        renew(received(50, 26));
        history.addOlder(received(25, 1));
        assertFalse(history.isComplete());
        renew(received(90, 66));
        assertEquals(ids(received(90, 66)), ids(history.getAll()));
        assertFalse(history.isComplete());
        assertEquals(2, history.getNextPage());
        assertNull(history.get(50));
    }

    @Test
    public void isCompleteWithoutAnyMessages() {
        renew(Collections.emptyList());
        assertTrue(history.isComplete());
        assertEquals(Collections.emptyList(), history.getAll());
    }
}
