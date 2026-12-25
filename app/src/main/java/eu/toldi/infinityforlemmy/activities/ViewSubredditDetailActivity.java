package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.BitmapImageViewTarget;
import com.evernote.android.state.State;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.community.CommunityStatistics;
import eu.toldi.infinityforlemmy.databinding.ActivityViewSubredditDetailBinding;
import eu.toldi.infinityforlemmy.filter.PostFilter;
import eu.toldi.infinityforlemmy.fragments.ListPage;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.fragments.SidebarFragment;
import eu.toldi.infinityforlemmy.groups.CommunityGroup;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.shortcut.ShortcutManager;
import eu.toldi.infinityforlemmy.subreddit.CommunitySource;
import eu.toldi.infinityforlemmy.subreddit.CommunitySubscription;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import jp.wasabeef.glide.transformations.RoundedCornersTransformation;

/** A community: its posts, and what it says about itself. */
public class ViewSubredditDetailActivity extends HeaderFeedActivity {

    /** Shortcuts on home screens hold this too, so it must not change. */
    private static final String EXTRA_COMMUNITY_FULL_NAME = "ECFNK";

    @State
    boolean nsfwWarningDismissed;

    private ActivityViewSubredditDetailBinding binding;
    private LoadingViewModel<SubredditData> communityViewModel;
    /** What the instance answered; null until then. */
    @Nullable
    private SubredditData community;
    private boolean isNsfw;
    private AlertDialog nsfwWarning;
    /** As it is shown; null until then. */
    @Nullable
    private Bitmap icon;

