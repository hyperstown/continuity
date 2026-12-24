package eu.toldi.infinityforlemmy.comment

import eu.toldi.infinityforlemmy.apis.LoadFailure

/** Something that a discussion shows, from top to bottom. */
sealed class DiscussionLine {
    enum class Loading { NOT_YET, NOW, FAILED }

    enum class Fold {
        OPEN,
        /** Only the replies are out of sight. */
        REPLIES,
        /** The user has folded the comment itself, too. */
        ALL,
    }

    /** What sets a comment apart from the others. */
    enum class Mark {
        NONE,
        /** Written since the user was here last. */
        NEW,
        /** The user came for this one. */
        OPENED,
        /** It has the words that the user is looking for. */
        FOUND,
        /** In the inbox: the user has not read it yet. */
        UNREAD,
    }

    /** @property depth how far it is moved in */
    data class Shown(val comment: Comment, val depth: Int, val fold: Fold, val mark: Mark = Mark.NONE) : DiscussionLine()

    /** Stands for [count] replies to the comment [parent] that are not loaded. */
    data class More(val parent: Int, val depth: Int, val count: Int, val loading: Loading) : DiscussionLine()

    /** Leads to replies that are too deep for this screen. */
    data class Continuation(val parent: Comment, val depth: Int) : DiscussionLine()

    /** Says that this is only one thread, and leads to what is above and beside it. */
    data class Thread(val hasParents: Boolean, val loading: Loading) : DiscussionLine()

    /** Stands for more comments on the post itself. */
    data class Rest(val loading: Loading) : DiscussionLine()

    /** The first comments are on their way. */
    object Wait : DiscussionLine()

    data class Failed(val failure: LoadFailure) : DiscussionLine()

    /** There is nothing to show. @property isThread whether the comment that the user came for is missing, or else all of them */
    data class None(val isThread: Boolean) : DiscussionLine()
}
