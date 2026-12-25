package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.appbar.AppBarLayout

/**
 * The behavior of whatever is below a toolbar. Material's own hides the toolbar when something there asks to be visible and
 * is not entirely. On Android 17 everything asks when it gets the focus, also a whole list, which is as high as the screen;
 * the toolbar stays for that.
 */
class BelowToolbarBehavior(context: Context, attributes: AttributeSet?) : AppBarLayout.ScrollingViewBehavior(context, attributes) {
    override fun onRequestChildRectangleOnScreen(parent: CoordinatorLayout, child: View, rectangle: Rect, immediate: Boolean) =
        rectangle.height() < child.height && super.onRequestChildRectangleOnScreen(parent, child, rectangle, immediate)
}
