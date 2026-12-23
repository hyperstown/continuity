package eu.toldi.infinityforlemmy.adapters;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemSubredditListingBinding;
import eu.toldi.infinityforlemmy.subreddit.SubredditData;
import eu.toldi.infinityforlemmy.utils.Utils;

/** The row of a community: its icon, title, full name and how many people use it. */
public final class CommunityViewHolder extends RecyclerView.ViewHolder {
    public final ItemSubredditListingBinding binding;

    public CommunityViewHolder(LayoutInflater inflater, ViewGroup parent, BaseActivity activity, CustomThemeWrapper theme) {
        this(ItemSubredditListingBinding.inflate(inflater, parent, false), activity, theme);
    }

    private CommunityViewHolder(ItemSubredditListingBinding binding, BaseActivity activity, CustomThemeWrapper theme) {
        super(binding.getRoot());
        this.binding = binding;
        binding.subredditNameTextViewItemSubredditListing.setTextColor(theme.getPrimaryTextColor());
        binding.communityInstanceTextViewItemSubredditListing.setTextColor(theme.getSecondaryTextColor());
        binding.subscriberCountTextViewItemSubredditListing.setTextColor(theme.getSecondaryTextColor());
        if (activity.typeface != null) {
            binding.subredditNameTextViewItemSubredditListing.setTypeface(activity.typeface);
            binding.communityInstanceTextViewItemSubredditListing.setTypeface(activity.typeface);
            binding.subscriberCountTextViewItemSubredditListing.setTypeface(activity.typeface);
        }
    }

    public void show(SubredditData community) {
        Utils.showIcon(binding.subredditIconGifImageViewItemSubredditListing, community.getIconUrl());
        binding.subredditNameTextViewItemSubredditListing.setText(community.getTitle());
        binding.communityInstanceTextViewItemSubredditListing.setText(community.getFullName());
        binding.subscriberCountTextViewItemSubredditListing.setText(community.getCommunityStats() == null
                ? itemView.getContext().getString(R.string.subscribers_number_detail, community.getNSubscribers())
                : itemView.getContext().getString(R.string.community_browser_counts, community.getNSubscribers(),
                community.getCommunityStats().getActiveUsers()));
    }
}
