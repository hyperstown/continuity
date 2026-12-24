package eu.toldi.infinityforlemmy.events;

import eu.toldi.infinityforlemmy.inbox.PrivateMessage;

/** A private message has a new state, for example because the user has deleted it. */
public class PrivateMessageChangedEvent {
    public final PrivateMessage message;

    public PrivateMessageChangedEvent(PrivateMessage message) {
        this.message = message;
    }
}
