package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.Menu;
import eu.toldi.infinityforlemmy.privatemessage.PrivateMessage;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;
import eu.toldi.infinityforlemmy.privatemessage.PrivateMessageViewModel;
import eu.toldi.infinityforlemmy.privatemessage.SendMessageViewModel;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.evernote.android.state.State;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.snackbar.Snackbar;



import javax.inject.Inject;
import javax.inject.Named;

import butterknife.BindView;
import butterknife.ButterKnife;
import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.adapters.PrivateMessagesDetailRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.privatemessage.LemmyPrivateMessageAPI;
import eu.toldi.infinityforlemmy.utils.Utils;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.graphics.Insets;

public class ViewPrivateMessagesActivity extends BaseActivity implements ActivityToolbarInterface {

    public static final String EXTRA_ACCOUNT = "messaging_account";
    public static final String EXTRA_PEER_ID = "messaging_peer_id";
    public static final String EXTRA_PEER_NAME = "messaging_peer_name";
    @BindView(R.id.coordinator_layout_view_private_messages_activity)
    CoordinatorLayout mCoordinatorLayout;
    @BindView(R.id.appbar_layout_view_private_messages_activity)
    AppBarLayout mAppBarLayout;
    @BindView(R.id.toolbar_view_private_messages_activity)
    Toolbar mToolbar;
    @BindView(R.id.recycler_view_view_private_messages)
    RecyclerView mRecyclerView;
    @BindView(R.id.edit_text_divider_view_private_messages_activity)
    View mDivider;
    @BindView(R.id.edit_text_view_private_messages_activity)
    EditText mEditText;
    @BindView(R.id.send_image_view_view_private_messages_activity)
    ImageView mSendImageView;
    @BindView(R.id.edit_text_wrapper_linear_layout_view_private_messages_activity)
    LinearLayout mEditTextLinearLayout;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    LemmyPrivateMessageAPI api;
    private LinearLayoutManagerBugFixed mLinearLayoutManager;
    private int mSecondaryTextColor;
    private int mSendMessageIconColor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);

        setImmersiveModeNotApplicableBelowAndroid16();

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_view_private_messages);

        ButterKnife.bind(this);
        applyCustomTheme();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && isChangeStatusBarIconColor()) {
            addOnOffsetChangedListener(mAppBarLayout);
        }

        if (isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(mCoordinatorLayout, new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, true, isForcedImmersiveInterface());

                    mCoordinatorLayout.setPadding(
                            0,
                            0,
                            0,
                            allInsets.bottom
                    );

                    setMargins(mToolbar,
                            allInsets.left,
                            allInsets.top,
                            allInsets.right,
                            BaseActivity.IGNORE_MARGIN
                    );

                    findViewById(R.id.linear_layout_view_private_messages_activity).setPadding(
                            allInsets.left,
                            0,
                            allInsets.right,
                            0
                    );

                    return insets;
                }
            });
        }

        String account = getIntent().getStringExtra(EXTRA_ACCOUNT);
        String peer = getIntent().getStringExtra(EXTRA_PEER_NAME);
        int peerId = getIntent().getIntExtra(EXTRA_PEER_ID, 0);
        if (account == null || !account.equalsIgnoreCase(api.getAccountName()) || peerId <= 0 || peer == null) {
            finish();
            return;
        }

        setSupportActionBar(mToolbar);
        setTitle(peer);
        mToolbar.setOnClickListener(v -> {
            Intent profile = new Intent(this, ViewUserDetailActivity.class);
            profile.putExtra(ViewUserDetailActivity.EXTRA_USER_NAME_KEY, peer.split("@", 2)[0]);
            profile.putExtra(ViewUserDetailActivity.EXTRA_QUALIFIED_USER_NAME_KEY, peer);
            startActivity(profile);
        });

        mLinearLayoutManager = new LinearLayoutManagerBugFixed(this);
        mLinearLayoutManager.setStackFromEnd(true);
        mRecyclerView.setLayoutManager(mLinearLayoutManager);
        PrivateMessagesDetailRecyclerViewAdapter adapter = new PrivateMessagesDetailRecyclerViewAdapter(
                this, mSharedPreferences, getResources().getConfiguration().locale, account, mCustomThemeWrapper);
        mRecyclerView.setAdapter(adapter);

        PrivateMessageViewModel model = new ViewModelProvider(this, new PrivateMessageViewModel.Factory(api, account, peerId))
                .get(PrivateMessageViewModel.class);
        android.widget.Button more = findViewById(R.id.private_message_history);
        more.setTextColor(mCustomThemeWrapper.getColorAccent());
        more.setOnClickListener(v -> model.loadMore());
        model.getRows().observe(this, rows -> {
            boolean atBottom = !mRecyclerView.canScrollVertically(1);
            adapter.submitList(rows, () -> {
                if (atBottom && !rows.isEmpty()) mRecyclerView.scrollToPosition(rows.size() - 1);
            });
            model.readIncoming();
        });
        model.getState().observe(this, state -> {
            boolean error = state == PrivateMessageViewModel.State.ERROR;
            more.setVisibility(state == PrivateMessageViewModel.State.MORE || error ? View.VISIBLE : View.GONE);
            more.setText(error ? R.string.load_messages_failed : R.string.older_private_messages);
        });
        model.getReadError().observe(this, failed -> {
            if (failed) Snackbar.make(mCoordinatorLayout, R.string.message_read_failed, Snackbar.LENGTH_INDEFINITE)
                    .setAction(R.string.retry, v -> model.retryRead()).show();
        });

        SendMessageViewModel sender = new ViewModelProvider(this).get(SendMessageViewModel.class);
        mSendImageView.setOnClickListener(v -> sender.submit(api, peerId, peer, mEditText.getText().toString()));
        sender.getState().observe(this, state -> {
            boolean busy = state == SendMessageViewModel.State.SENDING;
            mEditText.setEnabled(!busy);
            mSendImageView.setEnabled(!busy);
            mSendImageView.setColorFilter(busy ? mSecondaryTextColor : mSendMessageIconColor);
            if (state == SendMessageViewModel.State.SENT) {
                model.addSent(sender.getSent());
                mEditText.setText("");
                sender.acknowledge();
            } else if (state == SendMessageViewModel.State.SEND_ERROR) {
                Snackbar.make(mCoordinatorLayout, R.string.reply_message_failed, Snackbar.LENGTH_LONG).show();
                sender.acknowledge();
            }
        });
    }

    boolean ownsConversation() {
        String owner = getIntent().getStringExtra(EXTRA_ACCOUNT);
        return owner != null && owner.equalsIgnoreCase(mCurrentAccountSharedPreferences.getString(
                SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)) && owner.equalsIgnoreCase(api.getAccountName());
    }

    @Override protected void onResume() {
        super.onResume();
        if (!ownsConversation()) finish();
    }

    public void report(PrivateMessage message) {
        if (message == null || !ownsConversation() || message.getDeleted() || message.sentBy(api.getAccountName())
                || !message.belongsTo(api.getAccountName())
                || message.getCreatorId() != getIntent().getIntExtra(EXTRA_PEER_ID, 0)) return;
        openConversationDialog(message.getId());
    }

    private void openConversationDialog(int messageId) {
        if (ownsConversation() && getSupportFragmentManager().findFragmentByTag("conversation_actions") == null) {
            PrivateMessageActionDialog.newInstance(messageId).show(getSupportFragmentManager(), "conversation_actions");
        }
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, R.id.block_conversation_peer, Menu.NONE, R.string.block_user);
        return true;
    }

    public void delayTransition() {
        TransitionManager.beginDelayedTransition(mRecyclerView, new AutoTransition());
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }

        if (item.getItemId() == R.id.block_conversation_peer) {
            openConversationDialog(0);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected SharedPreferences getDefaultSharedPreferences() {
        return mSharedPreferences;
    }

    @Override
    protected CustomThemeWrapper getCustomThemeWrapper() {
        return mCustomThemeWrapper;
    }

    @Override
    protected void applyCustomTheme() {
        mCoordinatorLayout.setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(mAppBarLayout, null, mToolbar);
        mDivider.setBackgroundColor(mCustomThemeWrapper.getDividerColor());
        mEditText.setTextColor(mCustomThemeWrapper.getPrimaryTextColor());
        mSecondaryTextColor = mCustomThemeWrapper.getSecondaryTextColor();
        mEditText.setHintTextColor(mSecondaryTextColor);
        mEditTextLinearLayout.setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        mSendMessageIconColor = mCustomThemeWrapper.getSendMessageIconColor();
        mSendImageView.setColorFilter(mSendMessageIconColor, android.graphics.PorterDuff.Mode.SRC_IN);
        if (typeface != null) {
            mEditText.setTypeface(typeface);
        }
    }

    @Override
    public void onLongPress() {
        if (mLinearLayoutManager != null) {
            mLinearLayoutManager.scrollToPositionWithOffset(0, 0);
        }
    }

}
