package eu.toldi.infinityforlemmy.events;

/** The user hid a post, or shows it again. */
public class PostVisibilityChangedEvent {
    public final int postId;
    public final boolean hidden;

    public PostVisibilityChangedEvent(int postId, boolean hidden) {
        this.postId = postId;
        this.hidden = hidden;
    }
}
