package eu.toldi.infinityforlemmy.fragments

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.adapters.ListingAdapter
import eu.toldi.infinityforlemmy.bottomsheetfragments.CommentMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentActions
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.comment.row.CommentPlacesAdapter
import eu.toldi.infinityforlemmy.comment.row.CommentRow
import eu.toldi.infinityforlemmy.comment.row.CommentRows
import eu.toldi.infinityforlemmy.customviews.SwipeActions
import eu.toldi.infinityforlemmy.events.CommentChangedEvent
import eu.toldi.infinityforlemmy.post.PostPageModel
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import javax.inject.Inject
import javax.inject.Named

/** A list in which comments stand outside their posts. */
abstract class CommentPlacesFragment<T : Any> : ListingFragment<T>(), CommentRows.Listener, CommentMenuBottomSheetFragment.Host {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences

    final override lateinit var commentActions: CommentActions
        private set

    /** There is none: each comment belongs to another one. */
    final override val discussion: PostPageModel? get() = null

    protected abstract val place: CommentRows.Place

    private lateinit var comments: CommentPlacesAdapter<T>
    private lateinit var swipeActions: SwipeActions

    protected abstract fun createAdapter(rows: CommentRows, glide: RequestManager, retryLoadingMore: Runnable): CommentPlacesAdapter<T>

    override fun createAdapter(retryLoadingMore: Runnable): ListingAdapter<T, *> {
        val glide = Glide.with(this)
        comments = createAdapter(CommentRows(activity, glide, commentActions, place, readSettings(), mutableSetOf(), this), glide,
            retryLoadingMore)
        return comments
    }

    /** Those that the user can choose are for the threads of a discussion. */
    override fun hasLines() = true

    private fun readSettings() = CommentSettings.read(activity, settings, currentAccount)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        commentActions = CommentActions(activity)
        val view = super.onCreateView(inflater, container, savedInstanceState)
        swipeActions = SwipeActions(binding.recyclerViewListingFragment, settings, theme, false, object : SwipeActions.Target {
            override fun canSwipe(row: RecyclerView.ViewHolder) = row is CommentRow

            override fun run(row: RecyclerView.ViewHolder, action: Int) = (row as CommentRow).runSwipeAction(action)
        })
        EventBus.getDefault().register(this)
        return view
    }

    override fun onStart() {
        super.onStart()
        swipeActions.readSettings(settings)
        swipeActions.setEnabled(settings.getBoolean(SharedPreferencesUtils.ENABLE_SWIPE_ACTION, false))
        if (readSettings() != comments.rows.settings) {
            rebuildRows()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        EventBus.getDefault().unregister(this)
    }

    @Subscribe
    fun onCommentChanged(event: CommentChangedEvent) = comments.show(event.comment)

    // What the rows and the menu ask for

    override fun open(comment: Comment) = startActivity(ViewPostDetailActivity.intent(activity, comment))

    override fun openMenu(comment: Comment) = CommentMenuBottomSheetFragment.show(this, comment)

    /** There is nothing below a comment in a list. */
    override fun toggle(comment: Comment) = Unit

    override fun findComment(id: Int): Comment? = comments.find(id)
}
