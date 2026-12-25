package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.sign

/** Moves the view in it up or down with the user's finger. If they let go of it far enough away, it leaves the screen. */
class SwipeAwayFrame(context: Context, attributes: AttributeSet?) : FrameLayout(context, attributes) {
    interface Listener {
        fun canSwipe(): Boolean

        /** @param distance how far the view is from its place: 1 is out of the screen */
        fun onMoved(distance: Float)

        fun onSwipedAway()
    }

    var listener: Listener? = null

    private val content: View get() = getChildAt(0)
    private val configuration = ViewConfiguration.get(context)
    private var velocity: VelocityTracker? = null
    private var startX = 0f
    private var startY = 0f
    private var isSwiping = false
    /** Whether the finger may still begin to swipe. */
    private var isWaiting = false

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                isSwiping = false
                isWaiting = listener?.canSwipe() == true
            }
            // Two fingers do something else.
            MotionEvent.ACTION_POINTER_DOWN -> isWaiting = false
            MotionEvent.ACTION_MOVE -> {
                val distance = abs(event.y - startY)
                if (isWaiting && distance > configuration.scaledTouchSlop && distance > 2 * abs(event.x - startX)) {
                    isWaiting = false
                    isSwiping = true
                    // The view does not jump to the finger.
                    startY = event.y
                    velocity = VelocityTracker.obtain()
                    content.animate().cancel()
                }
            }
        }
        return isSwiping
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isSwiping) {
            return super.onTouchEvent(event)
        }
        velocity?.addMovement(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> moveTo(event.y - startY)
            MotionEvent.ACTION_UP -> letGo()
            MotionEvent.ACTION_CANCEL -> goTo(0f)
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            isSwiping = false
            velocity?.recycle()
            velocity = null
        }
        return true
    }

    private fun letGo() {
        val distance = content.translationY
        val speed = velocity?.run {
            computeCurrentVelocity(1000)
            yVelocity
        } ?: 0f
        val isThrown = abs(speed) > 4 * configuration.scaledMinimumFlingVelocity && sign(speed) == sign(distance)
        if (isThrown || abs(distance) > height / 8f && (speed == 0f || sign(speed) == sign(distance))) {
            goTo(sign(distance) * height)
        } else {
            goTo(0f)
        }
    }

    private fun moveTo(y: Float) {
        content.translationY = y
        listener?.onMoved((abs(y) / height).coerceIn(0f, 1f))
    }

    private fun goTo(y: Float) {
        content.animate().translationY(y).setDuration(200)
            .setUpdateListener { moveTo(content.translationY) }
            .withEndAction {
                if (y != 0f) {
                    listener?.onSwipedAway()
                }
            }
    }
}
