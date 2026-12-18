package eu.toldi.infinityforlemmy.activities

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityCommunityBrowserBinding
import eu.toldi.infinityforlemmy.subreddit.CommunitySubscription
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import jp.wasabeef.glide.transformations.RoundedCornersTransformation
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/** A community on the list Lemmy's ListCommunities returns. */
data class BrowsedCommunity(val id: Int, val title: String, val qualifiedName: String, val icon: String,
                            val subscribers: Int, val activeMonthly: Int, val nsfw: Boolean, val subscribed: Boolean) {
    companion object {
        @JvmStatic
        fun parse(view: JSONObject): BrowsedCommunity {
            val community = view.getJSONObject("community")
            val counts = view.optJSONObject("counts")
            return BrowsedCommunity(community.getInt("id"), community.getString("title"),
                LemmyUtils.actorID2FullName(community.getString("actor_id")),
                if (community.isNull("icon")) "" else community.optString("icon"),
                counts?.optInt("subscribers") ?: 0, counts?.optInt("users_active_month") ?: 0,
                community.optBoolean("nsfw"), view.optString("subscribed", "NotSubscribed") != "NotSubscribed")
        }
    }
}

/** Browses the communities an instance knows, like the Communities page of Lemmy's web interface. */
class CommunityBrowserActivity : BaseActivity() {
    @Inject @field:Named("no_oauth") lateinit var holder: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var account: SharedPreferences
    @Inject @field:Named("default") lateinit var prefs: SharedPreferences
    @Inject lateinit var colors: CustomThemeWrapper
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var executor: Executor
    private lateinit var binding: ActivityCommunityBrowserBinding
    private lateinit var model: CommunityBrowserModel

