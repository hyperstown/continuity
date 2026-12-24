package eu.toldi.infinityforlemmy.events;

import eu.toldi.infinityforlemmy.comment.Comment;

/** Somebody wrote a comment with this app. It comes as the account sees it that the app shows at the moment. */
public class CommentSentEvent {
    public final Comment comment;
    /** Whether a screen has added the comment to the number of comments of its post already. */
    public boolean isCounted;

    public CommentSentEvent(Comment comment) {
        this.comment = comment;
    }
}
