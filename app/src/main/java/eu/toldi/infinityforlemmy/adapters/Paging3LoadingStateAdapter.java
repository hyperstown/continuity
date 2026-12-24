package eu.toldi.infinityforlemmy.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.paging.LoadState;
import androidx.paging.LoadStateAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemPaging3LoadStateBinding;
import eu.toldi.infinityforlemmy.post.FilteredOut;

/** The row below a list that shows that more is loading, or why nothing more was loaded. */
public class Paging3LoadingStateAdapter extends LoadStateAdapter<Paging3LoadingStateAdapter.LoadStateViewHolder> {

    static final class LoadStateViewHolder extends RecyclerView.ViewHolder {
        private final ItemPaging3LoadStateBinding binding;

        private LoadStateViewHolder(ItemPaging3LoadStateBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    private final BaseActivity activity;
    private final CustomThemeWrapper theme;
    private final View.OnClickListener retry;

    public Paging3LoadingStateAdapter(BaseActivity activity, CustomThemeWrapper theme, View.OnClickListener retry) {
        this.activity = activity;
        this.theme = theme;
        this.retry = retry;
    }

    @NonNull
    @Override
    public LoadStateViewHolder onCreateViewHolder(@NonNull ViewGroup parent, @NonNull LoadState loadState) {
        ItemPaging3LoadStateBinding binding = ItemPaging3LoadStateBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        if (binding.getRoot().getLayoutParams() instanceof StaggeredGridLayoutManager.LayoutParams) {
            ((StaggeredGridLayoutManager.LayoutParams) binding.getRoot().getLayoutParams()).setFullSpan(true);
        }
        binding.errorTextViewItemPaging3LoadState.setTextColor(theme.getPrimaryTextColor());
        binding.retryButtonItemPaging3LoadState.setBackgroundColor(theme.getColorPrimaryLightTheme());
        binding.retryButtonItemPaging3LoadState.setTextColor(theme.getButtonTextColor());
        binding.retryButtonItemPaging3LoadState.setOnClickListener(retry);
        binding.errorViewRelativeLayoutItemPaging3LoadState.setOnClickListener(retry);
        if (activity.typeface != null) {
            binding.errorTextViewItemPaging3LoadState.setTypeface(activity.typeface);
            binding.retryButtonItemPaging3LoadState.setTypeface(activity.typeface);
        }
        return new LoadStateViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull LoadStateViewHolder holder, @NonNull LoadState loadState) {
        ItemPaging3LoadStateBinding binding = holder.binding;
        binding.progressBarItemPaging3LoadState.setVisibility(loadState instanceof LoadState.Loading ? View.VISIBLE : View.GONE);
        binding.errorViewRelativeLayoutItemPaging3LoadState.setVisibility(loadState instanceof LoadState.Error ? View.VISIBLE : View.GONE);
        if (loadState instanceof LoadState.Error) {
            LoadFailure failure = (LoadFailure) ((LoadState.Error) loadState).getError();
            binding.errorTextViewItemPaging3LoadState.setText(failure.describe(activity));
            binding.retryButtonItemPaging3LoadState.setText(failure instanceof FilteredOut ? R.string.load_posts_after_filtered : R.string.retry);
        }
    }
}
