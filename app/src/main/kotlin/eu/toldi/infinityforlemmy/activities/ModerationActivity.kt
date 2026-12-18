package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityModerationBinding
import eu.toldi.infinityforlemmy.moderation.AdminAPI
import eu.toldi.infinityforlemmy.moderation.AdminForms
import eu.toldi.infinityforlemmy.moderation.ContentAction
import eu.toldi.infinityforlemmy.moderation.ContentRef
import eu.toldi.infinityforlemmy.moderation.ModeratedContent
import eu.toldi.infinityforlemmy.moderation.ModeratorRoles
import eu.toldi.infinityforlemmy.moderation.ModerationAPI
import eu.toldi.infinityforlemmy.moderation.ModerationEntry
import eu.toldi.infinityforlemmy.moderation.ModerationPage
import eu.toldi.infinityforlemmy.moderation.Vote
import eu.toldi.infinityforlemmy.moderation.Votes
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import javax.inject.Named

class ModerationActivity : BaseActivity() {
    @Inject @field:Named("no_oauth") lateinit var holder: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var account: SharedPreferences
    @Inject @field:Named("default") lateinit var prefs: SharedPreferences
    @Inject lateinit var colors: CustomThemeWrapper
    private lateinit var binding: ActivityModerationBinding

    companion object {
        @JvmStatic fun forContent(context: Context, kind: String, id: Int, permalink: String): Intent =
            Intent(context, ModerationActivity::class.java).putExtra("kind", kind)
                .putExtra("id", id).putExtra("permalink", permalink)
    }

