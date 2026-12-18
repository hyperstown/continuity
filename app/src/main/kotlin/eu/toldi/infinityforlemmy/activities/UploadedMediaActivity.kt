package eu.toldi.infinityforlemmy.activities

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.account.UploadedImage
import eu.toldi.infinityforlemmy.account.UploadedMediaAPI
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityCommunityBrowserBinding
import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import retrofit2.Retrofit
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import javax.inject.Named

/** Shows the images the signed-in user uploaded to their instance and deletes them. Needs Lemmy 0.19.4. */
class UploadedMediaActivity : BaseActivity() {
    @Inject @field:Named("no_oauth") lateinit var holder: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var account: SharedPreferences
    @Inject @field:Named("default") lateinit var prefs: SharedPreferences
    @Inject lateinit var colors: CustomThemeWrapper
    private lateinit var binding: ActivityCommunityBrowserBinding
    private lateinit var model: UploadedMediaModel

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        // The browser layout provides a toolbar, progress bar, status line and list; the filters are not used here.
        binding = ActivityCommunityBrowserBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, false)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.uploaded_media)
        binding.listing.visibility = View.GONE
        binding.sort.visibility = View.GONE
        applyCustomTheme()

        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        val instance = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null)
        if (token.isNullOrEmpty() || instance.isNullOrEmpty()) {
            finish()
            return
        }
        model = ViewModelProvider(this)[UploadedMediaModel::class.java]
        model.start(holder.forAccount(instance, token))
        val base = instance.toHttpUrl()
        val columns = 3
        val adapter = Adapter(base)
        val layout = GridLayoutManager(this, columns)
        binding.list.layoutManager = layout
        binding.list.adapter = adapter
        binding.list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (layout.findLastVisibleItemPosition() >= adapter.itemCount - columns * 3) model.loadMore()
            }
        })
        binding.status.setOnClickListener { model.loadMore() }
        model.items.observe(this) { adapter.submit(it) }
        model.message.observe(this) { message ->
            if (message != null) {
                Toast.makeText(this, LemmyFormModel.describe(this, message), Toast.LENGTH_LONG).show()
                model.message.value = null
            }
        }
        model.state.observe(this) { state ->
            binding.progress.visibility = if (state == LemmyFormModel.State.LOADING || state == LemmyFormModel.State.BUSY) View.VISIBLE else View.GONE
            val empty = adapter.itemCount == 0
            binding.status.visibility = if (state == LemmyFormModel.State.ERROR || (empty && model.done)) View.VISIBLE else View.GONE
            binding.status.setText(when {
                state == LemmyFormModel.State.ERROR -> R.string.uploaded_media_failed
                model.unsupported -> R.string.uploaded_media_unsupported
                else -> R.string.uploaded_media_empty
            })
        }
    }

    private fun open(image: UploadedImage, url: String) {
        val published = DateFormat.getDateTimeInstance().format(Date(image.published))
        MaterialAlertDialogBuilder(this)
            .setTitle(published)
            .setItems(arrayOf(getString(R.string.uploaded_media_view), getString(R.string.copy_link),
                getString(R.string.delete))) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, ViewImageOrGifActivity::class.java)
                        .putExtra(ViewImageOrGifActivity.EXTRA_IMAGE_URL_KEY, url)
                        .putExtra(ViewImageOrGifActivity.EXTRA_FILE_NAME_KEY, image.alias))
                    1 -> {
                        val clipboard = getSystemService(android.content.ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(image.alias, url))
                        Toast.makeText(this, R.string.copy_success, Toast.LENGTH_SHORT).show()
                    }
                    else -> MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.uploaded_media_delete)
                        .setMessage(R.string.uploaded_media_delete_message)
                        .setPositiveButton(R.string.delete) { _, _ -> model.delete(image) }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            }
            .show()
    }

    private inner class Adapter(private val instance: HttpUrl) : RecyclerView.Adapter<Adapter.Cell>() {
        private var images: List<UploadedImage> = emptyList()

        fun submit(items: List<UploadedImage>) {
            images = items
            notifyDataSetChanged()
        }

        inner class Cell(val image: ImageView) : RecyclerView.ViewHolder(image)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Cell {
            val size = parent.width / 3
            val view = ImageView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, if (size > 0) size else 360)
                scaleType = ImageView.ScaleType.CENTER_CROP
                val padding = (2 * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
                isClickable = true
                isFocusable = true
            }
            return Cell(view)
        }

        override fun getItemCount() = images.size

        override fun onBindViewHolder(cell: Cell, position: Int) {
            val image = images[position]
            val url = image.url(instance)
            cell.image.contentDescription = getString(R.string.uploaded_media_item,
                DateFormat.getDateTimeInstance().format(Date(image.published)))
            Glide.with(this@UploadedMediaActivity).load(url).into(cell.image)
            cell.image.setOnClickListener { open(image, url) }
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
    }
}

class UploadedMediaModel : LemmyFormModel() {
    val items = MutableLiveData<List<UploadedImage>>(emptyList())
    var done = false
        private set
    private var page = 0
    private lateinit var api: UploadedMediaAPI

    fun start(client: Retrofit) {
        if (::api.isInitialized) return
        api = client.create(UploadedMediaAPI::class.java)
        state.value = State.READY
        loadMore()
    }

    /** True when the instance predates Lemmy 0.19.4 and cannot list uploads. */
    var unsupported = false
        private set

    fun loadMore() {
        if (done || state.value == State.LOADING || state.value == State.BUSY) return
        state.value = State.LOADING
        val next = page + 1
        api.list(next, UploadedImage.LIMIT).enqueue(object : retrofit2.Callback<String> {
            override fun onResponse(call: retrofit2.Call<String>, response: retrofit2.Response<String>) {
                val rows = if (response.isSuccessful) runCatching { UploadedImage.parse(JSONObject(response.body()!!)) }.getOrNull() else null
                if (rows == null) {
                    response.errorBody()?.close()
                    unsupported = response.code() == 404
                    if (unsupported) done = true
                    state.value = if (unsupported) State.READY else State.ERROR
                    return
                }
                page = next
                done = rows.size < UploadedImage.LIMIT
                val known = items.value.orEmpty()
                items.value = known + rows.filter { row -> known.none { it.alias == row.alias } }
                state.value = State.READY
            }

            override fun onFailure(call: retrofit2.Call<String>, t: Throwable) {
                state.value = State.ERROR
            }
        })
    }

    fun delete(image: UploadedImage) {
        if (!ready()) return
        // pict-rs answers a deletion with an empty 204 response.
        api.delete(image.deleteToken, image.alias).enqueue(object : retrofit2.Callback<String> {
            override fun onResponse(call: retrofit2.Call<String>, response: retrofit2.Response<String>) {
                response.errorBody()?.close()
                if (response.isSuccessful) {
                    items.value = items.value.orEmpty().filter { it.alias != image.alias }
                    message.value = Message(eu.toldi.infinityforlemmy.R.string.uploaded_media_deleted)
                } else {
                    message.value = Message(detail = null, status = response.code())
                }
                state.value = State.READY
            }

            override fun onFailure(call: retrofit2.Call<String>, t: Throwable) {
                message.value = Message(detail = t.localizedMessage)
                state.value = State.READY
            }
        })
    }
}
