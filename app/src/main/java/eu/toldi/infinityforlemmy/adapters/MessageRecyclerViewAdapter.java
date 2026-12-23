package eu.toldi.infinityforlemmy.adapters;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemMessageBinding;
import eu.toldi.infinityforlemmy.markdown.MarkdownUtils;
import eu.toldi.infinityforlemmy.message.CommentInteraction;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.Markwon;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.core.MarkwonTheme;

/** The replies to the user, or the comments that mention them. */
public class MessageRecyclerViewAdapter extends ListingAdapter<CommentInteraction, MessageRecyclerViewAdapter.InteractionViewHolder> {
    private static final DiffUtil.ItemCallback<CommentInteraction> DIFFERENCES = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull CommentInteraction interaction, @NonNull CommentInteraction newer) {
            return interaction.getId() == newer.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull CommentInteraction interaction, @NonNull CommentInteraction newer) {
            return interaction.isRead() == newer.isRead() && interaction.getComment().isUpToDate(newer.getComment());
        }
    };

    public interface Callback {
        void onRead(CommentInteraction interaction);
    }

    private final Markwon markwon;
    private final Callback callback;

    public MessageRecyclerViewAdapter(BaseActivity activity, CustomThemeWrapper theme, SharedPreferences preferences,
                                      Callback callback, Runnable retryLoadingMore) {
        super(DIFFERENCES, activity, theme, R.string.load_messages_failed, retryLoadingMore);
        this.callback = callback;
        int textColor = theme.getSecondaryTextColor();
        markwon = MarkdownUtils.createFullRedditMarkwon(activity, new AbstractMarkwonPlugin() {
            @Override
            public void configureConfiguration(@NonNull MarkwonConfiguration.Builder builder) {
                builder.linkResolver((view, link) -> activity.startActivity(
                        new Intent(activity, LinkResolverActivity.class).setData(Uri.parse(link))));
            }

            @Override
            public void configureTheme(@NonNull MarkwonTheme.Builder builder) {
                builder.linkColor(theme.getLinkColor());
            }
        }, textColor, textColor | 0xFF000000, Glide.with(activity), null,
                preferences.getBoolean(SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW, false));
    }

    /** Shows whether the reply or mention is read. */
    public void update(CommentInteraction interaction) {
        int position = getCurrentList() == null ? -1 : getCurrentList().indexOf(interaction);
        if (position >= 0) {
            notifyItemChanged(position);
        }
    }

    @Override
    protected InteractionViewHolder createItem(LayoutInflater inflater, ViewGroup parent) {
        ItemMessageBinding binding = ItemMessageBinding.inflate(inflater, parent, false);
        binding.authorTextViewItemMessage.setTextColor(theme.getUsername());
        binding.subjectTextViewItemMessage.setTextColor(theme.getPrimaryTextColor());
        binding.titleTextViewItemMessage.setTextColor(theme.getPrimaryTextColor());
        binding.contentCustomMarkwonViewItemMessage.setTextColor(theme.getSecondaryTextColor());
        if (activity.typeface != null) {
            binding.authorTextViewItemMessage.setTypeface(activity.typeface);
            binding.subjectTextViewItemMessage.setTypeface(activity.typeface);
            binding.titleTextViewItemMessage.setTypeface(activity.titleTypeface);
            binding.contentCustomMarkwonViewItemMessage.setTypeface(activity.contentTypeface);
        }
        return new InteractionViewHolder(binding);
    }

    @Override
    protected void bindItem(InteractionViewHolder holder, CommentInteraction interaction) {
        ItemMessageBinding binding = holder.binding;
        Comment comment = interaction.getComment();
        holder.itemView.setBackgroundColor(interaction.isRead() ? theme.getCardViewBackgroundColor()
                : theme.getUnreadMessageBackgroundColor());
        binding.authorTextViewItemMessage.setText(comment.getAuthorQualifiedName());
        binding.subjectTextViewItemMessage.setText(activity.getString(R.string.inbox_community_and_time,
                comment.getCommunityQualifiedName(), Utils.getElapsedTime(activity, comment.getCommentTimeMillis())));
        binding.titleTextViewItemMessage.setText(comment.getPostTitle());
        markwon.setMarkdown(binding.contentCustomMarkwonViewItemMessage, comment.getCommentMarkdown());
        // Links still work, but a tap next to them belongs to the whole row.
        binding.contentCustomMarkwonViewItemMessage.setClickable(false);
        binding.contentCustomMarkwonViewItemMessage.setLongClickable(false);

        binding.authorTextViewItemMessage.setOnClickListener(view ->
                activity.startActivity(ViewUserDetailActivity.intent(activity, comment.getAuthorQualifiedName())));
        holder.itemView.setOnClickListener(view -> {
            activity.startActivity(new Intent(activity, ViewPostDetailActivity.class)
                    .putExtra(ViewPostDetailActivity.EXTRA_POST_ID, comment.getPostId())
                    .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID, comment.getId())
                    .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_PARENT_ID, comment.getParentId()));
            if (!interaction.isRead()) {
                callback.onRead(interaction);
            }
        });
    }

    static final class InteractionViewHolder extends RecyclerView.ViewHolder {
        private final ItemMessageBinding binding;

        private InteractionViewHolder(ItemMessageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
