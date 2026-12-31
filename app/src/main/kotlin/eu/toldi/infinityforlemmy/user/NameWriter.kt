package eu.toldi.infinityforlemmy.user

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.utils.Utils
import java.time.LocalDate

/** What sets somebody apart. The first one that applies gives the name its colour. */
enum class Role(@DrawableRes val icon: Int, @StringRes val title: Int) {
    POST_AUTHOR(R.drawable.ic_mic_14dp, R.string.theme_item_submitter_color),
    ADMIN(R.drawable.ic_verified_user_14dp, R.string.badge_admin),
    MODERATOR(R.drawable.ic_verified_user_14dp, R.string.theme_item_moderator_color),
    SELF(R.drawable.ic_current_user_14dp, R.string.theme_item_current_user_color);

    fun colorIn(theme: CustomThemeWrapper): Int = when (this) {
        POST_AUTHOR -> theme.submitter
        ADMIN -> theme.admin
        MODERATOR -> theme.moderator
        SELF -> theme.currentUser
    }
}

/** Writes the names of people and communities into rows, the way the settings want them. */
class NameWriter(private val activity: BaseActivity, private val settings: NameSettings) {
    private val theme = activity.customThemeWrapper
    private val longest = 170 * activity.resources.displayMetrics.density

    /** @param isMarked whether to show that the user follows the community */
    fun writeCommunity(view: TextView, displayName: String, fullName: String, isMarked: Boolean = false) {
        view.setTextColor(theme.subreddit)
        val name = describe(view, NameKind.COMMUNITY, displayName, fullName)
        view.text = if (isMarked) TextUtils.concat(name, HEART) else name
        view.contentDescription = if (isMarked) TextUtils.concat(name, ", ", activity.getString(R.string.subscribed)) else null
    }

    /** Also writes what sets the person apart. */
    fun writeAuthor(view: TextView, author: BasicUserInfo, roles: List<Role>, isBanned: Boolean) {
        val fullName = author.qualifiedName
        val text = SpannableStringBuilder(
            UserTags.display(activity, describe(view, NameKind.PERSON, author.displayName, fullName), fullName))
        val age = AccountAge.describe(author.joined, settings.marksNewAccounts, LocalDate.now())
        if (age.isNotEmpty()) {
            text.append(' ').append(age)
        }
        if (isBanned) {
            text.append(" · ").append(activity.getString(R.string.badge_banned))
        }
        view.setTextColor(roles.firstOrNull()?.colorIn(theme) ?: theme.username)
        view.text = text
        val pictures = roles.mapNotNull { Utils.getTintedDrawable(activity, it.icon, it.colorIn(theme)) }.toMutableList()
        val titles = roles.map { activity.getString(it.title) }.toMutableList()
        if (author.isBot) {
            Utils.getTintedDrawable(activity, R.drawable.ic_bot_14dp, theme.secondaryTextColor)?.let(pictures::add)
            titles += activity.getString(R.string.badge_bot)
        }
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(if (pictures.isEmpty()) null else Badges(pictures), null, null, null)
        // The badges say nothing to those who cannot see them.
        view.contentDescription = if (titles.isEmpty()) null else (listOf<CharSequence>(text) + titles).joinToString()
    }

    /** The name, shortened so that the instance stays readable, and the instance. */
    private fun describe(view: TextView, kind: NameKind, displayName: String, fullName: String): CharSequence {
        val (name, instance) = settings.write(kind, displayName, fullName)
        if (instance == null) {
            return name
        }
        val text = SpannableStringBuilder(TextUtils.ellipsize(name, view.paint, longest, TextUtils.TruncateAt.END))
        val start = text.length
        text.append("@").append(instance)
        if (!settings.colorsInstances) {
            text.setSpan(ForegroundColorSpan(theme.secondaryTextColor), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
    }

    private companion object {
        /** Not the colourful one. */
        const val HEART = " \u2665\uFE0E"
    }

    /** Small pictures side by side. */
    private class Badges(private val pictures: List<Drawable>) : Drawable() {
        override fun onBoundsChange(bounds: Rect) {
            var start = bounds.left
            for (picture in pictures) {
                picture.setBounds(start, bounds.top, start + picture.intrinsicWidth, bounds.bottom)
                start += picture.intrinsicWidth
            }
        }

        override fun draw(canvas: Canvas) = pictures.forEach { it.draw(canvas) }

        override fun getIntrinsicWidth() = pictures.sumOf { it.intrinsicWidth }

        override fun getIntrinsicHeight() = pictures.maxOf { it.intrinsicHeight }

        override fun setAlpha(alpha: Int) = pictures.forEach { it.alpha = alpha }

        override fun setColorFilter(filter: ColorFilter?) = pictures.forEach { it.colorFilter = filter }

        @Deprecated("Android does not ask for it any more")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
