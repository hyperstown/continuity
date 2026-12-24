package eu.toldi.infinityforlemmy.fragments

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.paging.LoadState
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.databinding.FragmentMorePostsBinding
import eu.toldi.infinityforlemmy.post.FilteredOut
import eu.toldi.infinityforlemmy.post.PostPagerViewModel

/** The page after the last post: the next ones are on their way, or it says why there are none. */
class MorePostsFragment : Fragment(R.layout.fragment_more_posts) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val activity = requireActivity() as BaseActivity
        val theme = activity.customThemeWrapper
        val views = FragmentMorePostsBinding.bind(view)
        val pager = ViewModelProvider(activity)[PostPagerViewModel::class.java]
        views.message.setTextColor(theme.primaryTextColor)
        views.retry.setBackgroundColor(theme.colorPrimaryLightTheme)
        views.retry.setTextColor(theme.buttonTextColor)
        views.retry.setOnClickListener { pager.loadMore() }
        activity.typeface?.let {
            views.message.typeface = it
            views.retry.typeface = it
        }
        pager.state.observe(viewLifecycleOwner) { state ->
            val failure = (state as? LoadState.Error)?.error as LoadFailure?
            val isAtEnd = state.endOfPaginationReached
            views.progress.visibility = if (failure == null && !isAtEnd) View.VISIBLE else View.GONE
            views.message.text = when {
                failure != null -> failure.describe(activity)
                isAtEnd -> getString(R.string.no_more_posts)
                else -> getString(R.string.loading)
            }
            views.retry.visibility = if (failure == null) View.GONE else View.VISIBLE
            views.retry.setText(if (failure is FilteredOut) R.string.load_posts_after_filtered else R.string.retry)
        }
    }
}
