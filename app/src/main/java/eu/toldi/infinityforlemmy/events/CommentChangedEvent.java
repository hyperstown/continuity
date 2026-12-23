package eu.toldi.infinityforlemmy.events;

import eu.toldi.infinityforlemmy.comment.Comment;

/** A comment was voted on, saved, edited, deleted or restored. Every screen that shows it takes over its new state. */
public class CommentChangedEvent {
    public final Comment comment;

    public CommentChangedEvent(Comment comment) {
        this.comment = comment;
    }
}