    private fun owner(): String {
        val name = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        val origin = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null) ?: holder.baseURL
        return name.orEmpty() + "|" + origin
    }

    override fun onResume() {
        super.onResume()
        if (intent.hasExtra("owner") && owner() != intent.getStringExtra("owner")) finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityModerationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()
        val origin = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null) ?: holder.baseURL
        val owner = owner()
        if (savedInstanceState != null && savedInstanceState.getString("owner") != owner) {
            finish()
            return
        }
        intent.putExtra("owner", owner)
        val community = intent.getIntExtra("community", 0).takeIf { it > 0 }
        val model = ViewModelProvider(this)[ModerationModel::class.java]
        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        val ref = intent.getStringExtra("kind")?.let {
            ContentRef(it, intent.getIntExtra("id", 0), intent.getStringExtra("permalink").orEmpty())
        }
        model.start(holder.forAccount(origin, token), community, token != null, ref)
        if (ref != null) binding.kind.visibility = View.GONE
        model.votes.observe(this) { page -> if (page != null) showVotes(model, page) }
        model.purged.observe(this) { purged ->
            if (purged == true) {
                android.widget.Toast.makeText(this, R.string.admin_purged, android.widget.Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        model.controls.observe(this) { target ->
            binding.actions.visibility = if (target == null) View.GONE else View.VISIBLE
            binding.actions.setOnClickListener {
                if (target != null) showActions(model, target)
            }
        }
        val filterKeys = resources.getStringArray(R.array.mod_action_values)
        binding.logFilter.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            resources.getStringArray(R.array.mod_action_labels))
        binding.logFilter.setSelection(filterKeys.indexOf(model.actionFilter ?: "All").coerceAtLeast(0))
        binding.logFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val value = filterKeys[position].takeUnless { it == "All" }
                if (value != model.actionFilter) model.filterLog(value)
            }
        }
        binding.filter.setOnCheckedChangeListener { _, checked ->
            if (checked != model.unresolved) model.select(model.kind, checked)
        }
        binding.filter.isChecked = model.unresolved
        binding.previous.setOnClickListener { model.load(model.page - 1) }
        binding.next.setOnClickListener { model.load(model.page + 1) }
        binding.status.setOnClickListener { model.load(model.page) }
        model.kinds.observe(this) { kinds ->
            val names = kinds.map {
                getString(when (it) {
                    "post" -> R.string.moderation_posts
                    "comment" -> R.string.moderation_comments
                    "private_message" -> R.string.moderation_messages
                    "application" -> R.string.moderation_applications
                    "banned" -> R.string.moderation_banned
                    else -> R.string.moderation_log
                })
            }
            binding.kind.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
            binding.kind.setSelection(kinds.indexOf(model.kind).coerceAtLeast(0))
            binding.kind.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val choice = kinds[position]
                    if (choice != model.kind) model.select(choice, model.unresolved)
                }
            }
        }
        model.state.observe(this) { state ->
            val busy = state == ModerationModel.State.BUSY
            binding.progress.visibility = if (busy) View.VISIBLE else View.GONE
            binding.actions.isEnabled = state == ModerationModel.State.READY
            binding.logFilter.isEnabled = !busy
            binding.logFilter.visibility = if (model.kind == "log") View.VISIBLE else View.GONE
            binding.kind.isEnabled = !busy
            binding.filter.isEnabled = !busy
            binding.filter.visibility = if (model.kind == "log") View.GONE else View.VISIBLE
            binding.previous.isEnabled = !busy && model.page > 1
            binding.next.isEnabled = !busy && model.data.hasMore
            binding.status.visibility = if (state == ModerationModel.State.ERROR || (!busy && model.data.entries.isEmpty())) View.VISIBLE else View.GONE
            binding.status.setText(when {
                state != ModerationModel.State.ERROR -> R.string.moderation_empty
                model.confirmingChange -> R.string.mod_change_unknown
                else -> R.string.moderation_retry
            })
            binding.entries.isEnabled = !busy
            binding.entries.adapter = object : ArrayAdapter<ModerationEntry>(this, android.R.layout.simple_list_item_2, android.R.id.text1, model.data.entries) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val row = super.getView(position, convertView, parent)
                    val entry = getItem(position)!!
                    row.findViewById<TextView>(android.R.id.text1).apply {
                        text = entry.title
                        maxLines = 2
                        setTextColor(colors.primaryTextColor)
                    }
                    row.findViewById<TextView>(android.R.id.text2).apply {
                        maxLines = 3
                        text = listOf(date(entry, model.kind), entry.detail).filter(String::isNotBlank).joinToString("\n")
                        setTextColor(colors.secondaryTextColor)
                    }
                    return row
                }
            }
            binding.entries.setOnItemClickListener { _, _, position, _ ->
                val item = model.data.entries[position]
                val dialog = MaterialAlertDialogBuilder(this).setTitle(item.title)
                    .setMessage(listOf(date(item, model.kind), item.detail).filter(String::isNotBlank).joinToString("\n\n"))
                    .setNegativeButton(android.R.string.cancel, null)
                if (item.report != null && model.kind == "banned") {
                    dialog.setPositiveButton(R.string.admin_unban_person) { _, _ -> model.unban(item) }
                } else if (item.report != null && model.kind == "application") {
                    dialog.setPositiveButton(R.string.application_approve) { _, _ -> model.decideApplication(item, true, "") }
                    dialog.setNeutralButton(R.string.application_deny) { _, _ ->
                        val form = layoutInflater.inflate(R.layout.dialog_report, null)
                        val reason = form.findViewById<EditText>(R.id.reasonEditText).apply { setHint(R.string.mod_optional_reason) }
                        MaterialAlertDialogBuilder(this).setTitle(R.string.application_deny).setView(form)
                            .setPositiveButton(R.string.application_deny) { _, _ -> model.decideApplication(item, false, reason.text.toString()) }
                            .setNegativeButton(android.R.string.cancel, null).show()
                    }
                } else if (item.report != null) {
                    dialog.setPositiveButton(if (item.resolved) R.string.reopen_report else R.string.resolve_report) { _, _ ->
                        model.resolve(item)
                    }
                }
                item.post?.let { post ->
                    dialog.setNeutralButton(R.string.open_reported_post) { _, _ ->
                        startActivity(Intent(this, ViewPostDetailActivity::class.java).apply {
                            putExtra(ViewPostDetailActivity.EXTRA_POST_ID, post)
                            item.comment?.let { putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID, it) }
                        })
                    }
                }
                dialog.show()
            }
        }
    }

    private fun showActions(model: ModerationModel, target: ModeratedContent) {
        val labels = target.actions.map { getString(target.label(it)) } + getString(R.string.mod_view_votes)
        MaterialAlertDialogBuilder(this).setTitle(R.string.mod_actions)
            .setItems(labels.toTypedArray()) { _, index ->
                if (index == target.actions.size) {
                    model.votes.value = null
                    model.loadVotes(target, 1)
                    return@setItems
                }
                val action = target.actions[index]
                val confirmation = MaterialAlertDialogBuilder(this).setTitle(labels[index])
                    .setMessage(when (action) {
                        ContentAction.BAN -> getString(R.string.mod_ban_subject, target.authorName, target.communityName)
                        ContentAction.BAN_SITE -> getString(R.string.admin_ban_subject, target.authorName)
                        ContentAction.PURGE -> getString(R.string.admin_purge_warning, target.title.take(200))
                        else -> target.title.take(300)
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                var reason: EditText? = null
                if (action.takesReason) {
                    val form = layoutInflater.inflate(R.layout.dialog_report, null)
                    reason = form.findViewById<EditText>(R.id.reasonEditText).apply { setHint(R.string.mod_optional_reason) }
                    confirmation.setView(form)
                }
                confirmation.setPositiveButton(labels[index]) { _, _ ->
                    if (owner() == intent.getStringExtra("owner")) model.applyAction(target, action, reason?.text?.toString().orEmpty())
                }.show()
            }.show()
    }

    private fun showVotes(model: ModerationModel, page: ModerationModel.VotePage) {
        model.votes.value = null
        val lines = page.votes.map { getString(if (it.score > 0) R.string.mod_vote_up else R.string.mod_vote_down, it.voter) }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.mod_votes_page, page.page))
            .setNegativeButton(android.R.string.cancel, null)
        if (lines.isEmpty()) dialog.setMessage(R.string.mod_no_votes) else dialog.setItems(lines.toTypedArray(), null)
        if (page.votes.size >= Votes.LIMIT) dialog.setPositiveButton(R.string.next_page) { _, _ -> model.loadVotes(page.target, page.page + 1) }
        if (page.page > 1) dialog.setNeutralButton(R.string.previous_page) { _, _ -> model.loadVotes(page.target, page.page - 1) }
        dialog.show()
    }

    private fun date(entry: ModerationEntry, kind: String) = when {
        kind == "banned" && entry.timestamp > 0 -> getString(R.string.admin_banned_until,
            DateFormat.getDateTimeInstance().format(Date(entry.timestamp)))
        kind == "banned" -> getString(R.string.admin_banned_permanently)
        entry.timestamp > 0 -> DateFormat.getDateTimeInstance().format(Date(entry.timestamp))
        else -> ""
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("owner", intent.getStringExtra("owner"))
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) { finish(); return true }
        return super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences() = prefs
    override fun getCustomThemeWrapper() = colors
    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(colors.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        binding.status.setTextColor(colors.primaryTextColor)
    }
}

