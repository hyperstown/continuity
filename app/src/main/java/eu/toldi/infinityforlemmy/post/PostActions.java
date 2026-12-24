package eu.toldi.infinityforlemmy.post;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.util.Consumer;
import androidx.core.util.Supplier;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import org.greenrobot.eventbus.EventBus;

import java.util.Collections;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.ComposePostActivity;
import eu.toldi.infinityforlemmy.activities.ModerationActivity;
import eu.toldi.infinityforlemmy.activities.PostFilterPreferenceActivity;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.ChangeReport;
import eu.toldi.infinityforlemmy.apis.Changes;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.blocks.BlockDialog;
import eu.toldi.infinityforlemmy.bottomsheetfragments.CopyTextBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.ShareLinkBottomSheetFragment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.ReportDialog;
import eu.toldi.infinityforlemmy.dto.DeletePostDTO;
import eu.toldi.infinityforlemmy.dto.PostVoteDTO;
import eu.toldi.infinityforlemmy.dto.ReadPostDTO;
import eu.toldi.infinityforlemmy.dto.ReportPostDTO;
import eu.toldi.infinityforlemmy.dto.SavePostDTO;
import eu.toldi.infinityforlemmy.events.PostChangedEvent;
import eu.toldi.infinityforlemmy.user.UserTags;
import eu.toldi.infinityforlemmy.user.UserVoteHistory;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import retrofit2.Call;

/**
 * What the user can do with a post, as the account that is signed in. A change shows at once on every screen, see
 * {@link PostChangedEvent}, and is taken back if the instance refuses it.
 */
public final class PostActions {
    // Shared by all screens, so that everything that happens to a post stays in order.
    private static final Changes<Post> CHANGES = new Changes<>(new Changes.Kind<>() {
        @Override
        public int idOf(Post post) {
            return post.getId();
        }

        @Override
        public void show(Post post) {
            EventBus.getDefault().post(new PostChangedEvent(post));
        }
    });

    /** For what the user does not need to know. */
    private static final ApiCall.Listener<Post> NOBODY = new ApiCall.Listener<>() {
        @Override
        public void onSuccess(@Nullable Post answer) {
        }

        @Override
        public void onFailure(LoadFailure failure) {
        }
    };

    @Inject
    @Named("no_oauth")
    RetrofitHolder retrofit;
    @Inject
    @Named("default")
    SharedPreferences settings;
    @Inject
    @Named("current_account")
    SharedPreferences currentAccount;
    @Inject
    @Named("post_history")
    SharedPreferences history;
    @Inject
    RedditDataRoomDatabase database;
    @Inject
    MarkPostAsRead markPostAsRead;
    @Inject
    CustomThemeWrapper theme;

    private final BaseActivity activity;
    private final Supplier<View> page;
    /** The full name, null while signed out. */
    @Nullable
    private final String account;
    @Nullable
    private final String accessToken;

    /** @param page gives the view above which messages with a button appear, or null when it is gone */
    public PostActions(BaseActivity activity, Supplier<View> page) {
        this.activity = activity;
        this.page = page;
        ((Infinity) activity.getApplication()).getAppComponent().inject(this);
        account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
    }

    public boolean isSignedIn() {
        return accessToken != null;
    }

    /** Whether the user wrote the post. */
    public boolean isOwn(Post post) {
        return post.getAuthorNamePrefixed().equals(account);
    }

