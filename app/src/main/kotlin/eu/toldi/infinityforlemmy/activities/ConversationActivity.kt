package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.ImageView
import android.widget.Toast
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import com.google.android.material.snackbar.Snackbar
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.AccountGate
import eu.toldi.infinityforlemmy.blocks.Block
import eu.toldi.infinityforlemmy.bottomsheetfragments.MessageColorsBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.MessageMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.composer.MessageDraft
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityConversationBinding
import eu.toldi.infinityforlemmy.events.BlockChangedEvent
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent
import eu.toldi.infinityforlemmy.inbox.ConversationAdapter
import eu.toldi.infinityforlemmy.inbox.ConversationModel
import eu.toldi.infinityforlemmy.inbox.ConversationModel.Line
import eu.toldi.infinityforlemmy.inbox.ConversationModel.Sending
import eu.toldi.infinityforlemmy.inbox.MessageActions
import eu.toldi.infinityforlemmy.inbox.MessageSide
import eu.toldi.infinityforlemmy.inbox.PrivateMessage
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.utils.Repeat
import javax.inject.Inject
import javax.inject.Named
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe

/** The private messages between the current account and one person. */
class ConversationActivity : BaseActivity(), ConversationAdapter.Listener, MessageMenuBottomSheetFragment.Host {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private lateinit var binding: ActivityConversationBinding
    private lateinit var adapter: ConversationAdapter
    /** Both need the account that this is for, so they must not be used before it is there. */
    private val model by lazy { ViewModelProvider(this)[ConversationModel::class.java] }
    override val messageActions by lazy { MessageActions(this) }

    /** The full name of the other person. */
    private val name: String get() = intent.getStringExtra(EXTRA_NAME)!!

    companion object {
        private const val EXTRA_NAME = "name"
        private const val EXTRA_PEER = "peer"
        /** How often to look for new messages. */
        private const val PERIOD_MILLIS = 15_000L

        /** @param name the full name of the other person */
        @JvmStatic
        fun intent(context: Context, name: String): Intent = Intent(context, ConversationActivity::class.java).putExtra(EXTRA_NAME, name)

        @JvmStatic
        fun intent(context: Context, peer: BasicUserInfo): Intent = intent(context, peer.qualifiedName).putExtra(EXTRA_PEER, peer)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        setImmersiveModeNotApplicableBelowAndroid16()
        super.onCreate(savedInstanceState)
        binding = ActivityConversationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = name
        applyCustomTheme()
        EventBus.getDefault().register(this)
        AccountGate.of(this).pass(this, ::showConversation)
    }

    private fun showConversation() {
        @Suppress("DEPRECATION")
        model.open(name, intent.getParcelableExtra(EXTRA_PEER))
        showRows()
        model.lines.observe(this, ::showLines)
        model.sending.observe(this, ::showSending)
        binding.send.setOnClickListener { send() }
        binding.openComposer.setOnClickListener { openComposer() }
        supportFragmentManager.setFragmentResultListener(MessageColorsBottomSheetFragment.CHANGED, this) { _, _ -> showColors() }
        lifecycle.addObserver(Repeat(PERIOD_MILLIS, model::check))
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                if (readSettings() != adapter.settings) {
                    showRows()
                }
                showColors()
                showDraft()
            }

            override fun onStop(owner: LifecycleOwner) = keepDraft()
        })
    }

    private fun readSettings() = CommentSettings.read(this, settings, currentAccount)

    private fun readColors() = MessageSide.getColors(settings, theme)

    private fun showColors() {
        adapter.colors = readColors()
    }

    private fun showRows() {
        adapter = ConversationAdapter(this, Glide.with(this), readSettings(), readColors(), model.account, this)
        adapter.submitList(model.lines.value)
        binding.messages.adapter = adapter
    }

    private fun showLines(lines: List<Line>) {
        // Something new comes into view if the user sees what was the newest before.
        val isAtEnd = !binding.messages.canScrollVertically(1)
        adapter.submitList(lines) {
            if (isAtEnd) {
                binding.messages.scrollToPosition(0)
            }
        }
    }

    // Writing

    private fun getText() = binding.text.text.toString().trimEnd()

    private fun showDraft() {
        val text = Drafts.load(this, model.draftKey)?.let { MessageDraft.read(it.content).text }.orEmpty()
        if (text != getText()) {
            binding.text.setText(text)
            binding.text.setSelection(text.length)
        }
    }

    private fun keepDraft() {
        val text = getText()
        Drafts.save(this, model.draftKey, if (text.isEmpty()) "" else MessageDraft(name, text).write(), model.account.orEmpty())
    }

    /** Goes on in the composer, which has more room, a preview and buttons for formatting. */
    private fun openComposer() {
        // It takes over the draft, and leaves what became of it for this screen.
        keepDraft()
        startActivity(ComposeMessageActivity.goOn(this, name))
    }

    private fun send() {
        val text = getText()
        val problem = ComposeMessageActivity.findProblem(text)
        if (problem != null) {
            say(getString(problem))
        } else if (model.sending.value != Sending.Now) {
            binding.messages.scrollToPosition(0)
            // In case the message does not get through and the user leaves.
            keepDraft()
            model.send(text)
        }
    }

    private fun showSending(sending: Sending?) {
        binding.send.isInvisible = sending == Sending.Now
        binding.sending.isVisible = sending == Sending.Now
        if (sending is Sending.Done) {
            model.forgetSending()
            // Unless the user has gone on writing.
            if (getText() == sending.text) {
                binding.text.text = null
            }
        } else if (sending is Sending.Failed) {
            model.forgetSending()
            say(sending.failure.describe(this))
        }
    }

    private fun say(text: String) {
        val bar = Snackbar.make(binding.root, text, Snackbar.LENGTH_LONG).setAnchorView(binding.composer)
        // It stays above the field when the keyboard opens.
        bar.isAnchorViewLayoutListenerEnabled = true
        applySnackBarTheme(bar)
        bar.show()
    }

    // What the rows and the menu ask for

    override fun loadOlder() = model.loadOlder()

    override fun openMenu(message: PrivateMessage) = MessageMenuBottomSheetFragment.show(supportFragmentManager, message)

    override fun findMessage(id: Int): PrivateMessage? = model.find(id)

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.conversation, menu)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            R.id.action_profile -> startActivity(ViewUserDetailActivity.intent(this, name))
            R.id.action_colors -> MessageColorsBottomSheetFragment.show(supportFragmentManager)
            R.id.action_block -> block()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun block() {
        val peer = model.peer
        if (peer == null) {
            Toast.makeText(this, R.string.cannot_fetch_user_info, Toast.LENGTH_SHORT).show()
        } else {
            messageActions.block(peer)
        }
    }

    // Events

    /** The instance does not hand out messages of blocked people. */
    @Subscribe
    fun onBlockChanged(event: BlockChangedEvent) {
        if (event.isBlocked && event.block.kind == Block.Kind.USER && event.block.fullName.equals(name, ignoreCase = true)) {
            finish()
        }
    }

    @Subscribe
    fun onAccountSwitched(event: SwitchAccountEvent) {
        if (event.source !== AccountGate.of(this)) {
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }

    // The look

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        binding.divider.dividerColor = theme.dividerColor
        binding.text.setTextColor(theme.primaryTextColor)
        binding.text.setHintTextColor(theme.secondaryTextColor)
        contentTypeface?.let(binding.text::setTypeface)
        for (button: ImageView in listOf(binding.send, binding.openComposer)) {
            button.imageTintList = ColorStateList.valueOf(theme.sendMessageIconColor)
        }
        binding.sending.setIndicatorColor(theme.colorAccent)
    }
}
