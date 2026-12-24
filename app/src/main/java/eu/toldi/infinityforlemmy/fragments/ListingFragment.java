package eu.toldi.infinityforlemmy.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.divider.MaterialDividerItemDecoration;
import com.google.android.material.snackbar.Snackbar;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.NetworkState;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.SortTypeSelectionCallback;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.adapters.ListingAdapter;
import eu.toldi.infinityforlemmy.apis.ListingViewModel;
import eu.toldi.infinityforlemmy.bottomsheetfragments.SortTypeBottomSheetFragment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.databinding.FragmentListingBinding;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;

/** A screen with a list that the instance hands out page by page, such as comments, communities or people. */
public abstract class ListingFragment<T> extends Fragment implements ListPage, SortTypeSelectionCallback {
    @Inject
    @Named("no_oauth")
    protected RetrofitHolder retrofit;
    @Inject
    @Named("current_account")
    protected SharedPreferences currentAccount;
    @Inject
    @Named("sort_type")
    SharedPreferences sortTypes;
    @Inject
    protected CustomThemeWrapper theme;

    protected BaseActivity activity;
    protected FragmentListingBinding binding;
    @Nullable
    protected String accessToken;
    /** The full name of the current account; null while signed out. */
    @Nullable
    protected String accountName;
    private ListingViewModel<T> model;
    private ListingAdapter<T, ?> adapter;
    private LinearLayoutManagerBugFixed layoutManager;
    private boolean goToTopWhenLoaded;
    /** Whether the first page is there. */
    private boolean isLoaded;

    protected abstract void inject(AppComponent component);

    /** The view model of this fragment, see {@link ListingViewModel#of}. */
    protected abstract ListingViewModel<T> createModel(SortType sortType);

    protected abstract ListingAdapter<T, ?> createAdapter(Runnable retryLoadingMore);

    protected abstract int getEmptyText();

    protected abstract int getFailureText();

    /** Whether a line is below each row. */
    protected boolean hasLines() {
        return false;
    }

    /** The preference that remembers how this list is sorted; null for a list that is always sorted the same way. */
    @Nullable
    protected String getSortTypeKey() {
        return null;
    }

    protected SortType.Type getDefaultSortType() {
        return SortType.Type.NEW;
    }

    protected SortTypeBottomSheetFragment.Choice getSortTypeChoice() {
        return SortTypeBottomSheetFragment.Choice.FEED;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        activity = (BaseActivity) context;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        inject(((Infinity) activity.getApplication()).getAppComponent());
        accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);
        accountName = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        binding = FragmentListingBinding.inflate(inflater, container, false);
        applyTheme();

