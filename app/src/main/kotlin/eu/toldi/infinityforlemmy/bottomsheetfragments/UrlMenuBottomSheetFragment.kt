package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.content.Intent
import android.net.Uri
import androidx.core.os.bundleOf
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.utils.LemmyLink
import javax.inject.Inject
import javax.inject.Named

/** What can be done with a link in a text. */
class UrlMenuBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val LINK = "link"

        @JvmStatic
        fun show(activity: BaseActivity, link: String) {
            val sheet = UrlMenuBottomSheetFragment()
            sheet.arguments = bundleOf(LINK to link)
            sheet.show(activity.supportFragmentManager, null)
        }
    }

    @Inject
    @field:Named("no_oauth")
    lateinit var retrofit: RetrofitHolder

    override fun addOptions() {
        val activity = requireActivity() as BaseActivity
        (activity.application as Infinity).appComponent.inject(this)
        val link = requireArguments().getString(LINK)!!
        // A link such as /c/linux@lemmy.ml needs its instance once it leaves the app.
        val address = LemmyLink.readAddress(link, retrofit.baseURL)?.toString() ?: link
        addHeading(address)
        addOption(R.drawable.ic_open_link_24dp, R.string.open_link) {
            activity.startActivity(Intent(activity, LinkResolverActivity::class.java).setData(Uri.parse(address)))
        }
        addOption(R.drawable.ic_copy_24dp, R.string.copy_link) { activity.copyText(address) }
        addOption(R.drawable.ic_share_24dp, R.string.share_link) { activity.shareText(address) }
    }
}
