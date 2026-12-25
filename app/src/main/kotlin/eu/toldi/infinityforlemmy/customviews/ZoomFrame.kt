package eu.toldi.infinityforlemmy.customviews

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import kotlin.math.abs

/** Enlarges the view in its middle when the user spreads two fingers on it or taps it twice. They can move it around then. */
class ZoomFrame(context: Context, attributes: AttributeSet?) : FrameLayout(context, attributes) {
    private companion object {
        const val DOUBLE_TAP_ZOOM = 2.5f
        const val MAX_ZOOM = 8f
    }

    var onTap: () -> Unit = {}
    val isZoomed get() = zoom > 1f

    private val content: View get() = getChildAt(0)
    private var zoom = 1f
    /** Whether the finger moves the content, and not what is around the frame. */
    private var isMoving = false
    private var animator: ValueAnimator? = null

    private val scaling = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoomTo(zoom * detector.scaleFactor, detector.focusX, detector.focusY)
            return true
        }
    }).apply { isQuickScaleEnabled = false }

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(event: MotionEvent) = true

        override fun onSingleTapConfirmed(event: MotionEvent): Boolean {
            onTap()
            return true
        }

        override fun onDoubleTap(event: MotionEvent): Boolean {
            animator = ValueAnimator.ofFloat(zoom, if (isZoomed) 1f else DOUBLE_TAP_ZOOM).apply {
                addUpdateListener { zoomTo(it.animatedValue as Float, event.x, event.y) }
                start()
            }
            return true
        }

        override fun onScroll(start: MotionEvent?, event: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (!isZoomed) {
                return false
            }
            val before = content.translationX
            moveTo(before - distanceX, content.translationY - distanceY)
            if (!isMoving && event.pointerCount == 1 && abs(distanceX) > abs(distanceY) && content.translationX == before) {
                // Nothing is left to see on this side, so the finger may turn the page.
                parent.requestDisallowInterceptTouchEvent(false)
            } else {
                isMoving = true
            }
            return true
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animator?.cancel()
                isMoving = false
                parent.requestDisallowInterceptTouchEvent(isZoomed)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                isMoving = true
                parent.requestDisallowInterceptTouchEvent(true)
            }
        }
        scaling.onTouchEvent(event)
        gestures.onTouchEvent(event)
        return true
    }

    /** What is at this place stays there. */
    private fun zoomTo(zoom: Float, x: Float, y: Float) {
        val old = this.zoom
        this.zoom = zoom.coerceIn(1f, MAX_ZOOM)
        val change = this.zoom / old
        val fromMiddleX = x - width / 2f
        val fromMiddleY = y - height / 2f
        content.scaleX = this.zoom
        content.scaleY = this.zoom
        moveTo(fromMiddleX - (fromMiddleX - content.translationX) * change, fromMiddleY - (fromMiddleY - content.translationY) * change)
    }

    /** No more than what is there comes into view. */
    private fun moveTo(x: Float, y: Float) {
        val roomX = ((content.width * zoom - width) / 2).coerceAtLeast(0f)
        val roomY = ((content.height * zoom - height) / 2).coerceAtLeast(0f)
        content.translationX = x.coerceIn(-roomX, roomX)
        content.translationY = y.coerceIn(-roomY, roomY)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }
}