    companion object {
        private val LISTINGS = listOf("Local", "All", "Subscribed")
        private val SORTS = listOf("Active", "Hot", "New", "TopMonth", "TopAll")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityBrowserBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.community_browser)
        applyCustomTheme()

        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        val instance = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null) ?: holder.baseURL
        model = ViewModelProvider(this)[CommunityBrowserModel::class.java]
        model.start(holder.forAccount(instance, token), token)

        val listings = resources.getStringArray(R.array.community_browser_listings)
            .let { if (token == null) it.take(2) else it.toList() }
        binding.listing.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listings)
        binding.sort.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            resources.getStringArray(R.array.community_browser_sorts))
        binding.listing.setSelection(LISTINGS.indexOf(model.listing).coerceIn(0, listings.size - 1))
        binding.sort.setSelection(SORTS.indexOf(model.sort).coerceAtLeast(0))
        val changed = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                model.choose(LISTINGS[binding.listing.selectedItemPosition], SORTS[binding.sort.selectedItemPosition])
            }
        }
        binding.listing.onItemSelectedListener = changed
        binding.sort.onItemSelectedListener = changed

        val adapter = Adapter(token != null)
        val layout = LinearLayoutManager(this)
        binding.list.layoutManager = layout
        binding.list.adapter = adapter
        binding.list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (layout.findLastVisibleItemPosition() >= adapter.itemCount - 10) model.loadMore()
            }
        })
        binding.status.setOnClickListener { model.loadMore() }
        model.items.observe(this) { adapter.submit(it) }
        model.state.observe(this) { state ->
            binding.progress.visibility = if (state == CommunityBrowserModel.State.LOADING) View.VISIBLE else View.GONE
            binding.status.visibility = when {
                state == CommunityBrowserModel.State.ERROR -> View.VISIBLE
                state == CommunityBrowserModel.State.DONE && adapter.itemCount == 0 -> View.VISIBLE
                else -> View.GONE
            }
            binding.status.setText(if (state == CommunityBrowserModel.State.ERROR) R.string.community_browser_failed
                else R.string.community_browser_empty)
        }
    }

    private fun toggleSubscription(community: BrowsedCommunity, done: () -> Unit) {
        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null) ?: return
        val accountName = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null) ?: return
        val retrofit = model.retrofit
        val listener = object : CommunitySubscription.SubredditSubscriptionListener {
            override fun onSubredditSubscriptionSuccess() {
                model.replace(community.copy(subscribed = !community.subscribed))
                Toast.makeText(this@CommunityBrowserActivity,
                    if (community.subscribed) R.string.unsubscribed else R.string.subscribed, Toast.LENGTH_SHORT).show()
                done()
            }

            override fun onSubredditSubscriptionFail() {
                Toast.makeText(this@CommunityBrowserActivity,
                    if (community.subscribed) R.string.unsubscribe_failed else R.string.subscribe_failed, Toast.LENGTH_SHORT).show()
                done()
            }
        }
        val handler = Handler(Looper.getMainLooper())
        if (community.subscribed) {
            CommunitySubscription.unsubscribeToCommunity(executor, handler, retrofit, token, community.id,
                community.qualifiedName, accountName, database, listener)
        } else {
            CommunitySubscription.subscribeToCommunity(executor, handler, retrofit, token, community.id,
                community.qualifiedName, accountName, database, listener)
        }
    }

    private inner class Adapter(private val signedIn: Boolean) : RecyclerView.Adapter<Adapter.Row>() {
        private var rows: List<BrowsedCommunity> = emptyList()

        fun submit(items: List<BrowsedCommunity>) {
            rows = items
            notifyDataSetChanged()
        }

        inner class Row(view: View) : RecyclerView.ViewHolder(view) {
            val icon: ImageView = view.findViewById(R.id.subreddit_icon_gif_image_view_item_subreddit_listing)
            val name: TextView = view.findViewById(R.id.subreddit_name_text_view_item_subreddit_listing)
            val instance: TextView = view.findViewById(R.id.community_instance_text_view_item_subreddit_listing)
            val count: TextView = view.findViewById(R.id.subscriber_count_text_view_item_subreddit_listing)
            val subscribe: ImageView = view.findViewById(R.id.subscribe_image_view_item_subreddit_listing)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Row(LayoutInflater.from(parent.context)
            .inflate(R.layout.item_subreddit_listing, parent, false))

        override fun getItemCount() = rows.size

        override fun onBindViewHolder(row: Row, position: Int) {
            val community = rows[position]
            row.name.text = community.title
            row.name.setTextColor(colors.primaryTextColor)
            row.instance.text = "@" + community.qualifiedName.substringAfter('@')
            row.instance.setTextColor(colors.secondaryTextColor)
            row.count.text = getString(R.string.community_browser_counts, community.subscribers, community.activeMonthly)
            row.count.setTextColor(colors.secondaryTextColor)
            Glide.with(this@CommunityBrowserActivity).load(community.icon.ifBlank { null })
                .apply(RequestOptions.bitmapTransform(RoundedCornersTransformation(72, 0)))
                .error(Glide.with(this@CommunityBrowserActivity).load(R.drawable.subreddit_default_icon)
                    .apply(RequestOptions.bitmapTransform(RoundedCornersTransformation(72, 0))))
                .into(row.icon)
            row.itemView.setOnClickListener {
                startActivity(Intent(this@CommunityBrowserActivity, ViewSubredditDetailActivity::class.java)
                    .putExtra(ViewSubredditDetailActivity.EXTRA_COMMUNITY_FULL_NAME_KEY, community.qualifiedName))
            }
            row.subscribe.visibility = if (signedIn) View.VISIBLE else View.GONE
            row.subscribe.setImageResource(if (community.subscribed) R.drawable.ic_check_circle_toolbar_24dp else R.drawable.ic_add_24dp)
            row.subscribe.setColorFilter(colors.primaryIconColor, android.graphics.PorterDuff.Mode.SRC_IN)
            row.subscribe.contentDescription = getString(if (community.subscribed) R.string.unsubscribe else R.string.subscribe)
            row.subscribe.isEnabled = true
            row.subscribe.setOnClickListener {
                row.subscribe.isEnabled = false
                toggleSubscription(community) { row.subscribe.isEnabled = true }
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences() = prefs
    override fun getCustomThemeWrapper() = colors
    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(colors.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        binding.status.setTextColor(colors.primaryTextColor)
        if (typeface != null) Utils.setFontToAllTextViews(binding.root, typeface)
    }
}

class CommunityBrowserModel : ViewModel() {
    enum class State { LOADING, IDLE, DONE, ERROR }

    val items = MutableLiveData<List<BrowsedCommunity>>(emptyList())
    val state = MutableLiveData(State.IDLE)
    var listing = "Local"
        private set
    var sort = "Active"
        private set
    lateinit var retrofit: Retrofit
        private set
    private var token: String? = null
    private var page = 0
    private var call: Call<String>? = null

    fun start(client: Retrofit, accessToken: String?) {
        if (::retrofit.isInitialized) return
        retrofit = client
        token = accessToken
    }

    fun choose(newListing: String, newSort: String) {
        if (newListing == listing && newSort == sort && page > 0) return
        listing = newListing
        sort = newSort
        call?.cancel()
        page = 0
        items.value = emptyList()
        state.value = State.IDLE
        loadMore()
    }

    fun loadMore() {
        if (state.value == State.LOADING || state.value == State.DONE) return
        state.value = State.LOADING
        val next = page + 1
        val request = retrofit.create(LemmyAPI::class.java).listCommunities(listing, sort, next, LIMIT, token)
        call = request
        request.enqueue(object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                if (call.isCanceled) return
                val rows = runCatching {
                    val array = JSONObject(response.body()!!).getJSONArray("communities")
                    (0 until array.length()).map { BrowsedCommunity.parse(array.getJSONObject(it)) }
                }.getOrNull()
                if (rows == null) {
                    response.errorBody()?.close()
                    state.value = State.ERROR
                    return
                }
                page = next
                val known = items.value.orEmpty()
                items.value = known + rows.filter { row -> known.none { it.id == row.id } }
                state.value = if (rows.size < LIMIT) State.DONE else State.IDLE
            }

            override fun onFailure(call: Call<String>, t: Throwable) {
                if (!call.isCanceled) state.value = State.ERROR
            }
        })
    }

    fun replace(community: BrowsedCommunity) {
        items.value = items.value.orEmpty().map { if (it.id == community.id) community else it }
    }

    override fun onCleared() {
        call?.cancel()
    }

    companion object {
        const val LIMIT = 50
    }
}
