package eu.toldi.infinityforlemmy.fragments

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.LiveData
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed
import eu.toldi.infinityforlemmy.databinding.FragmentSidebarBinding
import eu.toldi.infinityforlemmy.markdown.MarkdownBlocks
import eu.toldi.infinityforlemmy.site.LanguageNames
import eu.toldi.infinityforlemmy.subreddit.SubredditData
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named

/** What a community says about itself: its languages, moderators, description and, unless they are in the header, its numbers. */
class SidebarFragment : Fragment(), ListPage {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject @field:Named("no_oauth") lateinit var clients: RetrofitHolder

    private var binding: FragmentSidebarBinding? = null
    private var languageNames: LiveData<Map<Int, String>>? = null

    private companion object {
        const val FEW_LINES = 3
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val activity = requireActivity() as ViewSubredditDetailActivity
        (activity.application as Infinity).appComponent.inject(this)
        val views = FragmentSidebarBinding.inflate(inflater, container, false)
        binding = views

        views.root.setProgressBackgroundColorSchemeColor(theme.circularProgressBarBackground)
        views.root.setColorSchemeColors(theme.colorAccent)
        listOf(views.languagesCard, views.moderatorsCard, views.descriptionCard, views.statisticsCard).forEach {
            it.setCardBackgroundColor(theme.cardViewBackgroundColor)
        }
        listOf(views.languagesTitle, views.moderatorsTitle, views.languages).forEach {
            it.setTextColor(theme.primaryTextColor)
            it.typeface = activity.contentTypeface
        }
        makeFoldable(views.languagesCard, views.languages)

        views.scrollView.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, y, _, oldY ->
            if (y > oldY) activity.contentScrollDown() else activity.contentScrollUp()
        })
        val spaceBelow = views.scrollView.paddingBottom
        if (activity.isImmersiveInterfaceRespectForcedEdgeToEdge) {
            ViewCompat.setOnApplyWindowInsetsListener(views.root) { _, insets ->
                val bottom = Utils.getInsets(insets, false, activity.isForcedImmersiveInterface).bottom
                views.scrollView.setPadding(0, 0, 0, spaceBelow + bottom)
                WindowInsetsCompat.CONSUMED
            }
        }

        val moderators = ThingListAdapter.people(activity, theme, theme.moderator)
        views.moderators.layoutManager = LinearLayoutManagerBugFixed(activity)
        views.moderators.adapter = moderators
        val description = MarkdownBlocks(activity, views.description, settings)

        val community = activity.communityViewModel
        community.data.observe(viewLifecycleOwner) { shown ->
            showLanguages(views, shown)
            moderators.show(shown.moderators)
            views.moderatorsCard.visibility = if (shown.moderators.isEmpty()) View.GONE else View.VISIBLE
            description.show(shown.sidebarDescription.orEmpty())
            views.descriptionCard.visibility = if (shown.sidebarDescription.isNullOrEmpty()) View.GONE else View.VISIBLE
            shown.communityStats?.let { statistics ->
                views.statistics.show(statistics, theme, activity.typeface)
                val isInHeader = settings.getBoolean(SharedPreferencesUtils.SHOW_STATISTICS, true)
                views.statisticsCard.visibility = if (isInHeader) View.GONE else View.VISIBLE
            }
        }
        community.isLoading().observe(viewLifecycleOwner) { views.root.isRefreshing = it }
        views.root.setOnRefreshListener { community.refresh() }
        return views.root
    }

    /** There can be more than a hundred languages. A tap shows all of them, and only as many as fit into a few lines again. */
    private fun makeFoldable(card: View, text: TextView) {
        card.setOnClickListener { text.maxLines = if (text.maxLines == FEW_LINES) Int.MAX_VALUE else FEW_LINES }
        text.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val isCut = text.layout?.let { it.getEllipsisCount(it.lineCount - 1) > 0 } ?: false
            card.isClickable = isCut || text.maxLines > FEW_LINES
        }
    }

    private fun showLanguages(views: FragmentSidebarBinding, community: SubredditData) {
        val languages = community.languages
        languageNames?.removeObservers(viewLifecycleOwner)
        if (community.subscription == null) {
            return // The copy on this device does not know them.
        }
        if (languages.isEmpty()) {
            views.languages.setText(R.string.all_languages)
            views.languagesCard.isVisible = true
            return
        }
        languageNames = LanguageNames.of(clients.retrofit).also {
            it.observe(viewLifecycleOwner) { names ->
                views.languages.text = LanguageNames.list(languages, names).ifEmpty {
                    resources.getQuantityString(R.plurals.account_settings_language_count, languages.size, languages.size)
                }
                views.languagesCard.isVisible = true
            }
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    override fun refresh() = (requireActivity() as ViewSubredditDetailActivity).communityViewModel.refresh()

    override fun goBackToTop() {
        binding?.scrollView?.smoothScrollTo(0, 0)
    }
}
