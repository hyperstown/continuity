package eu.toldi.infinityforlemmy.navigation

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.widget.TooltipCompat
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.graphics.Insets
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.android.material.badge.BadgeDrawable
import com.google.android.material.badge.BadgeUtils
import com.google.android.material.bottomappbar.BottomAppBar
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.navigationrail.NavigationRailView
import com.google.android.material.shape.RelativeCornerSize
import com.google.android.material.shape.ShapeAppearanceModel
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.BaseActivity.IGNORE_MARGIN
import eu.toldi.infinityforlemmy.bottomsheetfragments.FeedActionsBottomSheetFragment
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import kotlin.math.min

/**
 * The buttons of a screen with posts: the bar at the bottom, which is a rail beside the posts on wide screens, and the
 * round button. [NavigationSettings] know what each of them does, the screen does it.
 */
class FeedNavigation(
    private val activity: BaseActivity,
    /** The round button of the screen. A rail has its own. */
    screenButton: FloatingActionButton,
    private val settings: SharedPreferences,
    private val actions: NavigationSettings,
    /** What the round button does on this screen, whatever the user chose: the first on a tap, all of them as its menu. */
    private val ownActions: List<FeedAction>,
    private val theme: CustomThemeWrapper,
    private val listener: FeedActionListener
) {
    private val hasBar get() = rail != null || bar != null
    private val rail: NavigationRailView?
    private val bar: BottomAppBar?
    private val button: FloatingActionButton
    private val buttonShape: ShapeAppearanceModel
    private var isButtonWanted: Boolean? = null
    private var isLocked = false
    private var barActions = emptyList<FeedAction>()
    private var inboxCount = 0
    private var barBadge: BadgeDrawable? = null
    private var barBadgeAnchor: View? = null

    init {
        val isBarWanted = settings.getBoolean(SharedPreferencesUtils.BOTTOM_APP_BAR_KEY, false)
        val railOfLayout: NavigationRailView? = activity.findViewById(R.id.navigation_rail)
        val barOfLayout: BottomAppBar? = activity.findViewById(R.id.bottom_app_bar_bottom_app_bar)
        rail = railOfLayout.takeIf { isBarWanted }
        bar = barOfLayout.takeIf { isBarWanted && railOfLayout == null }
        railOfLayout?.visibility = if (isBarWanted) View.VISIBLE else View.GONE
        bar?.visibility = View.VISIBLE
        button = rail?.headerView as FloatingActionButton? ?: screenButton
        buttonShape = button.shapeAppearanceModel
        if (!hasBar) {
            // There is no bar to sit on.
            button.layoutParams = (button.layoutParams as CoordinatorLayout.LayoutParams).apply {
                anchorId = View.NO_ID
                gravity = Gravity.END or Gravity.BOTTOM
            }
        }
        rail?.run {
            val usualHeight = itemMinimumHeight
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitButtons(this, usualHeight) }
        }
        applyTheme()
    }

    /**
     * Lets the buttons of the rail share the height that is free. The rail does that itself, but forgets some of the space around
     * the round button and the system's bar below.
     */
    private fun fitButtons(rail: NavigationRailView, usualHeight: Int) {
        val above = if (button.isVisible) button.top + button.bottom else 0
        val free = (rail.height - rail.paddingBottom - above) / rail.menu.children.count { it.isVisible }.coerceAtLeast(1)
        val height = min(free, usualHeight)
        if (height > 0 && height != rail.itemMinimumHeight) {
            rail.post { rail.itemMinimumHeight = height }
        }
    }

    private fun applyTheme() {
        val icons = ColorStateList.valueOf(theme.bottomAppBarIconColor)
        bar?.backgroundTint = ColorStateList.valueOf(theme.bottomAppBarBackgroundColor)
        BAR_BUTTONS.forEach { id -> bar?.findViewById<ImageView>(id)?.imageTintList = icons }
        rail?.setBackgroundColor(theme.bottomAppBarBackgroundColor)
        rail?.itemIconTintList = icons
        button.backgroundTintList = ColorStateList.valueOf(theme.colorAccent)
        button.imageTintList = ColorStateList.valueOf(theme.fabIconColor)
    }

    /** Shows what the settings say now. */
    fun update(inboxCount: Int) {
        isLocked = hasBar && settings.getBoolean(SharedPreferencesUtils.LOCK_BOTTOM_APP_BAR, false)
        updateButton()
        if (hasBar) {
            barActions = actions.bar
            bar?.let(::updateBar)
            rail?.let(::updateRail)
            showInboxCount(inboxCount)
        }
        if (isLocked) {
            showAll()
        }
    }

    private fun updateButton() {
        val action = ownActions.firstOrNull() ?: actions.button
        button.setImageResource(action.icon)
        button.contentDescription = activity.getString(action.title)
        button.setOnClickListener { listener.run(action) }
        button.setOnLongClickListener {
            FeedActionsBottomSheetFragment.show(activity, ownActions.ifEmpty { actions.buttonChoices })
            true
        }
        val isCircular = settings.getBoolean(SharedPreferencesUtils.USE_CIRCULAR_FAB, false)
        button.shapeAppearanceModel = if (isCircular) buttonShape.withCornerSize(RelativeCornerSize(0.5f)) else buttonShape
        val isWanted = ownActions.isNotEmpty() || !settings.getBoolean(SharedPreferencesUtils.HIDE_FAB_IN_POST_FEED, false)
        if (isWanted != isButtonWanted) {
            isButtonWanted = isWanted
            button.visibility = if (isWanted) View.VISIBLE else View.GONE
        }
    }

    private fun updateBar(bar: BottomAppBar) {
        val used = usedBarButtons()
        // The gap for the round button in the middle is as wide as one button.
        bar.findViewById<LinearLayout>(R.id.linear_layout_bottom_app_bar).weightSum = used.size + 1f
        BAR_BUTTONS.forEach { id -> bar.findViewById<View>(id).visibility = if (id in used) View.VISIBLE else View.GONE }
        used.zip(barActions).forEach { (id, action) ->
            val view = bar.findViewById<ImageView>(id)
            val name = activity.getString(action.title)
            view.setImageResource(action.icon)
            view.contentDescription = name
            view.setOnClickListener { listener.run(action) }
            TooltipCompat.setTooltipText(view, name)
        }
    }

    /** Two buttons are on both sides of the gap, too. */
    private fun usedBarButtons() = if (barActions.size == 2) listOf(BAR_BUTTONS[1], BAR_BUTTONS[3]) else BAR_BUTTONS

    private fun updateRail(rail: NavigationRailView) {
        RAIL_BUTTONS.forEachIndexed { position, id ->
            val action = barActions.getOrNull(position)
            rail.menu.findItem(id).run {
                isVisible = action != null
                action?.let { setIcon(it.icon).setTitle(it.title) }
            }
        }
        rail.setOnItemSelectedListener { item ->
            listener.run(barActions[RAIL_BUTTONS.indexOf(item.itemId)])
            // These are buttons, not pages: none of them stays selected.
            false
        }
    }

    /** Shows how many messages are waiting, on the button that leads to the inbox. */
    fun showInboxCount(count: Int) {
        inboxCount = count
        val position = barActions.indexOf(FeedAction.INBOX)
        rail?.let { rail ->
            RAIL_BUTTONS.forEach(rail::removeBadge)
            if (position >= 0 && count > 0) {
                showCount(rail.getOrCreateBadge(RAIL_BUTTONS[position]))
            }
        }
        bar?.let { bar ->
            showInBar(if (position >= 0 && count > 0) bar.findViewById(usedBarButtons()[position]) else null)
        }
    }

    private fun showCount(badge: BadgeDrawable) {
        badge.number = inboxCount
        badge.backgroundColor = theme.colorAccent
        badge.badgeTextColor = theme.buttonTextColor
    }

    @SuppressLint("UnsafeOptInUsageError")
    private fun showInBar(anchor: View?) {
        barBadgeAnchor?.let { BadgeUtils.detachBadgeDrawable(barBadge, it) }
        barBadgeAnchor = null
        barBadge = anchor?.let { BadgeDrawable.create(activity).also(::showCount) }
        val badge = barBadge ?: return
        // Where it goes depends on the size of the button.
        anchor!!.post {
            if (badge === barBadge) {
                badge.horizontalOffset = anchor.width / 4
                BadgeUtils.attachBadgeDrawable(badge, anchor)
                barBadgeAnchor = anchor
            }
        }
    }

    /** To be called when the user moves back up the list, or when another list comes to the front. */
    fun show() {
        if (!isLocked) {
            showAll()
        }
    }

    private fun showAll() {
        bar?.performShow()
        if (rail == null && isButtonWanted == true) {
            button.show()
        }
    }

    /** To be called when the user moves down the list. A rail stays, because it does not cover the posts. */
    fun hide() {
        if (!isLocked) {
            bar?.performHide()
            if (rail == null && isButtonWanted == true) {
                button.hide()
            }
        }
    }

    /**
     * Keeps the buttons and [content], the view with the posts, clear of the system's bars and the cutout.
     *
     * @return what the other views have to leave free: a rail besides those
     */
    fun applyInsets(insets: Insets, content: View): Insets {
        var free = insets
        if (rail != null) {
            rail.fitsSystemWindows = false
            rail.setPadding(0, 0, 0, insets.bottom)
            BaseActivity.setMargins(rail, insets.left, insets.top, IGNORE_MARGIN, IGNORE_MARGIN)
            free = Insets.of(insets.left + rail.layoutParams.width, insets.top, insets.right, insets.bottom)
        } else if (bar != null) {
            BaseActivity.setMargins(button, IGNORE_MARGIN, IGNORE_MARGIN, IGNORE_MARGIN, insets.bottom)
            bar.findViewById<View>(R.id.linear_layout_bottom_app_bar).run {
                setPadding(paddingLeft, paddingTop, paddingRight, insets.bottom)
            }
        } else {
            val margin = Utils.convertDpToPixel(16f, activity).toInt()
            BaseActivity.setMargins(button, IGNORE_MARGIN, IGNORE_MARGIN, margin + insets.right, margin + insets.bottom)
        }
        content.setPadding(free.left, 0, free.right, 0)
        return free
    }

    private companion object {
        val BAR_BUTTONS = listOf(R.id.option_1_bottom_app_bar, R.id.option_2_bottom_app_bar,
            R.id.option_3_bottom_app_bar, R.id.option_4_bottom_app_bar)
        val RAIL_BUTTONS = listOf(R.id.navigation_rail_option_1, R.id.navigation_rail_option_2,
            R.id.navigation_rail_option_3, R.id.navigation_rail_option_4)
    }
}
