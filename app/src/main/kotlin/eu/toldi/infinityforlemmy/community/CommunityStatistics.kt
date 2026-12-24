package eu.toldi.infinityforlemmy.community

import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.databinding.CommunityStatisticsBinding

object CommunityStatistics {
    @JvmStatic
    fun show(statistics: CommunityStats, views: CommunityStatisticsBinding) {
        val context = views.root.context
        views.subscriberCountTextView.text = context.getString(R.string.subscribers_number_detail, statistics.subscribers)
        views.activeUserCountTextView.text = context.getString(R.string.active_users_number_detail, statistics.activeUsers)
        views.postCountTextView.text = context.getString(R.string.post_count_detail, statistics.posts)
        views.commentCountTextView.text = context.getString(R.string.comment_count_detail, statistics.comments)
    }
}
