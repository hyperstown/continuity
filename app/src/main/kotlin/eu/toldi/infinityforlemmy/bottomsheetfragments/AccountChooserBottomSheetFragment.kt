package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.color.MaterialColors
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customviews.LandscapeExpandedRoundedBottomSheetDialogFragment
import eu.toldi.infinityforlemmy.databinding.FragmentAccountChooserBottomSheetBinding
import eu.toldi.infinityforlemmy.utils.DeviceLock
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named

/** The accounts on this device, to choose one. The activity has to be an [AccountChooserListener]. */
class AccountChooserBottomSheetFragment : LandscapeExpandedRoundedBottomSheetDialogFragment() {
    interface AccountChooserListener {
        fun onAccountSelected(account: Account)
    }

    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject @field:Named("security") lateinit var security: SharedPreferences
    private lateinit var accounts: ThingListAdapter<Account>

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val activity = requireActivity() as BaseActivity
        (activity.application as Infinity).appComponent.inject(this)
        Utils.hideKeyboard(activity)
        val binding = FragmentAccountChooserBottomSheetBinding.inflate(inflater, container, false)
        accounts = ThingListAdapter(activity, theme, MaterialColors.getColor(binding.root, R.attr.primaryTextColor), null, Accounts())
        binding.root.adapter = accounts
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = requireActivity()
        if (DeviceLock.isSet(activity) && security.getBoolean(
                SharedPreferencesUtils.REQUIRE_AUTHENTICATION_TO_GO_TO_ACCOUNT_SECTION_IN_NAVIGATION_DRAWER, false)) {
            DeviceLock.ask(activity, R.string.unlock, ::showAccounts, ::dismissAllowingStateLoss)
        } else {
            showAccounts()
        }
    }

    private fun showAccounts() {
        // The sheet can be gone by the time the lock opens.
        if (view != null) {
            database.accountDao().allAccountsLiveData.observe(viewLifecycleOwner) { accounts.show(it) }
        }
    }

    private inner class Accounts : ThingListAdapter.Content<Account>() {
        override fun getId(account: Account): Any = account.accountName

        override fun getName(account: Account): String = account.accountName

        override fun getIconUrl(account: Account): String? = account.profileImageUrl

        override fun getButtonIcon(account: Account) = 0

        override fun onOpen(account: Account?) {
            account?.let { (activity as AccountChooserListener).onAccountSelected(it) }
            dismiss()
        }
    }
}
