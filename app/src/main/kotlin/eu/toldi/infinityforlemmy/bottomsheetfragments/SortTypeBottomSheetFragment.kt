package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.SortType.Type
import eu.toldi.infinityforlemmy.SortTypeSelectionCallback

/** Asks how to sort a list, and tells the fragment that asked. */
class SortTypeBottomSheetFragment : OptionsBottomSheetFragment() {

    /** The lists that can be sorted, each with what is possible for it. */
    enum class Choice(internal vararg val types: Type) {
        /** What one instance puts in order: posts, and all results of a search. */
        FEED(Type.ACTIVE, Type.HOT, Type.SCALED, Type.NEW, Type.OLD, Type.CONTROVERSIAL, Type.MOST_COMMENTS, Type.NEW_COMMENTS, Type.TOP),
        /** Posts of several communities, which this app puts in order. */
        MIXED_FEED(Type.ACTIVE, Type.HOT, Type.NEW, Type.OLD, Type.CONTROVERSIAL, Type.MOST_COMMENTS, Type.NEW_COMMENTS, Type.TOP),
        /** Posts and comments of a person. */
        PERSON(Type.HOT, Type.NEW, Type.OLD, Type.CONTROVERSIAL, Type.TOP),
        /** Comments on a post. Lemmy knows no top comments of a period. */
        COMMENTS(Type.HOT, Type.TOP, Type.NEW, Type.CONTROVERSIAL, Type.OLD)
    }

    private var showsPeriods = false

    companion object {
        private const val CHOICE = "choice"
        private const val CURRENT = "current"
        private const val PERIODS_STATE = "periods"

        /** @param fragment gets the answer, so it has to be a [SortTypeSelectionCallback] */
        @JvmStatic
        fun show(fragment: Fragment, choice: Choice, current: Type) {
            SortTypeBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putString(CHOICE, choice.name)
                    putString(CURRENT, current.name)
                }
            }.show(fragment.childFragmentManager, null)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        showsPeriods = savedInstanceState?.getBoolean(PERIODS_STATE) ?: false
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun addOptions() {
        val choice = Choice.valueOf(requireArguments().getString(CHOICE)!!)
        val current = Type.valueOf(requireArguments().getString(CURRENT)!!)
        for (type in if (showsPeriods) Type.values().filter(Type::isTopOfPeriod) else choice.types.toList()) {
            if (type == Type.TOP && choice != Choice.COMMENTS) {
                addOption(icon(type), type.title, current.isTopOfPeriod, closes = false) {
                    showsPeriods = true
                    changeOptions()
                }
            } else {
                addOption(icon(type), type.title, type == current) {
                    (requireParentFragment() as SortTypeSelectionCallback).sortTypeSelected(SortType(type))
                }
            }
        }
    }

    private fun icon(type: Type) = when (type) {
        Type.ACTIVE -> R.drawable.ic_best_24
        Type.HOT -> R.drawable.ic_hot_24
        Type.SCALED -> R.drawable.baseline_scale_24
        Type.NEW -> R.drawable.ic_new_24
        Type.OLD -> R.drawable.ic_old
        Type.CONTROVERSIAL -> R.drawable.ic_controversial_24
        Type.MOST_COMMENTS -> R.drawable.ic_comment_black_24
        Type.NEW_COMMENTS -> R.drawable.ic_new_comments_24
        Type.TOP -> R.drawable.ic_top_24
        else -> R.drawable.ic_outline_access_time_24dp
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(PERIODS_STATE, showsPeriods)
    }
}