        RecyclerView list = binding.recyclerViewListingFragment;
        if (activity.isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
                list.setPadding(0, 0, 0, Utils.getInsets(insets, false, activity.isForcedImmersiveInterface()).bottom);
                return WindowInsetsCompat.CONSUMED;
            });
        }
        if (activity instanceof RecyclerViewContentScrollingInterface) {
            list.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    if (dy > 0) {
                        ((RecyclerViewContentScrollingInterface) activity).contentScrollDown();
                    } else if (dy < 0) {
                        ((RecyclerViewContentScrollingInterface) activity).contentScrollUp();
                    }
                }
            });
        }

        model = createModel(new SortType(getSortTypeKey() == null ? getDefaultSortType()
                : SortType.Type.read(sortTypes.getString(getSortTypeKey(), null), getDefaultSortType())));
        adapter = createAdapter(model::retryLoadingMore);
        layoutManager = new LinearLayoutManagerBugFixed(activity);
        list.setLayoutManager(layoutManager);
        list.setAdapter(adapter);
        if (hasLines()) {
            MaterialDividerItemDecoration lines = new MaterialDividerItemDecoration(activity, MaterialDividerItemDecoration.VERTICAL);
            lines.setDividerColor(theme.getDividerColor());
            list.addItemDecoration(lines);
        }
        binding.swipeRefreshLayoutListingFragment.setOnRefreshListener(this::refresh);

        model.getItems().observe(getViewLifecycleOwner(), items -> adapter.submitList(items, () -> {
            if (goToTopWhenLoaded) {
                goToTopWhenLoaded = false;
                goBackToTop();
            }
        }));
        model.getInitialLoadingState().observe(getViewLifecycleOwner(), this::showInitialLoadingState);
        model.isEmpty().observe(getViewLifecycleOwner(), isEmpty -> {
            if (isEmpty) {
                showInfo(getString(getEmptyText()), null);
            } else {
                hideInfo();
            }
        });
        model.getPaginationState().observe(getViewLifecycleOwner(), state -> adapter.setState(state));
        showSortTypeInToolbar();
        return binding.getRoot();
    }

    /** Makes all rows again, for when the settings that shape them have changed. */
    protected void rebuildRows() {
        Parcelable position = layoutManager.onSaveInstanceState();
        adapter = createAdapter(model::retryLoadingMore);
        adapter.submitList(model.getItems().getValue());
        if (model.getPaginationState().getValue() != null) {
            adapter.setState(model.getPaginationState().getValue());
        }
        binding.recyclerViewListingFragment.setAdapter(adapter);
        layoutManager.onRestoreInstanceState(position);
    }

    private void showSortTypeInToolbar() {
        if (activity instanceof ActivityToolbarInterface) {
            ((ActivityToolbarInterface) activity).displaySortType();
        }
    }

    /** Whether loading the list again would not take anything away from the user: it is there, and they see its beginning. */
    protected boolean isResting() {
        return isLoaded && (adapter.getItemCount() == 0 || layoutManager.findFirstCompletelyVisibleItemPosition() == 0);
    }

    private void showInitialLoadingState(NetworkState state) {
        isLoaded = state.getStatus() == NetworkState.Status.SUCCESS;
        binding.swipeRefreshLayoutListingFragment.setRefreshing(state.getStatus() == NetworkState.Status.LOADING);
        if (state.getStatus() == NetworkState.Status.LOADING) {
            hideInfo();
            adapter.setState(NetworkState.LOADED);
        } else if (state.getStatus() == NetworkState.Status.FAILED) {
            if (adapter.getItemCount() == 0) {
                showInfo(state.describe(activity, getFailureText()), view -> refresh());
            } else {
                Snackbar.make(binding.getRoot(), state.describe(activity, getFailureText()), Snackbar.LENGTH_LONG)
                        .setAction(R.string.retry, view -> refresh()).show();
            }
        }
    }

    private void showInfo(String text, @Nullable View.OnClickListener listener) {
        binding.infoTextViewListingFragment.setText(text);
        binding.infoLinearLayoutListingFragment.setOnClickListener(listener);
        binding.infoLinearLayoutListingFragment.setClickable(listener != null);
        binding.infoLinearLayoutListingFragment.setVisibility(View.VISIBLE);
    }

    private void hideInfo() {
        binding.infoLinearLayoutListingFragment.setVisibility(View.GONE);
    }

    @Override
    public void refresh() {
        if (model != null) {
            goToTopWhenLoaded = true;
            model.refresh();
        }
    }

    @Nullable
    @Override
    public SortType getSortType() {
        return model == null || getSortTypeKey() == null ? null : model.getSortType();
    }

    @Override
    public void chooseSortType() {
        if (getSortType() != null) {
            SortTypeBottomSheetFragment.show(this, getSortTypeChoice(), getSortType().getType());
        }
    }

    @Override
    public void sortTypeSelected(SortType sortType) {
        sortTypes.edit().putString(getSortTypeKey(), sortType.getType().value).apply();
        adapter.submitList(null);
        model.changeSortType(sortType);
        showSortTypeInToolbar();
    }

    private void applyTheme() {
        binding.swipeRefreshLayoutListingFragment.setProgressBackgroundColorSchemeColor(theme.getCircularProgressBarBackground());
        binding.swipeRefreshLayoutListingFragment.setColorSchemeColors(theme.getColorAccent());
        binding.infoTextViewListingFragment.setTextColor(theme.getSecondaryTextColor());
        if (activity.typeface != null) {
            binding.infoTextViewListingFragment.setTypeface(activity.typeface);
        }
    }

    @Override
    public void goBackToTop() {
        if (layoutManager != null) {
            layoutManager.scrollToPositionWithOffset(0, 0);
        }
    }
}
