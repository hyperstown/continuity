package eu.toldi.infinityforlemmy.activities

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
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
import eu.toldi.infinityforlemmy.moderation.ModerationAPI
import eu.toldi.infinityforlemmy.moderation.ModerationEntry
import eu.toldi.infinityforlemmy.moderation.ModerationPage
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

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityModerationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()
        val accountName = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        val origin = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null) ?: holder.baseURL
        val owner = accountName.orEmpty() + "|" + origin
        if (savedInstanceState != null && savedInstanceState.getString("owner") != owner) {
            finish()
            return
        }
        intent.putExtra("owner", owner)
        val community = intent.getIntExtra("community", 0).takeIf { it > 0 }
        val model = ViewModelProvider(this)[ModerationModel::class.java]
        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        model.start(holder.forAccount(origin, token), community, token != null)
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
            binding.kind.isEnabled = !busy
            binding.filter.isEnabled = !busy
            binding.filter.visibility = if (model.kind == "log") View.GONE else View.VISIBLE
            binding.previous.isEnabled = !busy && model.page > 1
            binding.next.isEnabled = !busy && model.data.hasMore
            binding.status.visibility = if (state == ModerationModel.State.ERROR || (!busy && model.data.entries.isEmpty())) View.VISIBLE else View.GONE
            binding.status.setText(if (state == ModerationModel.State.ERROR) R.string.moderation_retry else R.string.moderation_empty)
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
                        text = listOf(date(entry), entry.detail).filter(String::isNotBlank).joinToString("\n")
                        setTextColor(colors.secondaryTextColor)
                    }
                    return row
                }
            }
            binding.entries.setOnItemClickListener { _, _, position, _ ->
                val item = model.data.entries[position]
                val dialog = MaterialAlertDialogBuilder(this).setTitle(item.title)
                    .setMessage(listOf(date(item), item.detail).filter(String::isNotBlank).joinToString("\n\n"))
                    .setNegativeButton(android.R.string.cancel, null)
                if (item.report != null) {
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

    private fun date(entry: ModerationEntry) = if (entry.timestamp > 0) DateFormat.getDateTimeInstance().format(Date(entry.timestamp)) else ""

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
    private lateinit var api: ModerationAPI
    private var call: Call<String>? = null
    private var site: Call<String>? = null

    fun start(client: Retrofit, communityId: Int?, signedIn: Boolean) {
        if (::api.isInitialized) return
        community = communityId
        api = client.create(ModerationAPI::class.java)
        if (signedIn) {
            site = client.create(LemmyAPI::class.java).getSiteInfo(null)
            site!!.enqueue(object : Callback<String> {
                override fun onFailure(call: Call<String>, error: Throwable) {}
                override fun onResponse(call: Call<String>, response: Response<String>) {
                    val user = runCatching { JSONObject(response.body() ?: "").getJSONObject("my_user") }.getOrNull() ?: return
                    val profile = user.optJSONObject("local_user_view")
                    val admin = listOf("local_user", "person").any { profile?.optJSONObject(it)?.optBoolean("admin") == true }
                    val mods = user.optJSONArray("moderates")
                    val mod = mods != null && (0 until mods.length()).any {
                        community == null || mods.optJSONObject(it)?.optJSONObject("community")?.optInt("id") == community
                    }
                    kinds.value = buildList {
                        add("log")
                        if (mod || admin) addAll(listOf("post", "comment"))
                        if (admin && community == null) add("private_message")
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

    fun load(target: Int) {
        val request = if (kind == "log") api.log(community, target, ModerationPage.LIMIT)
            else api.reports(kind, community, unresolved, target, ModerationPage.LIMIT)
        run(request) {
            data = if (kind == "log") ModerationPage.log(it) else ModerationPage.reports(it, kind)
            page = target
            state.value = State.READY
        }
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
