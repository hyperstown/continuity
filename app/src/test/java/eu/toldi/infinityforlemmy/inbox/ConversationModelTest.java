package eu.toldi.infinityforlemmy.inbox;

import static org.junit.Assert.assertEquals;
import static eu.toldi.infinityforlemmy.inbox.Messages.received;
import static eu.toldi.infinityforlemmy.inbox.Messages.sent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ConversationModelTest {
    @Test
    public void saysWhenTheLastOfSeveralMessagesWasWritten() {
        List<Boolean> hasInfo = new ArrayList<>();
        // From the bottom to the top: 21 and 20 belong together, 12 is from the other person, 11 and 5 are too far apart.
        for (ConversationModel.Line.Message line : ConversationModel.Companion.arrange(
                Arrays.asList(received(21), received(20), sent(12), received(11), received(5)))) {
            hasInfo.add(line.getHasInfo());
        }
        assertEquals(Arrays.asList(true, false, true, true, true), hasInfo);
    }
}
