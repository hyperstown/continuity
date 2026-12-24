package eu.toldi.infinityforlemmy.filter;

import androidx.room.Entity;

import eu.toldi.infinityforlemmy.comment.Comment;

/** Leaves out comments. */
@Entity(tableName = "comment_filters")
public class CommentFilter extends Filter {

    /** Whether a comment passes this filter. */
    public boolean allows(Comment comment) {
        return allows(comment.getText(), comment.getAuthor().getQualifiedName(), comment.getScore());
    }
}
