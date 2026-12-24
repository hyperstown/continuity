package eu.toldi.infinityforlemmy.events;

/** The current account is another one now. */
public class SwitchAccountEvent {
    /** What has changed it. Its screen goes on with the new account; those that show something of the old one close. */
    public final Object source;

    public SwitchAccountEvent(Object source) {
        this.source = source;
    }
}
