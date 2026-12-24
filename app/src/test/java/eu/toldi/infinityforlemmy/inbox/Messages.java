package eu.toldi.infinityforlemmy.inbox;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.user.BasicUserInfo;

/** Private messages for tests. */
final class Messages {
    static final BasicUserInfo ALICE = new BasicUserInfo(1, "alice", "alice@home.test", "", "Alice");
    static final BasicUserInfo BOB = new BasicUserInfo(7, "bob", "bob@other.test", "", "bob");

    private Messages() {
    }

    /** From bob to alice. @param id also says when it was written, in minutes */
    static PrivateMessage received(int id) {
        return new PrivateMessage(id, BOB, ALICE, "Message " + id, id * 60_000L, 0, false, false);
    }

    /** From alice to bob. */
    static PrivateMessage sent(int id) {
        return new PrivateMessage(id, ALICE, BOB, "Message " + id, id * 60_000L, 0, false, false);
    }

    static PrivateMessage deleted(PrivateMessage message) {
        return new PrivateMessage(message.getId(), message.getAuthor(), message.getRecipient(), message.getText(), message.getPublished(),
                0, message.isRead(), true);
    }

    /** What bob wrote, from the newest one back to the oldest. */
    static List<PrivateMessage> received(int newest, int oldest) {
        List<PrivateMessage> messages = new ArrayList<>();
        for (int id = newest; id >= oldest; id--) {
            messages.add(received(id));
        }
        return messages;
    }

    static List<Integer> ids(List<PrivateMessage> messages) {
        List<Integer> ids = new ArrayList<>();
        for (PrivateMessage message : messages) {
            ids.add(message.getId());
        }
        return ids;
    }
}
