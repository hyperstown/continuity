package eu.toldi.infinityforlemmy.customviews

import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.withSign

/**
 * Runs the actions that the user has chosen for pulling a post or a comment to a side, a short way or a long way. The item
 * follows the finger as far as there is an action, and always slides back. The action runs when the user lets go.
 *
 * @param isForPosts whether the items are posts, rather than comments
 */
class SwipeActions(
    private val list: RecyclerView,
    private val settings: SharedPreferences,
    private val theme: CustomThemeWrapper,
    private val isForPosts: Boolean,
    private val target: Target,
) : AdjustableTouchSlopItemTouchHelper.Callback() {

    interface Target {
        fun canSwipe(holder: RecyclerView.ViewHolder): Boolean

        fun run(holder: RecyclerView.ViewHolder, action: SwipeAction)
    }

    /** The ways to pull an item. Each has its own setting. */
    enum class Pull(private val key: String, @StringRes val title: Int, private val default: SwipeAction) {
        LEFT(SharedPreferencesUtils.SWIPE_LEFT_ACTION, R.string.settings_swipe_action_swipe_left_title, SwipeAction.UPVOTE),
        FAR_LEFT("long_swipe_left_action", R.string.settings_swipe_action_far_left_title, SwipeAction.NONE),
        RIGHT(SharedPreferencesUtils.SWIPE_RIGHT_ACTION, R.string.settings_swipe_action_swipe_right_title, SwipeAction.DOWNVOTE),
        FAR_RIGHT("long_swipe_right_action", R.string.settings_swipe_action_far_right_title, SwipeAction.NONE);

        /** Comments do the same as posts until they get a setting of their own, because there was only one for both. */
        fun read(settings: SharedPreferences, isForPosts: Boolean): SwipeAction {
            val forPosts = settings.getString(key, default.value)
            return SwipeAction.of(if (isForPosts) forPosts else settings.getString(COMMENT + key, forPosts))
        }

        fun save(settings: SharedPreferences, isForPosts: Boolean, action: SwipeAction) =
            settings.edit().putString(if (isForPosts) key else COMMENT + key, action.value).apply()

        private companion object {
            const val COMMENT = "comment_"
        }
    }

    /**
     * What happens on one side. All ways are parts of the item's width.
     *
     * @param threshold how far a short way is at least
     */
    class Side(private val short: SwipeAction, private val far: SwipeAction, private val threshold: Float) {
        private val farThreshold = min(threshold * 1.75f, (threshold + 1) / 2)

        /** How far the item can be pulled. */
        val end = if (far != SwipeAction.NONE) farThreshold else if (short != SwipeAction.NONE) threshold else 0f

        /** What the icon stands for before the item is far enough. */
        val first = if (short != SwipeAction.NONE) short else far

        fun find(way: Float) = when {
            far != SwipeAction.NONE && way >= farThreshold -> far
            way >= threshold -> short
            else -> SwipeAction.NONE
        }
    }

    private val helper = AdjustableTouchSlopItemTouchHelper(this)
    private val background = ColorDrawable()
    private val icons = mutableMapOf<SwipeAction, Drawable>()
    private val iconMargin = 16 * list.resources.displayMetrics.density
    private var left = Side(SwipeAction.NONE, SwipeAction.NONE, 1f)
    private var right = left
    private var vibrates = false

    /** The item that is held where an action begins, and what happens to it when the user lets go. */
    private var held: RecyclerView.ViewHolder? = null
    private var heldAction = SwipeAction.NONE

    /**
     * To be called again whenever the user may have changed the settings.
     *
     * @param isAllowed whether the items can be pulled at all, if the user wants that
     */
    fun applySettings(isAllowed: Boolean) {
        val threshold = settings.getString(SharedPreferencesUtils.SWIPE_ACTION_THRESHOLD, "0.3")!!.toFloat()
        left = Side(Pull.LEFT.read(settings, isForPosts), Pull.FAR_LEFT.read(settings, isForPosts), threshold)
        right = Side(Pull.RIGHT.read(settings, isForPosts), Pull.FAR_RIGHT.read(settings, isForPosts), threshold)
        vibrates = settings.getBoolean(SharedPreferencesUtils.VIBRATE_WHEN_ACTION_TRIGGERED, true)
        val isEnabled = isAllowed && settings.getBoolean(SharedPreferencesUtils.ENABLE_SWIPE_ACTION, false)
        // Comments need a longer pull to start, as they are often on a screen that is swiped to the next post or tab.
        helper.attachToRecyclerView(if (isEnabled) list else null, if (isForPosts) 1f else 5f)
    }

    /** Where nothing would happen, the finger can still turn the page. */
    override fun getMovementFlags(list: RecyclerView, holder: RecyclerView.ViewHolder): Int {
        val canSwipe = target.canSwipe(holder)
        return makeMovementFlags(0, (if (canSwipe && left.end > 0) ItemTouchHelper.LEFT else 0)
                or (if (canSwipe && right.end > 0) ItemTouchHelper.RIGHT else 0))
    }

    override fun onMove(list: RecyclerView, holder: RecyclerView.ViewHolder, other: RecyclerView.ViewHolder) = false

    // An item is never swiped away: neither a long nor a fast swipe is enough.

    override fun getSwipeThreshold(holder: RecyclerView.ViewHolder) = Float.MAX_VALUE

    override fun getSwipeEscapeVelocity(defaultValue: Float) = Float.MAX_VALUE

    override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) = Unit

    override fun onChildDraw(canvas: Canvas, list: RecyclerView, holder: RecyclerView.ViewHolder, dX: Float, dY: Float, actionState: Int,
                             isHeld: Boolean) {
        val item = holder.itemView
        val side = if (dX > 0) right else left
        val action = side.find(abs(dX) / item.width)
        val way = min(abs(dX), item.width * side.end).withSign(dX)
        if (action != SwipeAction.NONE) {
            background.color = getColor(action)
            background.setBounds(0, item.top, item.right, item.bottom)
            background.draw(canvas)
        }
        if (way != 0f) {
            val icon = getIcon(if (action != SwipeAction.NONE) action else side.first)
            icon.setTint(if (action != SwipeAction.NONE) getContrast(background.color) else theme.primaryIconColor)
            val start = if (way > 0) item.left + way - iconMargin - icon.intrinsicWidth else item.right + way + iconMargin
            val top = (item.top + item.bottom - icon.intrinsicHeight) / 2
            icon.setBounds(start.toInt(), top, start.toInt() + icon.intrinsicWidth, top + icon.intrinsicHeight)
            icon.draw(canvas)
        }

        if (isHeld) {
            if (vibrates && action != SwipeAction.NONE && (held !== holder || heldAction != action)) {
                item.isHapticFeedbackEnabled = true
                item.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
            }
            held = if (action != SwipeAction.NONE) holder else null
            heldAction = action
        } else if (held === holder) {
            // The user has let go. With the system's animations turned off, the item may already be back in its place.
            held = null
            target.run(holder, heldAction)
        }
        super.onChildDraw(canvas, list, holder, way, dY, actionState, isHeld)
    }

    private fun getColor(action: SwipeAction) = when (action) {
        SwipeAction.UPVOTE -> theme.upvoted
        SwipeAction.DOWNVOTE -> theme.downvoted
        else -> theme.colorAccent
    }

    private fun getContrast(color: Int) = if (ColorUtils.calculateLuminance(color) > 0.4) Color.BLACK else Color.WHITE

    private fun getIcon(action: SwipeAction) = icons.getOrPut(action) {
        AppCompatResources.getDrawable(list.context, action.getIcon(isForPosts))!!.mutate()
    }
}
