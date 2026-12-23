package eu.toldi.infinityforlemmy.adapters;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Spanned;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
import androidx.core.util.Consumer;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;

import java.util.List;
import java.util.Locale;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity;
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity;
import eu.toldi.infinityforlemmy.bottomsheetfragments.CommentMoreBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.comment.CommentActions;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemCommentBinding;
import eu.toldi.infinityforlemmy.markdown.MarkdownUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.Markwon;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.core.MarkwonTheme;

/** Comments outside their posts: somebody's, saved ones, voted ones or the results of a search. */
public class CommentsListingRecyclerViewAdapter extends ListingAdapter<Comment, CommentsListingRecyclerViewAdapter.CommentViewHolder> {
    private static final DiffUtil.ItemCallback<Comment> DIFFERENCES = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull Comment comment, @NonNull Comment newer) {
            return comment.getId() == newer.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull Comment comment, @NonNull Comment newer) {
            return comment.isUpToDate(newer);
        }
    };

    private final CommentActions actions;
    @Nullable
    private final String accessToken;
    @Nullable
    private final String accountName;
    private final boolean showAuthors;
    private final boolean canDownvote;
    private final Markwon markwon;
    private final Locale locale;
    private final boolean showElapsedTime;
    private final String timeFormat;
    private final boolean showDivider;
    private final boolean showAbsoluteVotes;
    private final boolean voteButtonsOnTheRight;

    /** @param showAuthors whether the comments are by several people */
    public CommentsListingRecyclerViewAdapter(BaseActivity activity, CustomThemeWrapper theme, SharedPreferences preferences,
                                              CommentActions actions, @Nullable String accessToken, @Nullable String accountName,
                                              boolean canDownvote, boolean showAuthors, Runnable retryLoadingMore) {
        super(DIFFERENCES, activity, theme, R.string.load_comments_failed, retryLoadingMore);
        this.actions = actions;
        this.accessToken = accessToken;
        this.accountName = accountName;
        this.canDownvote = canDownvote;
        this.showAuthors = showAuthors;
        locale = activity.getResources().getConfiguration().locale;
        showElapsedTime = preferences.getBoolean(SharedPreferencesUtils.SHOW_ELAPSED_TIME_KEY, false);
        timeFormat = preferences.getString(SharedPreferencesUtils.TIME_FORMAT_KEY, SharedPreferencesUtils.TIME_FORMAT_DEFAULT_VALUE);
        showDivider = preferences.getBoolean(SharedPreferencesUtils.SHOW_COMMENT_DIVIDER, false);
        showAbsoluteVotes = preferences.getBoolean(SharedPreferencesUtils.SHOW_ABSOLUTE_NUMBER_OF_VOTES, true);
        voteButtonsOnTheRight = preferences.getBoolean(SharedPreferencesUtils.VOTE_BUTTONS_ON_THE_RIGHT_KEY, false);
        int textColor = theme.getCommentColor();
        markwon = MarkdownUtils.createFullRedditMarkwon(activity, new AbstractMarkwonPlugin() {
                    @Override
                    public void beforeSetText(@NonNull TextView textView, @NonNull Spanned markdown) {
                        if (activity.contentTypeface != null) {
                            textView.setTypeface(activity.contentTypeface);
                        }
                        textView.setTextColor(textColor);
                        textView.setHighlightColor(Color.TRANSPARENT);
                    }

                    @Override
                    public void configureConfiguration(@NonNull MarkwonConfiguration.Builder builder) {
                        builder.linkResolver((view, link) -> activity.startActivity(
                                new Intent(activity, LinkResolverActivity.class).setData(Uri.parse(link))));
                    }

                    @Override
                    public void configureTheme(@NonNull MarkwonTheme.Builder builder) {
                        builder.linkColor(theme.getLinkColor());
                    }
                }, textColor, textColor | 0xFF000000, Glide.with(activity.getApplication()), (textView, url) -> {
                    if (!activity.isDestroyed() && !activity.isFinishing()) {
                        UrlMenuBottomSheetFragment.newInstance(url).show(activity.getSupportFragmentManager(), null);
                    }
                    return true;
                }, preferences.getBoolean(SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW, false),
                preferences.getBoolean(SharedPreferencesUtils.COMMENT_IMAGES_AS_LINKS, false));
    }

    /** Shows the new state of a comment, if it is in this list. */
    public void update(Comment newer) {
        List<Comment> comments = getCurrentList();
        for (int i = 0; comments != null && i < comments.size(); i++) {
            Comment comment = comments.get(i);
            if (comment != null && comment.getId() == newer.getId()) {
                comment.update(newer);
                notifyItemChanged(i);
            }
        }
    }

    public void runSwipeAction(RecyclerView.ViewHolder holder, int action) {
        ItemCommentBinding binding = ((CommentViewHolder) holder).binding;
        if (action == SharedPreferencesUtils.SWIPE_ACITON_UPVOTE) {
            binding.upvoteButtonItemPostComment.performClick();
        } else if (action == SharedPreferencesUtils.SWIPE_ACITON_DOWNVOTE && canDownvote) {
            binding.downvoteButtonItemPostComment.performClick();
        }
    }

    @Override
    protected CommentViewHolder createItem(LayoutInflater inflater, ViewGroup parent) {
        return new CommentViewHolder(ItemCommentBinding.inflate(inflater, parent, false));
    }

    @Override
    protected void bindItem(CommentViewHolder holder, Comment comment) {
        ItemCommentBinding binding = holder.binding;
        binding.authorTextViewItemPostComment.setText(comment.getCommunityQualifiedName());
        binding.authorFlairTextViewItemPostComment.setText(comment.getAuthorQualifiedName());
        binding.postTitleTextViewItemPostComment.setText(comment.getPostTitle());
        binding.editedTextViewItemPostComment.setVisibility(comment.isEdited() ? View.VISIBLE : View.GONE);
        binding.commentTimeTextViewItemPostComment.setText(showElapsedTime
                ? Utils.getElapsedTime(activity, comment.getCommentTimeMillis())
                : Utils.getFormattedTime(locale, comment.getCommentTimeMillis(), timeFormat));

        String text = comment.isRemoved() ? "*" + activity.getString(R.string.removed_by_moderator) + "*"
                : comment.isDeleted() ? "*" + activity.getString(R.string.deleted_by_creator) + "*"
                : comment.getCommentMarkdown();
        markwon.setMarkdown(binding.commentMarkdownViewItemPostComment, text);
        // Links still work, but a tap next to them belongs to the whole row.
        binding.commentMarkdownViewItemPostComment.setClickable(false);
        binding.commentMarkdownViewItemPostComment.setLongClickable(false);

        int plain = theme.getCommentIconAndInfoColor();
        boolean isUpvoted = comment.getVoteType() == Comment.VOTE_TYPE_UPVOTE;
        boolean isDownvoted = comment.getVoteType() == Comment.VOTE_TYPE_DOWNVOTE;
        showButton(binding.upvoteButtonItemPostComment, isUpvoted ? R.drawable.ic_upvote_filled_24dp : R.drawable.ic_upvote_24dp,
                isUpvoted ? theme.getUpvoted() : plain);
        showButton(binding.downvoteButtonItemPostComment, isDownvoted ? R.drawable.ic_downvote_filled_24dp : R.drawable.ic_downvote_24dp,
                isDownvoted ? theme.getDownvoted() : plain);
        binding.scoreTextViewItemPostComment.setText(Utils.getNVotes(showAbsoluteVotes, comment.getScore() + comment.getVoteType()));
        binding.scoreTextViewItemPostComment.setTextColor(isUpvoted ? theme.getUpvoted() : isDownvoted ? theme.getDownvoted() : plain);
        showButton(binding.saveButtonItemPostComment, comment.isSaved() ? R.drawable.ic_bookmark_grey_24dp : R.drawable.ic_bookmark_border_grey_24dp, plain);
    }

    private static void showButton(MaterialButton button, int icon, int color) {
        button.setIconResource(icon);
        button.setIconTint(ColorStateList.valueOf(color));
    }

    /** Puts the vote buttons behind the other ones. */
    private static void moveVoteButtonsToTheRight(ItemCommentBinding binding) {
        ConstraintLayout row = binding.bottomConstraintLayoutItemPostComment;
        View[] order = {binding.replyButtonItemPostComment, binding.saveButtonItemPostComment, binding.expandButtonItemPostComment,
                binding.moreButtonItemPostComment, binding.placeholderItemPostComment, binding.upvoteButtonItemPostComment,
                binding.scoreTextViewItemPostComment, binding.downvoteButtonItemPostComment};
        ConstraintSet constraints = new ConstraintSet();
        constraints.clone(row);
        for (View view : order) {
            constraints.clear(view.getId(), ConstraintSet.START);
            constraints.clear(view.getId(), ConstraintSet.END);
        }
        for (int i = 0; i < order.length; i++) {
            int id = order[i].getId();
            if (i == 0) {
                constraints.connect(id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START);
            } else {
                constraints.connect(id, ConstraintSet.START, order[i - 1].getId(), ConstraintSet.END);
            }
            if (i == order.length - 1) {
                constraints.connect(id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END);
            } else {
                constraints.connect(id, ConstraintSet.END, order[i + 1].getId(), ConstraintSet.START);
            }
        }
        constraints.applyTo(row);
    }

    public final class CommentViewHolder extends RecyclerView.ViewHolder {
        private final ItemCommentBinding binding;

        private CommentViewHolder(ItemCommentBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            TextView community = binding.authorTextViewItemPostComment;
            TextView author = binding.authorFlairTextViewItemPostComment;
            TextView postTitle = binding.postTitleTextViewItemPostComment;

            binding.verticalBlockIndentationItemComment.setVisibility(View.GONE);
            binding.replyButtonItemPostComment.setVisibility(View.GONE);
            binding.downvoteButtonItemPostComment.setVisibility(canDownvote ? View.VISIBLE : View.GONE);
            binding.dividerItemComment.setVisibility(showDivider ? View.VISIBLE : View.GONE);
            author.setVisibility(showAuthors ? View.VISIBLE : View.GONE);
            postTitle.setVisibility(View.VISIBLE);
            ((ConstraintLayout.LayoutParams) community.getLayoutParams()).setMarginStart(0);
            ((ConstraintLayout.LayoutParams) author.getLayoutParams()).setMarginStart(0);
            binding.linearLayoutItemComment.getLayoutTransition().setAnimateParentHierarchy(false);
            if (voteButtonsOnTheRight) {
                moveVoteButtonsToTheRight(binding);
            }

            if (activity.typeface != null) {
                for (TextView view : new TextView[]{community, author, binding.commentTimeTextViewItemPostComment,
                        binding.editedTextViewItemPostComment, binding.scoreTextViewItemPostComment}) {
                    view.setTypeface(activity.typeface);
                }
            }
            if (activity.titleTypeface != null) {
                postTitle.setTypeface(activity.titleTypeface, Typeface.BOLD);
            }
            itemView.setBackgroundColor(theme.getCommentBackgroundColor());
            binding.dividerItemComment.setBackgroundColor(theme.getDividerColor());
            community.setTextColor(theme.getSubreddit());
            author.setTextColor(theme.getUsername());
            postTitle.setTextColor(theme.getPrimaryTextColor());
            binding.commentTimeTextViewItemPostComment.setTextColor(theme.getSecondaryTextColor());
            binding.editedTextViewItemPostComment.setTextColor(theme.getSecondaryTextColor());
            binding.moreButtonItemPostComment.setIconTint(ColorStateList.valueOf(theme.getCommentIconAndInfoColor()));

            onTap(community, comment -> activity.startActivity(
                    ViewSubredditDetailActivity.intent(activity, comment.getCommunityQualifiedName())));
            onTap(author, comment -> activity.startActivity(
                    ViewUserDetailActivity.intent(activity, comment.getAuthorQualifiedName())));
            onTap(itemView, comment -> activity.startActivity(new Intent(activity, ViewPostDetailActivity.class)
                    .putExtra(ViewPostDetailActivity.EXTRA_POST_ID, comment.getPostId())
                    .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID, comment.getId())
                    .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_PARENT_ID, comment.getParentId())));
            onTap(binding.upvoteButtonItemPostComment, comment -> actions.vote(comment, Comment.VOTE_TYPE_UPVOTE));
            onTap(binding.scoreTextViewItemPostComment, comment -> actions.vote(comment, Comment.VOTE_TYPE_UPVOTE));
            onTap(binding.downvoteButtonItemPostComment, comment -> actions.vote(comment, Comment.VOTE_TYPE_DOWNVOTE));
            onTap(binding.saveButtonItemPostComment, comment -> actions.save(comment, !comment.isSaved()));
            onTap(binding.moreButtonItemPostComment, comment -> {
                Bundle arguments = new Bundle();
                arguments.putBoolean(CommentMoreBottomSheetFragment.EXTRA_EDIT_AND_DELETE_AVAILABLE, comment.isBy(accountName));
                arguments.putString(CommentMoreBottomSheetFragment.EXTRA_ACCESS_TOKEN, accessToken);
                arguments.putParcelable(CommentMoreBottomSheetFragment.EXTRA_COMMENT, comment);
                CommentMoreBottomSheetFragment menu = new CommentMoreBottomSheetFragment();
                menu.setArguments(arguments);
                menu.show(activity.getSupportFragmentManager(), menu.getTag());
            });
        }

        private void onTap(View view, Consumer<Comment> action) {
            view.setOnClickListener(tapped -> {
                int position = getBindingAdapterPosition();
                Comment comment = position < 0 ? null : getItem(position);
                if (comment != null) {
                    action.accept(comment);
                }
            });
        }
    }
}