    public boolean canDownvote() {
        return currentAccount.getBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, true);
    }

    /** Whether the user can do with the post what moderators can, such as commenting on it when it is locked. */
    public boolean canModerate(Post post) {
        return SharedPreferencesUtils.isModerator(currentAccount, post.getSubredditNamePrefixed());
    }

    /** Tells every screen what the instance has just sent about a post. */
    public static void renew(Post post) {
        CHANGES.renew(post.copy());
    }

    /** Counts a comment that the user has just written. Lemmy takes it that they have read the others before. */
    public static void countComment(Post post) {
        make(post, copy -> {
            copy.setNComments(copy.getNComments() + 1);
            copy.setNewComments(0);
        }, listener -> listener.onSuccess(null), NOBODY);
    }

    // Changes

    /** @param effect makes the change to a copy of the post */
    private static void make(Post post, Consumer<Post> effect, Changes.Request<Post> request, ApiCall.Listener<Post> listener) {
        CHANGES.make(post.copy(), before -> {
            Post copy = before.copy();
            effect.accept(copy);
            return copy;
        }, request, listener);
    }

    /** Casts the vote, or takes it back if it was cast before. */
    public void vote(Post post, int vote) {
        if (!checkSignedIn()) {
            return;
        }
        int current = post.getVoteType() == vote ? 0 : vote;
        String owner = UserVoteHistory.enabled(activity) ? UserTags.owner(activity) : "";
        change(post, copy -> copy.setVoteType(current), getApi().postLike(new PostVoteDTO(post.getId(), current, accessToken)), body -> {
            UserVoteHistory.record(activity, owner, "post", post.getId(), body);
            return ParsePost.readAnswer(body);
        }, 0, R.string.vote_failed);
    }

    public void setSaved(Post post, boolean saved) {
        if (!checkSignedIn()) {
            return;
        }
        boolean isWithVote = saved && post.getVoteType() == 0 && settings.getBoolean(SharedPreferencesUtils.UPVOTE_ON_SAVE, false);
        change(post, copy -> copy.setSaved(saved), getApi().postSave(new SavePostDTO(post.getId(), saved, accessToken)), ParsePost::readAnswer,
                saved ? R.string.post_saved_success : R.string.post_unsaved_success,
                saved ? R.string.post_saved_failed : R.string.post_unsaved_failed);
        if (isWithVote) {
            vote(post, 1);
        }
    }

    /** Also works without an account. The device remembers these posts then. */
    public void setHidden(Post post, boolean hidden) {
        setHidden(post, hidden, true);
    }

    private void setHidden(Post post, boolean hidden, boolean offersUndo) {
        int successText = hidden ? R.string.post_hide_success : R.string.post_unhide_success;
        int failureText = hidden ? R.string.post_hide_failed : R.string.post_unhide_failed;
        make(post, copy -> copy.setHidden(hidden),
                listener -> HidePost.setHidden(retrofit.getRetrofit(), settings, account, accessToken, post.getId(), hidden, listener),
                !offersUndo ? new ChangeReport<>(activity, successText, failureText) : new ChangeReport<>(activity, successText, failureText) {
                    @Override
                    public void onSuccess(@Nullable Post answer) {
                        View view = page.get();
                        if (view == null) {
                            super.onSuccess(answer);
                        } else {
                            Snackbar.make(view, successText, Snackbar.LENGTH_LONG)
                                    .setAction(R.string.undo, button -> setHidden(post, !hidden, false)).show();
                        }
                    }
                });
    }

    /** Deletes the post once the user has confirmed it. */
    public void delete(Post post) {
        new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.delete_this_post)
                .setMessage(R.string.are_you_sure)
                .setPositiveButton(R.string.delete, (dialog, which) -> setDeleted(post, true))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public void restore(Post post) {
        setDeleted(post, false);
    }

    private void setDeleted(Post post, boolean deleted) {
        if (!checkSignedIn()) {
            return;
        }
        change(post, copy -> copy.setDeleted(deleted), getApi().postDelete(new DeletePostDTO(post.getId(), deleted, accessToken)),
                ParsePost::readAnswer, deleted ? R.string.delete_post_success : R.string.post_restored,
                deleted ? R.string.delete_post_failed : R.string.post_restore_failed);
    }

    public void setNsfw(Post post, boolean nsfw) {
        if (!checkSignedIn()) {
            return;
        }
        // What is left out stays as it is.
        change(post, copy -> copy.setNSFW(nsfw), getApi().postUpdate(Map.of("post_id", post.getId(), "nsfw", nsfw, "auth", accessToken)),
                ParsePost::readAnswer, nsfw ? R.string.mark_nsfw_success : R.string.unmark_nsfw_success,
                nsfw ? R.string.mark_nsfw_failed : R.string.unmark_nsfw_failed);
    }

    public void setRead(Post post, boolean read) {
        if (!checkSignedIn()) {
            return;
        }
        markPostAsRead.forget(post);
        change(post, copy -> copy.setRead(read),
                getApi().postRead(new ReadPostDTO(Collections.singletonList(post.getId()), read, accessToken)), body -> null,
                0, R.string.mark_read_failed);
    }

    /** Whether the instance may learn which posts the user has seen. */
    public boolean remembersReadPosts() {
        return accessToken != null && history.getBoolean((account == null ? "" : account) + SharedPreferencesUtils.MARK_POSTS_AS_READ_BASE, true);
    }

    /** Remembers that the user has seen the post, unless that is switched off. */
    public void markAsRead(Post post) {
        if (post.isRead() || !remembersReadPosts()) {
            return;
        }
        make(post, copy -> copy.setRead(true), listener -> {
            markPostAsRead.mark(post);
            listener.onSuccess(null);
        }, NOBODY);
    }

    private void change(Post post, Consumer<Post> effect, Call<String> call, ApiCall.Reader<Post> reader, int successText, int failureText) {
        make(post, effect, listener -> ApiCall.start(call, body -> {
            Post answer = reader.read(body);
            if (answer != null && post.isRead()) {
                // The instance may not have been told yet.
                answer.setRead(true);
            }
            return answer;
        }, listener), new ChangeReport<>(activity, successText, failureText));
    }

    // Everything else

    public void report(Post post) {
        if (checkSignedIn()) {
            ReportDialog.show(activity, theme, R.string.report_post,
                    reason -> getApi().postReport(new ReportPostDTO(post.getId(), reason, accessToken)));
        }
    }

    public void blockAuthor(Post post) {
        if (checkSignedIn()) {
            block(Block.of(account, post.getAuthorInfo()));
        }
    }

    public void blockCommunity(Post post) {
        if (checkSignedIn()) {
            block(Block.of(account, post.getCommunityInfo()));
        }
    }

    private void block(Block block) {
        BlockDialog.show(activity, database, retrofit.getRetrofit(), accessToken, block);
    }

    private String getLink(Post post) {
        return settings.getBoolean(SharedPreferencesUtils.SHARE_LINK_ON_LOCAL_INSTANCE, false)
                ? retrofit.getBaseURL() + "/post/" + post.getId() : post.getPermalink();
    }

    public void share(Post post) {
        Bundle arguments = new Bundle();
        arguments.putString(ShareLinkBottomSheetFragment.EXTRA_POST_LINK, getLink(post));
        int type = post.getPostType();
        if (type != Post.TEXT_TYPE) {
            arguments.putInt(ShareLinkBottomSheetFragment.EXTRA_MEDIA_TYPE, type);
            if (type != Post.GALLERY_TYPE) {
                arguments.putString(ShareLinkBottomSheetFragment.EXTRA_MEDIA_LINK,
                        type == Post.VIDEO_TYPE ? post.getVideoDownloadUrl() : post.getUrl());
            }
        }
        ShareLinkBottomSheetFragment sheet = new ShareLinkBottomSheetFragment();
        sheet.setArguments(arguments);
        sheet.show(activity.getSupportFragmentManager(), null);
    }

    public void copyLink(Post post) {
        activity.copyLink(getLink(post));
    }

    public void copyText(Post post) {
        CopyTextBottomSheetFragment.show(activity.getSupportFragmentManager(), post.getSelfTextPlain(), post.getSelfText());
    }

    public void crosspost(Post post) {
        activity.startActivity(ComposePostActivity.crosspost(activity, post));
    }

    public void edit(Post post) {
        activity.startActivity(ComposePostActivity.edit(activity, post));
    }

    public void addToFilter(Post post) {
        activity.startActivity(new Intent(activity, PostFilterPreferenceActivity.class).putExtra(PostFilterPreferenceActivity.EXTRA_POST, post));
    }

    public void moderate(Post post) {
        activity.startActivity(ModerationActivity.forContent(activity, "post", post.getId(), post.getPermalink()));
    }

    private LemmyAPI getApi() {
        return retrofit.getRetrofit().create(LemmyAPI.class);
    }

    private boolean checkSignedIn() {
        if (accessToken == null) {
            Toast.makeText(activity, R.string.login_first, Toast.LENGTH_SHORT).show();
        }
        return accessToken != null;
    }
}
