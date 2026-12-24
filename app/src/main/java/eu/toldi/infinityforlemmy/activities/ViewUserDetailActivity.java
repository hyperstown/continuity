package eu.toldi.infinityforlemmy.activities;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.browser.customtabs.CustomTabsIntent;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.bottomsheetfragments.CopyTextBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment;
import eu.toldi.infinityforlemmy.databinding.ActivityViewUserDetailBinding;
import eu.toldi.infinityforlemmy.fragments.CommentsListingFragment;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.markdown.MarkdownUtils;
import eu.toldi.infinityforlemmy.moderation.AdminActions;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.user.UserData;
import eu.toldi.infinityforlemmy.user.UserSource;
import eu.toldi.infinityforlemmy.user.UserTags;
import eu.toldi.infinityforlemmy.user.UserVoteHistory;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.Markwon;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.core.MarkwonTheme;
import jp.wasabeef.glide.transformations.RoundedCornersTransformation;
import okhttp3.HttpUrl;

/** A person: their posts and comments, and what they say about themselves. */
public class ViewUserDetailActivity extends HeaderFeedActivity {

    private static final String EXTRA_USER_FULL_NAME = "EQUNK";

    private ActivityViewUserDetailBinding binding;
    private Markwon markwon;
    private LoadingViewModel<UserData> userViewModel;
    /** What the instance answered; null until then. */
    @Nullable
    private UserData user;
    private boolean isBlocked;

