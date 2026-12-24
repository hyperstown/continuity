package eu.toldi.infinityforlemmy.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static eu.toldi.infinityforlemmy.inbox.Messages.ALICE;
import static eu.toldi.infinityforlemmy.inbox.Messages.BOB;
import static eu.toldi.infinityforlemmy.inbox.Messages.deleted;
import static eu.toldi.infinityforlemmy.inbox.Messages.received;
import static eu.toldi.infinityforlemmy.inbox.Messages.sent;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

public class PrivateMessageTest {
    private static final String ME = "alice@home.test";

    static String view(String more) {
        return "{\"private_message\":{\"id\":19,\"creator_id\":1,\"recipient_id\":7,\"content\":\"hi\",\"deleted\":false,\"read\":true,"
                + "\"published\":\"2023-06-01T10:00:00Z\"" + more + "},"
                + "\"creator\":{\"id\":1,\"name\":\"alice\",\"display_name\":\"Alice\",\"actor_id\":\"https://home.test/u/alice\"},"
                + "\"recipient\":{\"id\":7,\"name\":\"bob\",\"actor_id\":\"https://other.test/u/bob\"}}";
    }

    @Test
    public void readsAMessage() throws Exception {
        PrivateMessage message = PrivateMessage.readAnswer("{\"private_message_view\":" + view("") + "}");
        assertEquals(19, message.getId());
        assertEquals("hi", message.getText());
        assertEquals(1685613600000L, message.getPublished());
        assertEquals(0, message.getEdited());
        assertEquals("Alice", message.getAuthor().getDisplayName());
        assertEquals("bob@other.test", message.getRecipient().getQualifiedName());
        assertTrue(message.isRead());
        assertFalse(message.isDeleted());

        List<PrivateMessage> list = PrivateMessage.readList("{\"private_messages\":[" + view(",\"updated\":\"2023-06-01T11:00:00Z\"") + "]}");
        assertEquals(1, list.size());
        assertEquals(1685617200000L, list.get(0).getEdited());
        assertEquals(Collections.emptyList(), PrivateMessage.readList("{\"private_messages\":[]}"));
    }

    @Test
    public void knowsTheOtherPerson() {
        assertEquals(BOB, sent(1).peerOf(ME));
        assertEquals(BOB, received(1).peerOf(ME));
        assertEquals(ALICE, sent(1).peerOf("bob@other.test"));
        assertTrue(sent(1).isBy("Alice@Home.test"));
        assertFalse(sent(1).isBy("alice@other.test"));
        assertTrue(received(1).isTo(ME));
    }

    @Test
    public void onlyReceivedMessagesCanBeUnread() {
        assertTrue(received(1).isUnreadBy(ME));
        assertFalse(sent(1).isUnreadBy(ME));
        assertFalse(deleted(received(1)).isUnreadBy(ME));
    }

    @Test
    public void peopleCanWriteToThemselves() {
        PrivateMessage note = new PrivateMessage(1, ALICE, ALICE, "Buy tea", 1, 0, false, false);
        assertEquals(ALICE, note.peerOf(ME));
        assertTrue(note.isBy(ME));
        assertTrue(note.isUnreadBy(ME));
    }
}
