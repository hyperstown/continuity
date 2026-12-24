package eu.toldi.infinityforlemmy.adapters;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.paging.PagedListAdapter;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import eu.toldi.infinityforlemmy.NetworkState;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemFooterErrorBinding;
import eu.toldi.infinityforlemmy.databinding.ItemFooterLoadingBinding;

/** The rows of a list that is loaded page by page. The last row shows that the next page is loading, or why it failed. */
public abstract class ListingAdapter<T, V extends RecyclerView.ViewHolder> extends PagedListAdapter<T, RecyclerView.ViewHolder> {
    private static final int VIEW_TYPE_ERROR = 0;
    private static final int VIEW_TYPE_LOADING = 1;
    /** The first of the types that the list itself has. */
    private static final int VIEW_TYPE_ITEM = 2;

    protected final BaseActivity activity;
    protected final CustomThemeWrapper theme;
    private final int failureText;
    private final Runnable retryLoadingMore;
    private NetworkState state = NetworkState.LOADED;

    protected ListingAdapter(DiffUtil.ItemCallback<T> differences, BaseActivity activity, CustomThemeWrapper theme,
                             int failureText, Runnable retryLoadingMore) {
        super(differences);
        this.activity = activity;
        this.theme = theme;
        this.failureText = failureText;
        this.retryLoadingMore = retryLoadingMore;
    }

    /** Tells different kinds of rows apart, from 0 on. A row can only be used again for an item of the same type. */
    protected int getItemType(T item) {
        return 0;
    }

    /** @param type see {@link #getItemType} */
    protected abstract V createItem(LayoutInflater inflater, ViewGroup parent, int type);

    protected abstract void bindItem(V holder, T item);

    protected void recycleItem(V holder) {
    }

    /** The state of the pages after the first one. */
    public void setState(NetworkState newState) {
        boolean hadFooter = hasFooter();
        state = newState;
        if (hadFooter && !hasFooter()) {
            notifyItemRemoved(super.getItemCount());
        } else if (!hadFooter && hasFooter()) {
            notifyItemInserted(super.getItemCount());
        } else if (hadFooter) {
            notifyItemChanged(super.getItemCount());
        }
    }

    private boolean hasFooter() {
        return state.getStatus() != NetworkState.Status.SUCCESS;
    }

    @Override
    public int getItemCount() {
        return super.getItemCount() + (hasFooter() ? 1 : 0);
    }

    @Override
    public int getItemViewType(int position) {
        if (position < super.getItemCount()) {
            // Unlike getItem, this does not load the next page.
            T item = getCurrentList().get(position);
            return VIEW_TYPE_ITEM + (item == null ? 0 : getItemType(item));
        }
        return state.getStatus() == NetworkState.Status.LOADING ? VIEW_TYPE_LOADING : VIEW_TYPE_ERROR;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType >= VIEW_TYPE_ITEM) {
            return createItem(inflater, parent, viewType - VIEW_TYPE_ITEM);
        } else if (viewType == VIEW_TYPE_ERROR) {
            return createFailure(inflater, parent);
        }
        ItemFooterLoadingBinding loading = ItemFooterLoadingBinding.inflate(inflater, parent, false);
        loading.progressBarItemFooterLoading.setIndeterminateTintList(ColorStateList.valueOf(theme.getColorAccent()));
        return new RecyclerView.ViewHolder(loading.getRoot()) {
        };
    }

    @SuppressWarnings("unchecked")
    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder.getItemViewType() >= VIEW_TYPE_ITEM) {
            T item = getItem(position);
            if (item != null) {
                bindItem((V) holder, item);
            }
        } else if (holder.getItemViewType() == VIEW_TYPE_ERROR) {
            ItemFooterErrorBinding.bind(holder.itemView).errorTextViewItemFooterError.setText(state.describe(activity, failureText));
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
        if (holder.getItemViewType() >= VIEW_TYPE_ITEM) {
            recycleItem((V) holder);
        }
    }

    private RecyclerView.ViewHolder createFailure(LayoutInflater inflater, ViewGroup parent) {
        ItemFooterErrorBinding failure = ItemFooterErrorBinding.inflate(inflater, parent, false);
        if (activity.typeface != null) {
            failure.errorTextViewItemFooterError.setTypeface(activity.typeface);
            failure.retryButtonItemFooterError.setTypeface(activity.typeface);
        }
        failure.errorTextViewItemFooterError.setTextColor(theme.getSecondaryTextColor());
        failure.retryButtonItemFooterError.setBackgroundTintList(ColorStateList.valueOf(theme.getColorPrimaryLightTheme()));
        failure.retryButtonItemFooterError.setTextColor(theme.getButtonTextColor());
        failure.retryButtonItemFooterError.setOnClickListener(view -> retryLoadingMore.run());
        failure.getRoot().setOnClickListener(view -> retryLoadingMore.run());
        return new RecyclerView.ViewHolder(failure.getRoot()) {
        };
    }
}
