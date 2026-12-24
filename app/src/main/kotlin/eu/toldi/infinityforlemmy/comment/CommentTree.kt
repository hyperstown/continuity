package eu.toldi.infinityforlemmy.comment

import eu.toldi.infinityforlemmy.comment.DiscussionLine.Continuation
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Fold
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Loading
import eu.toldi.infinityforlemmy.comment.DiscussionLine.More
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Shown

/**
 * The comments below a post, as far as they are here, and what of them is unfolded. [lines] says what to show.
 *
 * An instance sends at most [MAX_ANSWER] comments of a tree at once, and only down to a certain depth. It always tells how
 * many replies a comment has, but some of them it never sends, such as those of blocked people.
 *
 * @param startsFolded whether only the comments on the post itself are shown first
 * @param isAllowed whether the user wants to see a comment and what is below it
 */
class CommentTree(private val startsFolded: Boolean, private val isAllowed: (Comment) -> Boolean) {
    companion object {
        /** So many comments of a tree come at once. */
        const val MAX_ANSWER = 300
        /** So many levels of a tree come at once. */
        const val LEVELS = 8
        /** What is below this has a screen of its own. */
        const val MAX_DEPTH = 10
    }

    // In the order of the instance. The replies to a comment are somewhere among the others.
    private var comments = LinkedHashMap<Int, Comment>()
    private var children: Map<Int?, List<Comment>> = emptyMap()
    /** How many comments are below each one, as far as that is known from those that are here. */
    private var known: Map<Int?, Int> = emptyMap()
    /** Comments whose replies are all here, except for those that the instance keeps to itself. */
    private val complete = HashSet<Int>()
    /** What the user has folded (true) or unfolded. */
    private val folds = HashMap<Int, Boolean>()
    private val loading = HashMap<Int, Loading>()

    /** The comment that all others are below, or null if this is the whole discussion. */
    var top: Int? = null
        private set

    val isEmpty get() = comments.isEmpty()

    operator fun get(id: Int): Comment? = comments[id]

    // What is here

    /**
     * Shows other comments than before. What the user has folded stays so.
     *
     * @param top the comment that the answer is about, or null if it is about the whole discussion
     */
    fun show(answer: List<Comment>, top: Int?) {
        comments.clear()
        complete.clear()
        loading.clear()
        this.top = top
        add(answer, top)
    }

    /**
     * Adds the comments below [parent], or below the post if that is null. What is here already keeps its place.
     *
     * @param answer everything that the instance sent when it was asked for [LEVELS] levels of the tree
     */
    fun add(answer: List<Comment>, parent: Int?) {
        answer.associateByTo(comments) { it.id }
        parent?.let(loading::remove)
        // The parent comes with its replies.
        val replies = answer.filter { it.id != parent }
        if (answer.size < MAX_ANSWER) {
            // Only what is below the deepest level is missing.
            val first = if (parent == null) 0 else (comments[parent]?.depth ?: 0) + 1
            replies.filter { it.depth < first + LEVELS - 1 }.mapTo(complete) { it.id }
            parent?.let(complete::add)
        } else {
            // All replies to one comment come together, so only the last ones can be cut off.
            replies.mapNotNullTo(complete) { it.parentId }
            replies.last().parentId?.let(complete::remove)
        }
        link()
    }

    /** Adds comments that the instance sent without what is above and below them. */
    fun addSingle(answer: List<Comment>) {
        answer.associateByTo(comments) { it.id }
        // The thread starts further up if one of them is above it.
        while (true) {
            val above = top?.let { comments[it]?.parentId }
            top = if (above in comments) above else break
        }
        link()
    }

    /** Adds what the user has just written, before the others and unfolded. */
    fun addOwn(comment: Comment) {
        if (comment.id !in comments) {
            comments = LinkedHashMap<Int, Comment>().apply {
                put(comment.id, comment)
                putAll(comments)
            }
            for (id in comment.path.dropLast(1)) {
                comments[id]?.let { comments[id] = it.copy(replies = it.replies + 1) }
            }
            link()
        }
        reveal(comment.id)
    }

    /** Takes over the newer state of a comment, if it is here. */
    fun update(comment: Comment) {
        if (comment.id in comments) {
            comments[comment.id] = comment
            link()
        }
    }

    /** Has to be called when the user wants to see other comments than before. */
    fun filterAgain() = link()

    /** Says how it goes with loading the replies to a comment. */
    fun setLoading(parent: Int, state: Loading) {
        loading[parent] = state
    }

    private fun link() {
        children = comments.values.filter { isAllowed(it) }.groupBy { it.parentId }
        known = comments.values.groupingBy { it.parentId }.fold(0) { sum, comment -> sum + 1 + comment.replies }
    }

    /** How many replies the instance could still send, without those below the replies that are here. */
    private fun countMissing(comment: Comment) =
        if (comment.id in complete) 0 else maxOf(0, comment.replies - (known[comment.id] ?: 0))

    // Folding

    /** Folds the comment, or unfolds it if it is folded. */
    fun toggle(id: Int) {
        comments[id]?.let { folds[id] = foldOf(it) == Fold.OPEN }
    }

    /** Folds everything below the comment on the post that this one belongs to. Returns the id of what is left. */
    fun foldThread(id: Int): Int? = comments[id]?.path?.first()?.also { folds[it] = true }

    /** Unfolds the comment and everything that it is below. */
    fun reveal(id: Int) {
        comments[id]?.path?.dropLast(1)?.forEach { folds[it] = false }
        if (folds[id] == true) {
            folds.remove(id)
        }
    }

    private fun foldOf(comment: Comment) = when (folds[comment.id]) {
        true -> Fold.ALL
        false -> Fold.OPEN
        null -> if (startsFolded && top == null && comment.depth == 0 && comment.replies > 0) Fold.REPLIES else Fold.OPEN
    }

    // What to show

    fun lines(): List<DiscussionLine> = ArrayList<DiscussionLine>().also { lines -> starts().forEach { add(it, 0, false, lines) } }

    private fun starts(): List<Comment> = if (top == null) children[null].orEmpty() else listOfNotNull(comments[top])

    private fun add(comment: Comment, depth: Int, ignoresFolds: Boolean, lines: MutableList<DiscussionLine>) {
        val fold = if (ignoresFolds) Fold.OPEN else foldOf(comment)
        lines += Shown(comment, depth, fold)
        if (fold != Fold.OPEN) {
            return
        }
        val replies = children[comment.id].orEmpty()
        val missing = countMissing(comment)
        if (depth == MAX_DEPTH) {
            if (replies.isNotEmpty() || missing > 0) {
                lines += Continuation(comment, depth + 1)
            }
            return
        }
        replies.forEach { add(it, depth + 1, ignoresFolds, lines) }
        if (missing > 0) {
            lines += More(comment.id, depth + 1, missing, loading[comment.id] ?: Loading.NOT_YET)
        }
    }

    /**
     * Finds the next comment with these words, also in folded threads. After the last one, the first one is next.
     *
     * @param from where to go on, or null to start at the end
     */
    fun find(words: String, from: Int?, isForward: Boolean): Comment? {
        val lines = ArrayList<DiscussionLine>()
        starts().forEach { add(it, 0, true, lines) }
        val all = lines.filterIsInstance<Shown>().map { it.comment }.let { if (isForward) it else it.asReversed() }
        val next = all.indexOfFirst { it.id == from } + 1
        return (all.drop(next) + all.take(next)).firstOrNull { !it.isGone && it.text.contains(words, ignoreCase = true) }
    }
}
