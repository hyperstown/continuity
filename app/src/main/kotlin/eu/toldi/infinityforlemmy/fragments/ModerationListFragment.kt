package eu.toldi.infinityforlemmy.fragments

import android.content.SharedPreferences
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.AppComponent
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.activities.ModerationActivity
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity
import eu.toldi.infinityforlemmy.adapters.ModerationAdapter
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.ChangeReport
import eu.toldi.infinityforlemmy.apis.ListingViewModel
import eu.toldi.infinityforlemmy.inbox.InboxCount
import eu.toldi.infinityforlemmy.moderation.Application
import eu.toldi.infinityforlemmy.moderation.BannedPerson
import eu.toldi.infinityforlemmy.moderation.Decision
import eu.toldi.infinityforlemmy.moderation.DecisionDialog
import eu.toldi.infinityforlemmy.moderation.LogEntry
import eu.toldi.infinityforlemmy.moderation.LogPages
import eu.toldi.infinityforlemmy.moderation.ModeratedContent
import eu.toldi.infinityforlemmy.moderation.ModerationAPI
import eu.toldi.infinityforlemmy.moderation.ModerationEntry
import eu.toldi.infinityforlemmy.moderation.ModerationFilter
import eu.toldi.infinityforlemmy.moderation.ModerationList
import eu.toldi.infinityforlemmy.moderation.PersonRequests
import eu.toldi.infinityforlemmy.moderation.Report
import eu.toldi.infinityforlemmy.moderation.Vote
import javax.inject.Inject
import javax.inject.Named
import retrofit2.Call

/** One of the lists for moderators. What the user has decided on stays in it until it is loaded again. */
class ModerationListFragment : ListingFragment<ModerationEntry>(), ModerationAdapter.Listener {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var inboxCount: InboxCount

    private lateinit var rows: ModerationAdapter
    private val list by lazy { ModerationList.valueOf(requireArguments().getString(LIST)!!) }

    companion object {
        private const val LIST = "list"
        private const val PAGE_SIZE = 25

        /** @param subject the extras of the [ModerationActivity], which say what its lists are about */
        fun newInstance(list: ModerationList, subject: Bundle) = ModerationListFragment().apply {
            arguments = Bundle(subject).apply { putString(LIST, list.name) }
        }
    }

    override fun inject(component: AppComponent) = component.inject(this)

    override fun getEmptyText() = list.emptyText

    override fun getFailureText() = R.string.moderation_retry

    override fun hasLines() = true

    override fun createAdapter(retryLoadingMore: Runnable): ModerationAdapter {
        // Moderators can read a removed comment only in the log about it: Lemmy sends its text to nobody but administrators.
        val isShortened = !requireArguments().containsKey(ModerationActivity.EXTRA_KIND)
        return ModerationAdapter(activity, theme, settings, isShortened, this, retryLoadingMore).also { rows = it }
    }

    // The model stays when the screen turns, so it only gets what does as well.
    override fun createModel(sortType: SortType): ListingViewModel<ModerationEntry> {
        val api = getApi()
        val filter = ViewModelProvider(requireActivity())[ModerationFilter::class.java]
        val community = getId(ModerationActivity.EXTRA_COMMUNITY)
        val person = getId(ModerationActivity.EXTRA_PERSON)
        val kind = requireArguments().getString(ModerationActivity.EXTRA_KIND)
        val post = getId(ModerationActivity.EXTRA_ID).takeIf { kind == ModeratedContent.POST }
        val comment = getId(ModerationActivity.EXTRA_ID).takeIf { kind == ModeratedContent.COMMENT }
        fun of(key: String, read: ListingViewModel.ItemReader<ModerationEntry>, request: (Int) -> Call<String>) =
            ListingViewModel.of(this, { _, page -> request(page) }, key, read, sortType)
        val reports = list.reports
        return when {
            reports != null -> of(reports + "_reports", { Report.read(reports, it) }) { page ->
                api.reports(reports, community, !filter.hasDecided, page, PAGE_SIZE)
            }
            list == ModerationList.APPLICATIONS -> of("registration_applications", { Application.read(it) }) { page ->
                api.applications(!filter.hasDecided, page, PAGE_SIZE)
            }
            list == ModerationList.VOTES -> of(kind + "_likes", { Vote.read(it) }) { page -> api.votes(kind!!, post, comment, page, PAGE_SIZE) }
            list == ModerationList.BANNED -> ListingViewModel.of(this, {
                // This list has no pages.
                ListingViewModel.Pages { listener ->
                    ApiCall.start(api.banned(), { ListingViewModel.Page<ModerationEntry>(BannedPerson.readAll(it), true) }, listener)
                }
            }, sortType)
            else -> ListingViewModel.of(this, {
                val action = filter.action?.type
                LogPages { page -> api.log(community, post, comment, person, action, page, PAGE_SIZE) }
            }, sortType)
        }
    }

