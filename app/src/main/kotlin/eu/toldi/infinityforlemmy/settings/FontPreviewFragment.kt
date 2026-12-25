package eu.toldi.infinityforlemmy.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.SettingsActivity
import eu.toldi.infinityforlemmy.databinding.FragmentFontPreviewBinding

/** What the fonts that come with the app look like. */
class FontPreviewFragment : Fragment() {
    /** In the order in which the settings offer them. The first one is Android's own. */
    private val fonts = listOf(null, R.font.balsamiq_sans, R.font.balsamiq_sans_bold_version, R.font.noto_sans, R.font.noto_sans_bold_version,
        R.font.harmonia_sans, R.font.harmonia_sans_bold, R.font.roboto_condensed, R.font.roboto_condensed_bold_version, R.font.inter,
        R.font.inter_bold, R.font.manrope, R.font.manrope_bold, R.font.sriracha_regular, R.font.atkinson_hyperlegible,
        R.font.atkinson_hyperlegible_bold_version)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val activity = requireActivity() as SettingsActivity
        val binding = FragmentFontPreviewBinding.inflate(inflater, container, false)
        binding.root.setBackgroundColor(activity.customThemeWrapper.backgroundColor)
        activity.keepClearOfBars(binding.root)
        val names = resources.getStringArray(R.array.settings_font_family)
        fonts.forEachIndexed { number, font ->
            val row = inflater.inflate(R.layout.item_font_preview, binding.fonts, false) as TextView
            row.text = names[number]
            row.setTextColor(activity.customThemeWrapper.primaryTextColor)
            font?.let { row.typeface = ResourcesCompat.getFont(activity, it) }
            binding.fonts.addView(row)
        }
        return binding.root
    }
}
