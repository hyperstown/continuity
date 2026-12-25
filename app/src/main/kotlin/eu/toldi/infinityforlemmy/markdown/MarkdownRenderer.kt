package eu.toldi.infinityforlemmy.markdown

import android.content.Intent
import android.net.Uri
import android.text.Spanned
import android.text.util.Linkify
import android.view.View
import android.widget.TextView
import androidx.annotation.ColorInt
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.MarkwonPlugin
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import io.noties.markwon.linkify.LinkifyPlugin
import io.noties.markwon.movement.MovementMethodPlugin

/** Builds what shows Lemmy's Markdown. A tap on a link opens it, and a long press offers what else can be done with it. */
internal object MarkdownRenderer {
    /** The colors and the font of a text, and what its links open. */
    open class Look(
        val activity: BaseActivity,
        @ColorInt val color: Int,
        @ColorInt private val linkColor: Int = activity.customThemeWrapper.linkColor,
    ) : AbstractMarkwonPlugin() {
        /** Whether what the links in the view lead to may be NSFW. */
        protected open fun isNsfw(view: View) = false

        override fun beforeSetText(view: TextView, text: Spanned) {
            activity.contentTypeface?.let(view::setTypeface)
            view.setTextColor(color)
        }

        override fun configureTheme(builder: MarkwonTheme.Builder) {
            builder.linkColor(linkColor)
        }

        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            builder.linkResolver { view, address ->
                activity.startActivity(Intent(activity, LinkResolverActivity::class.java).setData(Uri.parse(address))
                    .putExtra(LinkResolverActivity.EXTRA_IS_NSFW, isNsfw(view)))
            }
        }
    }

    /**
     * @param tables shows tables: as a part of the text, or in views of their own
     * @param showsPicturesAsLinks whether pictures are only loaded once the user opens them
     * @param maxPictureHeight in pixels, 0 if pictures may be as high as they need
     */
    fun build(look: Look, glide: RequestManager, tables: MarkwonPlugin, showsPicturesAsLinks: Boolean, maxPictureHeight: Int): Markwon {
        val activity = look.activity
        val touch = SpoilerAwareMovementMethod().setOnLinkLongClickListener { _, address ->
            UrlMenuBottomSheetFragment.show(activity, address)
            true
        }
        // Lemmy shows HTML as it was typed, so there is no plugin for that.
        val builder = Markwon.builder(activity)
            .usePlugin(look)
            .usePlugin(CodeColors(look.color))
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(tables)
            .usePlugin(MovementMethodPlugin.create(touch))
            .usePlugin(LinkifyPlugin.create(Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES))
        if (showsPicturesAsLinks) {
            builder.usePlugin(PictureLinksPlugin(activity))
        } else {
            builder.usePlugin(GlideImagesPlugin.create(PictureLoader(activity, glide, maxPictureHeight)))
                .usePlugin(PicturesPlugin(activity, maxPictureHeight))
        }
        // This has to be the last one.
        val lemmy = LemmyMarkdownPlugin(activity.getString(R.string.spoiler))
        return builder.usePlugin(lemmy).build().also(lemmy::attach)
    }
}
