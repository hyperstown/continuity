package eu.toldi.infinityforlemmy.post

import android.content.Context
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.apis.LoadFailure

/**
 * The filters left out so many posts in a row that the user should decide whether to look further. The feed itself works,
 * and loading again goes on where it stopped.
 */
class FilteredOut(private val count: Int) : LoadFailure(0, null) {
    override fun describe(context: Context): String =
        context.resources.getQuantityString(R.plurals.posts_filtered_out, count, count)
}
