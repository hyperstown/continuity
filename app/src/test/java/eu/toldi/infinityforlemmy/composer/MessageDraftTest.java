package eu.toldi.infinityforlemmy.composer;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MessageDraftTest {
    @Test
    public void survivesBeingStored() {
        MessageDraft draft = MessageDraft.Companion.read(new MessageDraft("bob@other.test", "Hi \"Bob\"\nHow are you?").write());
        assertEquals("bob@other.test", draft.getRecipient());
        assertEquals("Hi \"Bob\"\nHow are you?", draft.getText());
    }

    @Test
    public void canBeWithoutARecipient() {
        MessageDraft draft = MessageDraft.Companion.read("{\"recipient\":\"\",\"text\":\"Hi\"}");
        assertEquals("", draft.getRecipient());
        assertEquals("Hi", draft.getText());
    }
}
