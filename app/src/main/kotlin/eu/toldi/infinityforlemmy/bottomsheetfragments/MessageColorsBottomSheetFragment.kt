package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.fragment.app.FragmentManager
import com.nex3z.flowlayout.FlowLayout
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.customviews.ColorPickerDialog
import eu.toldi.infinityforlemmy.customviews.ColorSwatch
import eu.toldi.infinityforlemmy.customviews.LandscapeExpandedRoundedBottomSheetDialogFragment
import eu.toldi.infinityforlemmy.databinding.FragmentMessageColorsBottomSheetBinding
import eu.toldi.infinityforlemmy.inbox.MessageColor
import eu.toldi.infinityforlemmy.inbox.MessageSide
import javax.inject.Inject
import javax.inject.Named

/** Lets the user choose the colours of messages in conversations. */
class MessageColorsBottomSheetFragment : LandscapeExpandedRoundedBottomSheetDialogFragment() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences

    companion object {
        /** The screen below gets this result whenever a colour has changed. */
        const val CHANGED = "message_colors_changed"

        fun show(fragments: FragmentManager) = MessageColorsBottomSheetFragment().show(fragments, null)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        (requireActivity().application as Infinity).appComponent.inject(this)
        val binding = FragmentMessageColorsBottomSheetBinding.inflate(inflater, container, false)
        Choices(MessageSide.OWN, binding.ownMessage, binding.ownColors).show()
        Choices(MessageSide.OTHER, binding.otherMessage, binding.otherColors).show()
        return binding.root
    }

    /** The colours for the messages of one side, which the user sees on the [sample] at once. */
    private inner class Choices(private val side: MessageSide, private val sample: TextView, list: FlowLayout) {
        private val activity = requireActivity() as BaseActivity
        private val theme = activity.customThemeWrapper
        private val edge = ColorUtils.setAlphaComponent(theme.primaryTextColor, 0x60)
        private val themeSwatch = ColorSwatch(list.context, getString(R.string.color_of_theme), edge) { choose(null) }
        private val offered = MessageColor.OFFERED.map { (name, color) ->
            color to ColorSwatch(list.context, getString(name), edge) { choose(color) }
        }
        private val otherSwatch = ColorSwatch(list.context, getString(R.string.color_other), edge, ::askForOther)

        init {
            activity.contentTypeface?.let(sample::setTypeface)
            ViewCompat.setAccessibilityHeading(sample, true)
            list.isRtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            (listOf(themeSwatch) + offered.map { it.second } + otherSwatch).forEach(list::addView)
        }

        fun show() {
            val choice = side.getChoice(settings)
            val shown = side.getColor(settings, theme)
            sample.backgroundTintList = ColorStateList.valueOf(shown.background)
            sample.setTextColor(shown.text)

            val color = side.getColorOf(theme)
            themeSwatch.show(color.background, color.text, choice == null, R.drawable.ic_outline_color_lens_24dp)
            offered.forEach { (color, swatch) -> swatch.show(color, MessageColor.on(color, color).text, choice == color) }
            val isOther = choice != null && offered.none { it.first == choice }
            if (isOther) {
                otherSwatch.show(shown.background, shown.text, true)
            } else {
                otherSwatch.show(0, theme.primaryTextColor, false, R.drawable.ic_edit_24dp)
            }
        }

        private fun askForOther() {
            show() // Only a colour is a choice.
            ColorPickerDialog.show(activity, side.title, side.getColor(settings, theme).background, ::choose)
        }

        private fun choose(color: Int?) {
            side.choose(settings, color)
            show()
            parentFragmentManager.setFragmentResult(CHANGED, Bundle.EMPTY)
        }
    }
}
