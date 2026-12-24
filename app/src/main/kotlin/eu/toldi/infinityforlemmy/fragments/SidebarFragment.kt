package eu.toldi.infinityforlemmy.fragments

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.text.Spanned
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter
import eu.toldi.infinityforlemmy.bottomsheetfragments.CopyTextBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.community.CommunityStatistics
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed
import eu.toldi.infinityforlemmy.databinding.FragmentSidebarBinding
import eu.toldi.infinityforlemmy.markdown.MarkdownUtils
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.core.MarkwonTheme
import javax.inject.Inject
import javax.inject.Named

/** What a community says about itself: its moderators, its description and, unless they are in the header, its numbers. */
class SidebarFragment : Fragment(), ListPage {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private var binding: FragmentSidebarBinding? = null
    private var description = ""

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val activity = requireActivity() as ViewSubredditDetailActivity
        (activity.application as Infinity).appComponent.inject(this)
        val views = FragmentSidebarBinding.inflate(inflater, container, false)
        binding = views

        views.root.setProgressBackgroundColorSchemeColor(theme.circularProgressBarBackground)
        views.root.setColorSchemeColors(theme.colorAccent)
        listOf(views.moderatorsCard, views.descriptionCard, views.statisticsCard).forEach {
            it.setCardBackgroundColor(theme.cardViewBackgroundColor)
        }
        views.moderatorsTitle.setTextColor(theme.primaryTextColor)
        views.moderatorsTitle.typeface = activity.contentTypeface
        activity.applyStatisticsTheme(views.statistics.root)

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
        val markwon = MarkdownUtils.createTablesAdapterMarkwon(activity, DescriptionPlugin(activity),
            Glide.with(activity.application), { _, url ->
                UrlMenuBottomSheetFragment.newInstance(url).show(childFragmentManager, null)
                true
            }, settings.getBoolean(SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW, false))
        val paragraphs = MarkdownUtils.createTablesAdapter()
        views.description.layoutManager = LinearLayoutManagerBugFixed(activity)
        views.description.adapter = paragraphs

        val community = activity.communityViewModel
        community.data.observe(viewLifecycleOwner) { shown ->
            moderators.show(shown.moderators)
            views.moderatorsCard.visibility = if (shown.moderators.isEmpty()) View.GONE else View.VISIBLE
            description = shown.sidebarDescription.orEmpty()
            paragraphs.setMarkdown(markwon, description)
            paragraphs.notifyDataSetChanged()
            views.descriptionCard.visibility = if (description.isEmpty()) View.GONE else View.VISIBLE
            shown.communityStats?.let { statistics ->
                CommunityStatistics.show(statistics, views.statistics)
                val isInHeader = settings.getBoolean(SharedPreferencesUtils.SHOW_STATISTICS, true)
                views.statisticsCard.visibility = if (isInHeader) View.GONE else View.VISIBLE
            }
        }
        community.isLoading().observe(viewLifecycleOwner) { views.root.isRefreshing = it }
        views.root.setOnRefreshListener { community.refresh() }
        return views.root
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    override fun refresh() = (requireActivity() as ViewSubredditDetailActivity).communityViewModel.refresh()

    override fun goBackToTop() {
        binding?.scrollView?.smoothScrollTo(0, 0)
    }

    private inner class DescriptionPlugin(private val activity: ViewSubredditDetailActivity) : AbstractMarkwonPlugin() {
        override fun beforeSetText(textView: TextView, markdown: Spanned) {
            activity.contentTypeface?.let { textView.typeface = it }
            textView.setTextColor(theme.primaryTextColor)
            textView.setOnLongClickListener {
                if (!textView.hasSelection()) {
                    CopyTextBottomSheetFragment.show(childFragmentManager, null, description)
                }
                true
            }
        }

        override fun configureTheme(builder: MarkwonTheme.Builder) {
            builder.linkColor(theme.linkColor)
        }

        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            builder.linkResolver { _, link ->
                startActivity(Intent(activity, LinkResolverActivity::class.java).setData(Uri.parse(link)))
            }
        }
    }
}
