package eu.toldi.infinityforlemmy.blocks

import android.app.Activity
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LoadFailure
import retrofit2.Retrofit

/** Asks whether to block somebody or something, does it, and tells how it went. */
object BlockDialog {
    @JvmStatic
    fun show(activity: Activity, database: RedditDataRoomDatabase, retrofit: Retrofit, accessToken: String, block: Block) {
        val app = activity.applicationContext
        MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(if (block.kind == Block.Kind.USER) R.string.block_user else R.string.block_community)
            .setMessage(block.fullName + "\n" + activity.getString(R.string.are_you_sure))
            .setPositiveButton(R.string.yes) { _, _ ->
                Blocks.change(database, retrofit, accessToken, block, true, object : ApiCall.Listener<Boolean> {
                    override fun onSuccess(isBlocked: Boolean) =
                        Toast.makeText(app, Blocks.describe(app, block.kind, isBlocked, null), Toast.LENGTH_SHORT).show()

                    override fun onFailure(failure: LoadFailure) =
                        Toast.makeText(app, Blocks.describe(app, block.kind, true, failure), Toast.LENGTH_LONG).show()
                })
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }
}
