package eu.toldi.infinityforlemmy.navigation

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.groups.CommunityGroup
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData

/** What the main page shows from the database. It outlives a rotation, after which all tabs have to be there at once. */
class HomeViewModel(database: RedditDataRoomDatabase, owner: String) : ViewModel() {
    val account: LiveData<Account?> = database.accountDao().currentAccountLiveData
    val otherAccounts: LiveData<List<Account>> = database.accountDao().accountsExceptCurrentAccountLiveData
    val communities: LiveData<List<SubscribedSubredditData>> =
        database.subscribedSubredditDao().getAllSubscribedSubredditsWithSearchQuery(owner, "")
    val groups: LiveData<List<CommunityGroup>> = database.communityGroupDao().observeAll(owner, "")

    companion object {
        /** @param owner the full name of the account, or "-" */
        @JvmStatic
        fun of(screen: ViewModelStoreOwner, database: RedditDataRoomDatabase, owner: String): HomeViewModel =
            ViewModelProvider(screen, object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(database, owner) as T
            })[HomeViewModel::class.java]
    }
}
