package eu.toldi.infinityforlemmy.inbox;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class InboxLoaderTest {
    private static List<InboxItem> items(int newest, int oldest) {
        List<InboxItem> items = new ArrayList<>();
        for (PrivateMessage message : Messages.received(newest, oldest)) {
            items.add(new InboxItem.Message(message));
        }
        return items;
    }

    @Test
    public void goesOnWithTheNextPage() {
        InboxLoader.Box box = new InboxLoader.Box(InboxKind.MESSAGE, false);
        assertEquals(1, box.getNextPage());
        assertEquals(25, box.add(items(50, 26)).size());
        assertEquals(2, box.getNextPage());
        // Two came meanwhile, so that the second page begins with two that are known.
        assertEquals(23, box.add(items(27, 3)).size());
        assertEquals(3, box.getNextPage());
    }

    @Test
    public void unreadThingsMoveUpWhenOthersAreRead() {
        InboxLoader.Box box = new InboxLoader.Box(InboxKind.MESSAGE, true);
        List<InboxItem> first = items(50, 26);
        box.add(first);
        assertEquals(2, box.getNextPage());
        first.get(3).setRead(true);
        // The instance now has one of the second page on the first.
        assertEquals(1, box.getNextPage());
        assertEquals(1, box.add(items(49, 25)).size());
        assertEquals(2, box.getNextPage());
    }

    @Test
    public void doesNotAskForTheSameUnreadThingsForever() {
        InboxLoader.Box box = new InboxLoader.Box(InboxKind.MESSAGE, true);
        List<InboxItem> first = items(50, 26);
        box.add(first);
        first.get(0).setRead(true);
        // The instance does not know that yet.
        assertEquals(Collections.emptyList(), box.add(items(50, 26)));
        assertEquals(2, box.getNextPage());
    }
}
