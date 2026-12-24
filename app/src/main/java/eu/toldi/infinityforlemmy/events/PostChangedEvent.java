package eu.toldi.infinityforlemmy.events;

import eu.toldi.infinityforlemmy.post.Post;

/**
 * A post was voted on, saved, hidden, read, edited, deleted or loaded again. Every screen that shows it takes over its
 * new state.
 */
public class PostChangedEvent {
    public final Post post;

    public PostChangedEvent(Post post) {
        this.post = post;
    }
}
