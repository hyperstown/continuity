package eu.toldi.infinityforlemmy.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.util.Consumer;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemUserListingBinding;
import eu.toldi.infinityforlemmy.user.UserData;
import eu.toldi.infinityforlemmy.utils.Utils;

/** The people found by a search, to open or select. */
public class UserListingRecyclerViewAdapter extends ListingAdapter<UserData, UserListingRecyclerViewAdapter.UserViewHolder> {
    private static final DiffUtil.ItemCallback<UserData> DIFFERENCES = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull UserData user, @NonNull UserData newer) {
            return user.getId() == newer.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull UserData user, @NonNull UserData newer) {
            return false;
        }
    };

    private final boolean isMultiSelection;
    private final Consumer<UserData> onSelected;

    public UserListingRecyclerViewAdapter(BaseActivity activity, CustomThemeWrapper theme, boolean isMultiSelection,
                                          Consumer<UserData> onSelected, Runnable retryLoadingMore) {
        super(DIFFERENCES, activity, theme, R.string.search_users_error, retryLoadingMore);
        this.isMultiSelection = isMultiSelection;
        this.onSelected = onSelected;
    }

    @Override
    protected UserViewHolder createItem(LayoutInflater inflater, ViewGroup parent, int type) {
        ItemUserListingBinding binding = ItemUserListingBinding.inflate(inflater, parent, false);
        binding.userNameTextViewItemUserListing.setTextColor(theme.getPrimaryTextColor());
        binding.userInstanceTextViewItemUserListing.setTextColor(theme.getSecondaryTextColor());
        binding.checkboxItemUserListing.setVisibility(isMultiSelection ? View.VISIBLE : View.GONE);
        if (activity.typeface != null) {
            binding.userNameTextViewItemUserListing.setTypeface(activity.typeface);
            binding.userInstanceTextViewItemUserListing.setTypeface(activity.typeface);
        }
        return new UserViewHolder(binding);
    }

    @Override
    protected void bindItem(UserViewHolder holder, UserData user) {
        ItemUserListingBinding binding = holder.binding;
        Utils.showIcon(binding.userIconGifImageViewItemUserListing, user.getIconUrl());
        binding.userNameTextViewItemUserListing.setText(user.getShownName());
        binding.userInstanceTextViewItemUserListing.setText(user.getFullName());
        if (isMultiSelection) {
            binding.checkboxItemUserListing.setOnCheckedChangeListener(null);
            binding.checkboxItemUserListing.setChecked(user.isSelected());
            binding.checkboxItemUserListing.setOnCheckedChangeListener((view, isChecked) -> user.setSelected(isChecked));
            holder.itemView.setOnClickListener(view -> binding.checkboxItemUserListing.toggle());
        } else {
            holder.itemView.setOnClickListener(view -> onSelected.accept(user));
        }
    }

    static final class UserViewHolder extends RecyclerView.ViewHolder {
        private final ItemUserListingBinding binding;

        private UserViewHolder(ItemUserListingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
