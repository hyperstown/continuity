package eu.toldi.infinityforlemmy.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class NewestFirstTest {
    private final NewestFirst<Integer> lists = new NewestFirst<>(2, Integer::longValue);

    @Test
    public void needsTheBeginningOfAllListsFirst() {
        assertEquals(Arrays.asList(0, 1), lists.getUnclear());
        lists.add(0, Arrays.asList(9, 5), true);
        assertEquals(Collections.singletonList(1), lists.getUnclear());
        assertEquals(Collections.emptyList(), lists.take());
    }

    @Test
    public void handsOutOnlyWhatNothingCanComeBefore() {
        lists.add(0, Arrays.asList(9, 5), true);
        lists.add(1, Arrays.asList(8, 7, 3), true);
        // After 5, the first list may still have a 4.
        assertEquals(Arrays.asList(9, 8, 7, 5), lists.take());
        assertEquals(Collections.singletonList(0), lists.getUnclear());
        assertFalse(lists.isAtEnd());
        lists.add(0, Arrays.asList(4, 2), false);
        assertEquals(Arrays.asList(4, 3), lists.take());
        assertEquals(Collections.singletonList(1), lists.getUnclear());
        lists.add(1, Collections.emptyList(), false);
        assertEquals(Collections.singletonList(2), lists.take());
        assertTrue(lists.isAtEnd());
    }

    @Test
    public void goesOnWhenAPageHadNothingNew() {
        lists.add(0, Collections.emptyList(), true);
        lists.add(1, Collections.singletonList(8), false);
        assertEquals(Collections.emptyList(), lists.take());
        assertEquals(Collections.singletonList(0), lists.getUnclear());
        assertFalse(lists.isAtEnd());
    }

    @Test
    public void endsWhenAllListsAreEmpty() {
        lists.add(0, Collections.emptyList(), false);
        lists.add(1, Collections.emptyList(), false);
        assertTrue(lists.isAtEnd());
        assertEquals(Collections.emptyList(), lists.take());
        assertEquals(Collections.emptyList(), lists.getUnclear());
    }
}