    private final ActivityResultLauncher<Intent> editProfile = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> userViewModel.refresh());

    /** @param fullName for example dessalines@lemmy.ml; a name without a host is one of the current instance */
    public static Intent intent(Context context, String fullName) {
        return new Intent(context, ViewUserDetailActivity.class).putExtra(EXTRA_USER_FULL_NAME, fullName);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        setTransparentStatusBarAfterToolbarCollapsed();
        super.onCreate(savedInstanceState);
        binding = ActivityViewUserDetailBinding.inflate(getLayoutInflater());
        showScreen(binding.getRoot());

        fullName = addOwnHost(getIntent().getStringExtra(EXTRA_USER_FULL_NAME));
        showName(LemmyUtils.splitFullName(fullName)[0]);
        markwon = createMarkwon();
        userViewModel = LoadingViewModel.of(this, mExecutor, new UserSource(mRedditDataRoomDatabase,
                mRetrofit.getRetrofit(), mAccessToken, fullName));
        userViewModel.getData().observe(this, this::showUser);
        userViewModel.isLoading().observe(this, isLoading -> binding.progressBar.setVisibility(
                isLoading && userViewModel.getData().getValue() == null ? View.VISIBLE : View.GONE));
        userViewModel.getFailure().observe(this, failure -> {
            if (failure != null) {
                showMessage(getString(R.string.cannot_fetch_user_info) + "\n" + failure.describe(this),
                        view -> userViewModel.refresh());
            }
        });
        if (mAccountName != null) {
            mRedditDataRoomDatabase.blockDao().isBlocked(mAccountName, Block.Kind.USER, fullName).observe(this, blocked -> {
                isBlocked = blocked;
                invalidateOptionsMenu();
            });
        }
        showPages(position -> position == 0 ? PostFragment.newInstance(PostFeed.person(fullName, PostFeed.SUBMITTED))
                : createComments(), R.string.posts, R.string.comments);
    }

    private Fragment createComments() {
        Bundle arguments = new Bundle();
        arguments.putString(CommentsListingFragment.EXTRA_USERNAME, fullName);
        Fragment comments = new CommentsListingFragment();
        comments.setArguments(arguments);
        return comments;
    }

    private Markwon createMarkwon() {
        return MarkdownUtils.createDescriptionMarkwon(this, new AbstractMarkwonPlugin() {
            @Override
            public void configureConfiguration(@NonNull MarkwonConfiguration.Builder builder) {
                builder.linkResolver((view, link) -> startActivity(
                        new Intent(ViewUserDetailActivity.this, LinkResolverActivity.class).setData(Uri.parse(link))));
            }

            @Override
            public void configureTheme(@NonNull MarkwonTheme.Builder builder) {
                builder.linkColor(mCustomThemeWrapper.getLinkColor());
            }
        }, (textView, url) -> {
            UrlMenuBottomSheetFragment.newInstance(url).show(getSupportFragmentManager(), null);
            return true;
        }, mSharedPreferences.getBoolean(SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW, false));
    }

    @Override
    protected void applyCustomTheme() {
        super.applyCustomTheme();
        binding.titleTextView.setTextColor(mCustomThemeWrapper.getUsername());
        binding.badgesTextView.setTextColor(mCustomThemeWrapper.getSecondaryTextColor());
        binding.descriptionTextView.setTextColor(mCustomThemeWrapper.getPrimaryTextColor());
        if (typeface != null) {
            binding.badgesTextView.setTypeface(typeface);
        }
        if (contentTypeface != null) {
            binding.descriptionTextView.setTypeface(contentTypeface);
        }
    }

    private void showName(String shownName) {
        showNames(shownName, UserTags.display(this, fullName, fullName));
    }

    /** Shows the copy on this device, and then the instance's answer. */
    private void showUser(UserData data) {
        binding.progressBar.setVisibility(View.GONE);
        fullName = data.getFullName();
        showName(data.getShownName());
        openWhenTapped(binding.bannerImageView, data.getBanner(), "-banner.jpg");
        if (!data.getBanner().isEmpty()) {
            Glide.with(this).load(data.getBanner()).into(binding.bannerImageView);
        }
        openWhenTapped(binding.iconGifImageView, data.getIconUrl(), "-icon.jpg");
        RequestOptions round = RequestOptions.bitmapTransform(new RoundedCornersTransformation(216, 0));
        RequestBuilder<Drawable> defaultIcon = Glide.with(this).load(R.drawable.subreddit_default_icon).apply(round);
        (data.getIconUrl().isEmpty() ? defaultIcon : Glide.with(this).load(data.getIconUrl()).apply(round).error(defaultIcon))
                .into(binding.iconGifImageView);

        if (data.getStats() == null) {
            return;
        }
        user = data;
        invalidateOptionsMenu();
        showBadges(data);
        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.SHOW_STATISTICS, true)) {
            binding.statistics.setVisibility(View.VISIBLE);
            binding.postCountTextView.setText(getString(R.string.post_count_detail, data.getStats().getPostCount()));
            binding.commentCountTextView.setText(getString(R.string.comment_count_detail, data.getStats().getCommentCount()));
            binding.cakeDayTextView.setText(getString(R.string.profile_joined, DateFormat.getDateInstance(DateFormat.LONG)
                    .format(new Date(LemmyUtils.dateStringToMills(data.getPublished())))));
        }
        binding.descriptionTextView.setVisibility(data.getBio().isEmpty() ? View.GONE : View.VISIBLE);
        markwon.setMarkdown(binding.descriptionTextView, data.getBio());
        binding.descriptionTextView.setOnLongClickListener(view -> {
            if (!binding.descriptionTextView.hasSelection()) {
                CopyTextBottomSheetFragment.show(getSupportFragmentManager(), data.getBio(), null);
            }
            return true;
        });
    }

    private void showBadges(UserData data) {
        List<String> badges = new ArrayList<>();
        if (data.isAdmin()) {
            badges.add(getString(R.string.badge_admin));
        }
        if (data.isBotAccount()) {
            badges.add(getString(R.string.badge_bot));
        }
        if (data.isBanned()) {
            badges.add(getString(R.string.badge_banned));
        }
        if (data.isDeleted()) {
            badges.add(getString(R.string.badge_deleted));
        }
        binding.badgesTextView.setText(TextUtils.join(" · ", badges));
        binding.badgesTextView.setVisibility(badges.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void refresh() {
        super.refresh();
        userViewModel.refresh();
    }

    @NonNull
    @Override
    protected Intent getSearchIntent() {
        Intent search = super.getSearchIntent();
        return user == null ? search : search.putExtra(SearchActivity.EXTRA_USER_FULL_NAME, fullName)
                .putExtra(SearchActivity.EXTRA_USER_ID, user.getId());
    }

    @Override
    protected int getMenu() {
        return R.menu.view_user_detail_activity;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        super.onCreateOptionsMenu(menu);
        boolean isOwn = fullName.equalsIgnoreCase(mAccountName);
        menu.findItem(R.id.account_settings).setVisible(isOwn);
        menu.findItem(R.id.action_send_private_message).setVisible(!isOwn);
        menu.findItem(R.id.action_block_user).setVisible(!isOwn && user != null && !isBlocked);
        menu.findItem(R.id.action_unblock_user).setVisible(!isOwn && user != null && isBlocked);
        menu.findItem(R.id.view_instance).setVisible(user != null);
        menu.findItem(R.id.open_original_profile).setVisible(user != null);
        menu.findItem(R.id.administer_user).setVisible(!isOwn && user != null && mAccessToken != null
                && mCurrentAccountSharedPreferences.getBoolean(SharedPreferencesUtils.ACCOUNT_IS_ADMIN, false));
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.account_settings) {
            editProfile.launch(new Intent(this, AccountSettingsActivity.class));
        } else if (itemId == R.id.action_send_private_message) {
            if (requireAccount()) {
                startActivity(new Intent(this, SendPrivateMessageActivity.class)
                        .putExtra(SendPrivateMessageActivity.EXTRA_RECIPIENT_HANDLE, fullName)
                        .putExtra(ViewPrivateMessagesActivity.EXTRA_ACCOUNT, mAccountName));
            }
        } else if (itemId == R.id.action_block_user) {
            if (requireAccount()) {
                askToBlock(R.string.block_user, Block.of(mAccountName, user));
            }
        } else if (itemId == R.id.action_unblock_user) {
            setBlocked(Block.of(mAccountName, user), false);
        } else if (itemId == R.id.edit_user_tag) {
            editUserTag();
        } else if (itemId == R.id.action_add_to_post_filter) {
            startActivity(new Intent(this, PostFilterPreferenceActivity.class)
                    .putExtra(PostFilterPreferenceActivity.EXTRA_USER_NAME, LemmyUtils.splitFullName(fullName)[0]));
        } else if (itemId == R.id.action_share) {
            share("/u/" + fullName);
        } else if (itemId == R.id.open_original_profile) {
            openOriginalProfile();
        } else if (itemId == R.id.view_instance) {
            startActivity(InstanceInfoActivity.intent(this, LemmyUtils.host(user.getActorId()), user.getInstanceId()));
        } else if (itemId == R.id.administer_user) {
            AdminActions.show(this, mRetrofit.getRetrofit(), user.getId(), fullName, user.isBanned(), user.isAdmin(),
                    userViewModel::refresh);
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    private void openOriginalProfile() {
        HttpUrl address = HttpUrl.parse(user.getActorId());
        if (address == null) {
            return;
        }
        try {
            new CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(address.toString()));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show();
        }
    }

    private void editUserTag() {
        String owner = UserTags.owner(this);
        View form = getLayoutInflater().inflate(R.layout.dialog_user_tag, null);
        EditText text = form.findViewById(R.id.user_tag_text);
        text.setText(UserTags.label(this, owner, fullName));
        Spinner palette = form.findViewById(R.id.user_tag_color);
        int[] colors = getResources().getIntArray(R.array.user_tag_colors);
        int current = UserTags.color(this, owner, fullName);
        for (int i = 0; i < colors.length; i++) {
            if (colors[i] == current) {
                palette.setSelection(i);
            }
        }
        TextView votes = form.findViewById(R.id.user_tag_votes);
        if (!owner.isEmpty() && UserVoteHistory.enabled(this)) {
            UserVoteHistory.count(this, owner, fullName, (up, down) -> {
                votes.setText(getString(R.string.user_votes_received, up, down));
                votes.setVisibility(View.VISIBLE);
            });
        }
        new MaterialAlertDialogBuilder(this).setTitle(fullName)
                .setView(form).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    UserTags.save(this, owner, fullName, text.getText().toString(), colors[palette.getSelectedItemPosition()]);
                    binding.fullNameTextView.setText(UserTags.display(this, fullName, fullName));
                }).show();
    }
}