    private fun getId(key: String) = requireArguments().getInt(key).takeIf { it > 0 }

    private fun getApi() = retrofit.retrofit.create(ModerationAPI::class.java)

    override fun open(entry: ModerationEntry) = when (entry) {
        is Report -> openPost(entry.postId, entry.commentId)
        is Application -> askAbout(entry)
        is BannedPerson -> openPerson(entry.name)
        is Vote -> openPerson(entry.voter)
        is LogEntry -> when {
            entry.postId > 0 -> openPost(entry.postId, entry.commentId)
            entry.person.isNotEmpty() -> openPerson(entry.person)
            else -> startActivity(ViewSubredditDetailActivity.intent(activity, entry.community))
        }
    }

    private fun openPost(id: Int, comment: Int) = startActivity(ViewPostDetailActivity.intent(activity, id, comment))

    private fun openPerson(name: String) = startActivity(ViewUserDetailActivity.intent(activity, name))

    // Decisions

    override fun decide(entry: ModerationEntry) {
        if (entry is Report) {
            send(getApi().resolve(entry.kind, mapOf("report_id" to entry.id, "resolved" to !entry.isResolved)), entry) { entry.takeAnswer(it) }
        } else if (entry is BannedPerson) {
            DecisionDialog.show(activity, getString(R.string.admin_unban_person), getString(R.string.admin_unban_person_message, entry.name),
                hasReason = true, isBan = false) { decision ->
                val request = PersonRequests.ban(entry.id, false, decision, System.currentTimeMillis())
                send(getApi().change(request.path, request.form), entry) { entry.isBanned = false }
            }
        }
    }

    private fun askAbout(entry: Application) {
        val dialog = MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(entry.applicant)
            .setMessage(listOf(entry.answer, entry.email, entry.denial).filter(String::isNotEmpty).joinToString("\n\n"))
            .setNegativeButton(R.string.cancel, null)
        if (!entry.isAccepted) {
            dialog.setPositiveButton(R.string.application_approve) { _, _ -> decide(entry, true, Decision()) }
        }
        if (entry.isAccepted || !entry.isDecided) {
            dialog.setNeutralButton(R.string.application_deny) { _, _ ->
                DecisionDialog.show(activity, getString(R.string.application_deny), entry.applicant, hasReason = true, isBan = false) {
                    decide(entry, false, it)
                }
            }
        }
        dialog.show()
    }

    private fun decide(entry: Application, isAccepted: Boolean, decision: Decision) =
        send(getApi().decide(entry.write(isAccepted, decision)), entry) { entry.takeAnswer(it) }

    /** @param take changes the entry to what the instance has answered */
    private fun send(call: Call<String>, entry: ModerationEntry, take: (String) -> Unit) =
        ApiCall.start(call, { it }, object : ChangeReport<String>(activity, 0, R.string.request_failed) {
            override fun onSuccess(answer: String?) {
                take(answer!!)
                rows.show(entry)
                inboxCount.renew()
            }
        })
}
