package eu.toldi.infinityforlemmy.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;

/** Communities to open, subscribe to or select. */
public class SubredditListingRecyclerViewAdapter extends ListingAdapter<SubredditData, CommunityViewHolder> {
    private static final DiffUtil.ItemCallback<SubredditData> DIFFERENCES = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull SubredditData community, @NonNull SubredditData newer) {
            return community.getId() == newer.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull SubredditData community, @NonNull SubredditData newer) {
            return false;
        }
    };

    public interface Callback {
        void onSelected(SubredditData community);

        void onSubscriptionToggled(SubredditData community, boolean subscribe);
    }

    private final boolean isMultiSelection;
    private final Callback callback;
    private Set<String> subscriptions = Collections.emptySet();

    /** @param failureText what to say when the communities could not be loaded */
    public SubredditListingRecyclerViewAdapter(BaseActivity activity, CustomThemeWrapper theme, boolean isMultiSelection,
                                               Callback callback, int failureText, Runnable retryLoadingMore) {
        super(DIFFERENCES, activity, theme, failureText, retryLoadingMore);
        this.isMultiSelection = isMultiSelection;
        this.callback = callback;
    }

    /** The communities the user is subscribed to, by their full names in lower case. */
    public void setSubscriptions(Set<String> subscriptions) {
        if (!this.subscriptions.equals(subscriptions)) {
            this.subscriptions = subscriptions;
            notifyItemRangeChanged(0, getItemCount());
        }
    }

    @Override
    protected CommunityViewHolder createItem(LayoutInflater inflater, ViewGroup parent, int type) {
        CommunityViewHolder holder = new CommunityViewHolder(inflater, parent, activity, theme);
        holder.binding.subscribeImageViewItemSubredditListing.setVisibility(isMultiSelection ? View.GONE : View.VISIBLE);
        holder.binding.checkboxItemSubredditListing.setVisibility(isMultiSelection ? View.VISIBLE : View.GONE);
        return holder;
    }

    @Override
    protected void bindItem(CommunityViewHolder holder, SubredditData community) {
        holder.show(community);
        if (isMultiSelection) {
            holder.binding.checkboxItemSubredditListing.setOnCheckedChangeListener(null);
            holder.binding.checkboxItemSubredditListing.setChecked(community.isSelected());
            holder.binding.checkboxItemSubredditListing.setOnCheckedChangeListener((view, isChecked) -> community.setSelected(isChecked));
            holder.itemView.setOnClickListener(view -> holder.binding.checkboxItemSubredditListing.toggle());
            return;
        }
        holder.itemView.setOnClickListener(view -> callback.onSelected(community));
        boolean isSubscribed = subscriptions.contains(community.getFullName().toLowerCase(Locale.ROOT));
        ImageView toggle = holder.binding.subscribeImageViewItemSubredditListing;
        toggle.setImageResource(isSubscribed ? R.drawable.ic_check_circle_toolbar_24dp : R.drawable.ic_add_24dp);
        toggle.setColorFilter(isSubscribed ? theme.getSubscribed() : theme.getUnsubscribed());
        toggle.setContentDescription(activity.getString(isSubscribed ? R.string.unsubscribe : R.string.subscribe));
        toggle.setOnClickListener(view -> callback.onSubscriptionToggled(community, !isSubscribed));
    }
}