class ModerationModel : ViewModel() {
    enum class State { BUSY, READY, ERROR }
    val state = MutableLiveData<State>()
    val kinds = MutableLiveData(listOf("log"))
    var kind = "log"
        private set
    var unresolved = true
        private set
    var page = 1
        private set
    var data = ModerationPage(emptyList(), false)
        private set
    private var community: Int? = null
    val controls = MutableLiveData<ModeratedContent?>()
    var actionFilter: String? = null
        private set
    var confirmingChange = false
        private set
    private var ref: ContentRef? = null
    private var subject: JSONObject? = null
    private var roles: ModeratorRoles? = null
    private lateinit var lemmy: LemmyAPI
    private lateinit var admin: AdminAPI
    private lateinit var api: ModerationAPI
    private var call: Call<String>? = null
    private var site: Call<String>? = null

    data class VotePage(val target: ModeratedContent, val page: Int, val votes: List<Vote>)
    val votes = MutableLiveData<VotePage?>()
    val purged = MutableLiveData(false)

    fun start(client: Retrofit, communityId: Int?, signedIn: Boolean, content: ContentRef?) {
        if (::api.isInitialized) return
        community = communityId
        ref = content
        lemmy = client.create(LemmyAPI::class.java)
        admin = client.create(AdminAPI::class.java)
        api = client.create(ModerationAPI::class.java)
        if (signedIn) {
            site = lemmy.getSiteInfo(null)
            site!!.enqueue(object : Callback<String> {
                override fun onFailure(call: Call<String>, error: Throwable) {}
                override fun onResponse(call: Call<String>, response: Response<String>) {
                    val user = runCatching { JSONObject(response.body() ?: "").getJSONObject("my_user") }.getOrNull() ?: return
                    roles = runCatching { ModeratorRoles.from(user) }.getOrNull()
                    val actor = roles ?: return
                    if (ref != null) {
                        updateControls()
                        return
                    }
                    val canReadReports = if (communityId == null) actor.admin || actor.communities.isNotEmpty()
                        else actor.moderates(communityId)
                    kinds.value = buildList {
                        add("log")
                        if (canReadReports) addAll(listOf("post", "comment"))
                        if (actor.admin && community == null) addAll(listOf("private_message", "application", "banned"))
                    }
                }
            })
        }
        load(1)
    }

