package eu.toldi.infinityforlemmy.filter

import android.app.Activity
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.FiltersActivity
import eu.toldi.infinityforlemmy.post.Post
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Asks what of a post a filter should look at from now on, and then which filter. */
object AddToFilterDialog {
    @JvmStatic
    fun show(activity: Activity, post: Post) {
        val choices = mutableListOf<Pair<String, (PostFilter) -> Unit>>()
        fun offer(text: Int, value: String, add: (PostFilter) -> Unit) {
            choices.add("${activity.getString(text)} ($value)" to add)
        }
        offer(R.string.exclude_community, post.subredditNamePrefixed) { it.excludedCommunities = post.subredditNamePrefixed }
        offer(R.string.exclude_user, post.authorNamePrefixed) { it.excludedPeople = post.authorNamePrefixed }
        post.url?.toHttpUrlOrNull()?.host?.let { website ->
            offer(R.string.exclude_domain, website) { it.excludedWebsites = website }
            offer(R.string.contain_domain, website) { it.requiredWebsites = website }
        }
        val isChosen = BooleanArray(choices.size)
        val dialog = MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.action_add_to_post_filter)
            .setMultiChoiceItems(choices.map { it.first }.toTypedArray(), isChosen) { dialog, position, isChecked ->
                isChosen[position] = isChecked
                allowConfirmation(dialog as AlertDialog, true in isChosen)
            }
            .setPositiveButton(R.string.ok) { _, _ ->
                val additions = PostFilter()
                choices.filterIndexed { position, _ -> isChosen[position] }.forEach { (_, add) -> add(additions) }
                activity.startActivity(FiltersActivity.add(activity, additions))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
        allowConfirmation(dialog, false)
    }

    private fun allowConfirmation(dialog: AlertDialog, isAllowed: Boolean) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = isAllowed
    }
}