    private final ActivityResultLauncher<Intent> pickGroup = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    addToGroup(result.getData().getStringExtra(GroupSelectionActivity.EXTRA_RETURN_ID));
                }
            });

    /** @param fullName for example android@lemmy.world; a name without a host is one of the current instance */
    public static Intent intent(Context context, String fullName) {
        return new Intent(context, ViewSubredditDetailActivity.class).putExtra(EXTRA_COMMUNITY_FULL_NAME, fullName);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        binding = ActivityViewSubredditDetailBinding.inflate(getLayoutInflater());
        showScreen(binding.getRoot());

        fullName = addOwnHost(getIntent().getStringExtra(EXTRA_COMMUNITY_FULL_NAME));
        showNames(LemmyUtils.splitFullName(fullName)[0], fullName);
        communityViewModel = LoadingViewModel.of(this, mExecutor, new CommunitySource(mRedditDataRoomDatabase,
                mRetrofit.getRetrofit(), mAccessToken, mAccountName, fullName));
        communityViewModel.getData().observe(this, this::showCommunity);
        communityViewModel.getFailure().observe(this, failure -> {
            if (failure != null) {
                showMessage(getString(R.string.cannot_fetch_community_info) + "\n" + failure.describe(this),
                        view -> communityViewModel.refresh());
            }
        });
        showPages(position -> position == 0 ? PostFragment.newInstance(PostFeed.community(fullName)) : new SidebarFragment(),
                R.string.posts, R.string.about);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (nsfwWarning != null) {
            nsfwWarning.dismiss();
        }
    }

    @Override
    protected void applyCustomTheme() {
        super.applyCustomTheme();
        binding.titleTextView.setTextColor(mCustomThemeWrapper.getSubreddit());
        binding.subscribeChip.setTextColor(mCustomThemeWrapper.getChipTextColor());
        if (typeface != null) {
            binding.subscribeChip.setTypeface(typeface);
        }
    }

    /** The community of this screen, for its fragments too. */
    public LoadingViewModel<SubredditData> getCommunityViewModel() {
        return communityViewModel;
    }

    /** Shows the copy on this device, and then the instance's answer: only that one can be changed. */
    private void showCommunity(SubredditData data) {
        if (data.getSubscription() != null) {
            community = data;
            showSubscription();
            invalidateOptionsMenu();
        }
        fullName = data.getFullName();
        showNames(data.getTitle(), fullName);
        showWhetherNsfw(data.isNSFW());

        openWhenTapped(binding.bannerImageView, data.getBannerUrl(), "-banner.jpg", R.string.account_settings_banner);
        if (!data.getBannerUrl().isEmpty()) {
            Glide.with(this).load(data.getBannerUrl()).into(binding.bannerImageView);
        }
        openWhenTapped(binding.iconGifImageView, data.getIconUrl(), "-icon.jpg", R.string.community_editor_icon);
        RequestOptions round = RequestOptions.bitmapTransform(new RoundedCornersTransformation(216, 0));
        RequestBuilder<Bitmap> defaultIcon = Glide.with(this).asBitmap().load(R.drawable.subreddit_default_icon).apply(round);
        (data.getIconUrl().isEmpty() ? defaultIcon
                : Glide.with(this).asBitmap().load(data.getIconUrl()).apply(round).error(defaultIcon))
                .into(new BitmapImageViewTarget(binding.iconGifImageView) {
                    @Override
                    protected void setResource(@Nullable Bitmap resource) {
                        super.setResource(resource);
                        icon = resource;
                    }
                });

        if (data.getCommunityStats() != null && mSharedPreferences.getBoolean(SharedPreferencesUtils.SHOW_STATISTICS, true)) {
            CommunityStatistics.show(data.getCommunityStats(), binding.statistics);
            binding.statistics.getRoot().setVisibility(View.VISIBLE);
        }
    }

    private void showWhetherNsfw(boolean nsfw) {
        if (isNsfw != nsfw) {
            isNsfw = nsfw;
            // This can be the reason why there are no posts.
            ListPage posts = getPage(0);
            if (posts != null) {
                ((PostFragment) posts).updateInfo();
            }
        }
        if (!nsfw || isNsfwAllowed() || nsfwWarningDismissed || nsfwWarning != null) {
            return;
        }
        nsfwWarning = new MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.warning)
                .setMessage(R.string.this_is_a_nsfw_community)
                .setPositiveButton(R.string.leave, (dialog, which) -> finish())
                .setNegativeButton(R.string.dismiss, (dialog, which) -> nsfwWarningDismissed = true)
                .setOnCancelListener(dialog -> nsfwWarningDismissed = true)
                .show();
    }

    @Override
    public boolean isNsfwCommunity() {
        return isNsfw;
    }

    private void showSubscription() {
        CommunitySubscription.State state = community.getSubscription();
        boolean subscribed = state != CommunitySubscription.State.NOT_SUBSCRIBED;
        binding.subscribeChip.setText(state == CommunitySubscription.State.PENDING ? R.string.subscription_pending
                : subscribed ? R.string.unsubscribe : R.string.subscribe);
        binding.subscribeChip.setChipBackgroundColor(ColorStateList.valueOf(
                subscribed ? mCustomThemeWrapper.getSubscribed() : mCustomThemeWrapper.getUnsubscribed()));
        binding.subscribeChip.setOnClickListener(view -> changeSubscription(!subscribed));
        binding.subscribeChip.setEnabled(true);
        binding.subscribeChip.setVisibility(View.VISIBLE);
    }

    private void changeSubscription(boolean subscribe) {
        binding.subscribeChip.setEnabled(false);
        CommunitySubscription.change(mExecutor, mRedditDataRoomDatabase, mRetrofit.getRetrofit(), mAccessToken,
                mAccountName, community, subscribe, new CommunitySubscription.Listener() {
                    @Override
                    public void onChanged(CommunitySubscription.State state) {
                        community.setSubscription(state);
                        communityViewModel.show(community);
                        showMessage(getString(state == CommunitySubscription.State.PENDING ? R.string.subscription_pending
                                : subscribe ? R.string.subscribed : R.string.unsubscribed), null);
                    }

                    @Override
                    public void onFailed(LoadFailure failure) {
                        binding.subscribeChip.setEnabled(true);
                        showMessage(getString(subscribe ? R.string.subscribe_failed : R.string.unsubscribe_failed)
                                + "\n" + failure.describe(ViewSubredditDetailActivity.this), null);
                    }
                });
    }

    private void addToGroup(String groupId) {
        String owner = mAccountName == null ? "-" : mAccountName;
        mExecutor.execute(() -> {
            CommunityGroup group = mRedditDataRoomDatabase.communityGroupDao().add(owner, groupId, fullName);
            if (group != null) {
                runOnUiThread(() -> showMessage(
                        getString(R.string.add_community_or_user_to_multireddit_success, fullName, group.name), null));
            }
        });
    }

    @Override
    protected void onBlockChanged(boolean isBlocked) {
        community.setBlocked(isBlocked);
        if (isBlocked) {
            // Lemmy also ends the subscription.
            community.setSubscription(CommunitySubscription.State.NOT_SUBSCRIBED);
        }
        communityViewModel.show(community);
    }

    @Override
    protected void refresh() {
        super.refresh();
        communityViewModel.refresh();
    }

    @NonNull
    @Override
    protected Intent getSearchIntent() {
        return super.getSearchIntent().putExtra(SearchActivity.EXTRA_COMMUNITY_FULL_NAME, fullName);
    }

    @Override
    protected String getCommunityForNewPosts() {
        return fullName;
    }

    private boolean isModerator() {
        if (community == null || mAccountName == null) {
            return false;
        }
        for (BasicUserInfo moderator : community.getModerators()) {
            if (mAccountName.equalsIgnoreCase(moderator.getQualifiedName())) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected int getMenu() {
        return R.menu.view_subreddit_detail_activity;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        super.onCreateOptionsMenu(menu);
        menu.findItem(R.id.block_community).setVisible(community != null && !community.isBlocked());
        menu.findItem(R.id.unblock_community).setVisible(community != null && community.isBlocked());
        menu.findItem(R.id.view_instance).setVisible(community != null);
        menu.findItem(R.id.open_moderation).setVisible(community != null);
        menu.findItem(R.id.edit_community).setVisible(isModerator());
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.block_community) {
            if (requireAccount()) {
                askToBlock(R.string.block_community, Block.of(mAccountName, community));
            }
        } else if (itemId == R.id.unblock_community) {
            setBlocked(Block.of(mAccountName, community), false);
        } else if (itemId == R.id.add_community_to_group) {
            pickGroup.launch(new Intent(this, GroupSelectionActivity.class));
        } else if (itemId == R.id.action_add_to_post_filter) {
            PostFilter additions = new PostFilter();
            additions.excludedCommunities = fullName;
            startActivity(FiltersActivity.add(this, additions));
        } else if (itemId == R.id.action_add_to_home_screen) {
            ShortcutManager.requestPinShortcut(this, fullName, icon != null ? icon
                    : BitmapFactory.decodeResource(getResources(), R.drawable.subreddit_default_icon));
        } else if (itemId == R.id.action_share) {
            share("/c/" + fullName);
        } else if (itemId == R.id.view_instance) {
            startActivity(InstanceInfoActivity.intent(this, LemmyUtils.host(community.getActorId()), community.getInstanceId()));
        } else if (itemId == R.id.open_moderation) {
            startActivity(ModerationActivity.forCommunity(this, community.getId(), fullName));
        } else if (itemId == R.id.edit_community) {
            startActivity(CommunityEditorActivity.edit(this, community.getId()));
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }
}
