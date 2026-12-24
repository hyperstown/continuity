package eu.toldi.infinityforlemmy.events;

/** The current account has another number of unread things in its inbox now. */
public class InboxCountEvent {
    public final int count;

    public InboxCountEvent(int count) {
        this.count = count;
    }
}