    fun select(next: String, onlyUnresolved: Boolean) {
        kind = next
        unresolved = onlyUnresolved
        data = ModerationPage(emptyList(), false)
        load(1)
    }

    private fun updateControls() {
        val target = ref ?: return
        val view = subject ?: return
        val actor = roles ?: return
        controls.value = runCatching { ModeratedContent(target, view, actor) }.getOrNull()
    }

    fun filterLog(filter: String?) {
        actionFilter = filter
        data = ModerationPage(emptyList(), false)
        load(1)
    }

    fun applyAction(content: ModeratedContent, action: ContentAction, reason: String) {
        if (state.value != State.READY || controls.value !== content || action !in content.actions) return
        val request = api.moderate(content.route(action), action.route, content.form(action, reason))
        controls.value = null
        subject = null
        confirmingChange = true
        run(request) { if (action == ContentAction.PURGE) purged.value = true else load(1) }
    }

    fun loadVotes(content: ModeratedContent, target: Int) {
        if (state.value != State.READY) return
        val item = ref ?: return
        val request = api.votes(content.kind, item.id.takeIf { item.kind == "post" }, item.id.takeIf { item.kind == "comment" },
            target, Votes.LIMIT)
        run(request) {
            state.value = State.READY
            votes.value = VotePage(content, target, Votes.parse(it, item.kind))
        }
    }

    fun load(target: Int) {
        val item = ref
        if (item != null && subject == null) {
            val request = if (item.kind == "post") lemmy.postInfo(item.id, null, null) else lemmy.getComment(item.id, null)
            run(request) { json ->
                val view = json.getJSONObject(item.kind + "_view")
                val content = view.getJSONObject(item.kind)
                require(content.getInt("id") == item.id && content.getString("ap_id") == item.permalink)
                subject = view
                updateControls()
                load(target)
            }
            return
        }
        val request = if (kind == "banned") admin.banned()
            else if (kind == "application") api.applications(unresolved, target, ModerationPage.LIMIT)
            else if (kind == "log") api.log(community, target, ModerationPage.LIMIT, actionFilter,
                item?.takeIf { it.kind == "post" }?.id, item?.takeIf { it.kind == "comment" }?.id)
            else api.reports(kind, community, unresolved, target, ModerationPage.LIMIT)
        run(request) {
            data = when (kind) {
                "log" -> ModerationPage.log(it)
                "application" -> ModerationPage.applications(it)
                "banned" -> ModerationPage.banned(it)
                else -> ModerationPage.reports(it, kind)
            }
            page = target
            confirmingChange = false
            state.value = State.READY
        }
    }

    fun unban(entry: ModerationEntry) {
        val person = entry.report ?: return
        if (state.value != State.READY) return
        run(admin.ban(AdminForms.ban(person, false, "", false, null, System.currentTimeMillis()))) { load(1) }
    }

    fun decideApplication(entry: ModerationEntry, approve: Boolean, reason: String) {
        if (state.value != State.READY || entry.report == null) return
        val form = buildMap<String, Any> {
            put("id", entry.report)
            put("approve", approve)
            if (!approve && reason.isNotBlank()) put("deny_reason", reason.trim())
        }
        run(api.decideApplication(form)) { load(page) }
    }

    fun resolve(entry: ModerationEntry) {
        if (state.value != State.READY || entry.report == null) return
        run(api.resolve(kind, mapOf("report_id" to entry.report, "resolved" to !entry.resolved))) { load(1) }
    }

    private fun run(request: Call<String>, success: (JSONObject) -> Unit) {
        call?.cancel()
        call = request
        state.value = State.BUSY
        request.enqueue(object : Callback<String> {
            override fun onFailure(call: Call<String>, error: Throwable) {
                if (!call.isCanceled) state.value = State.ERROR
            }
            override fun onResponse(call: Call<String>, response: Response<String>) {
                if (call.isCanceled) return
                runCatching { success(JSONObject(response.body() ?: "")) }.onFailure { state.value = State.ERROR }
            }
        })
    }

    override fun onCleared() { call?.cancel(); site?.cancel() }
}
