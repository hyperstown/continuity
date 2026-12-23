package eu.toldi.infinityforlemmy.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.snackbar.Snackbar;

import java.util.List;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.account.AccountSync;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.customviews.ToolbarSearch;
import eu.toldi.infinityforlemmy.databinding.FragmentListingBinding;
import eu.toldi.infinityforlemmy.utils.Utils;
import me.zhanghai.android.fastscroll.FastScrollerBuilder;

/**
 * A list of things that this device stores, such as subscriptions or blocks, filtered by the search field of its screen.
 * Pulling it down brings it in line with the instance.
 */
public abstract class ThingListFragment<T> extends Fragment {
    @Inject
    RedditDataRoomDatabase database;
    @Inject
    @Named("no_oauth")
    RetrofitHolder retrofit;
    @Inject
    @Named("current_account")
    SharedPreferences currentAccount;
    @Inject
    CustomThemeWrapper theme;
    @Inject
    AccountSync accountSync;
    @Inject
    Executor executor;

    BaseActivity activity;
    FragmentListingBinding binding;
    private LinearLayoutManagerBugFixed layoutManager;
    @Nullable
    private LoadingViewModel<Boolean> sync;
    private boolean isEmpty;

    abstract void inject(AppComponent component);

    abstract ThingListAdapter<T> createAdapter();

    /** The stored things that match a search. */
    abstract LiveData<List<T>> find(String query);

    abstract int getEmptyText();

    /** The account that has this list on its instance too; null for a list that is only on this device. */
    @Nullable
    abstract String getSyncedAccount();

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        activity = (BaseActivity) context;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        inject(((Infinity) activity.getApplication()).getAppComponent());
        binding = FragmentListingBinding.inflate(inflater, container, false);
        binding.swipeRefreshLayoutListingFragment.setProgressBackgroundColorSchemeColor(theme.getCircularProgressBarBackground());
        binding.swipeRefreshLayoutListingFragment.setColorSchemeColors(theme.getColorAccent());
        binding.infoTextViewListingFragment.setTextColor(theme.getSecondaryTextColor());
        if (activity.typeface != null) {
            binding.infoTextViewListingFragment.setTypeface(activity.typeface);
        }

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
        ThingListAdapter<T> adapter = createAdapter();
        layoutManager = new LinearLayoutManagerBugFixed(activity);
        list.setLayoutManager(layoutManager);
        list.setAdapter(adapter);
        new FastScrollerBuilder(list).useMd2Style().build();

        Transformations.switchMap(ToolbarSearch.query(activity), this::find).observe(getViewLifecycleOwner(), things -> {
            adapter.show(things);
            isEmpty = things.isEmpty();
            showInfo();
        });
        observeSync();
        return binding.getRoot();
    }

    private void observeSync() {
        String account = getSyncedAccount();
        binding.swipeRefreshLayoutListingFragment.setEnabled(account != null);
        if (account == null) {
            return;
        }
        LoadingViewModel<Boolean> screenSync = accountSync.forScreen(activity, account);
        sync = screenSync;
        binding.swipeRefreshLayoutListingFragment.setOnRefreshListener(screenSync::refresh);
        screenSync.isLoading().observe(getViewLifecycleOwner(), isLoading -> {
            binding.swipeRefreshLayoutListingFragment.setRefreshing(isLoading);
            showInfo();
        });
        screenSync.getFailure().observe(getViewLifecycleOwner(), failure -> {
            showInfo();
            // Only the list in front speaks, and only when it happens, not again after the screen was turned.
            if (failure != null && !isEmpty && isResumed()) {
                Snackbar.make(binding.getRoot(), failure.describe(activity), Snackbar.LENGTH_LONG)
                        .setAction(R.string.retry, view -> screenSync.refresh()).show();
            }
        });
    }

    /** Says why there is nothing in the list. */
    private void showInfo() {
        boolean isLoading = sync != null && Boolean.TRUE.equals(sync.isLoading().getValue());
        LoadFailure failure = sync == null ? null : sync.getFailure().getValue();
        binding.infoLinearLayoutListingFragment.setVisibility(isEmpty && !isLoading ? View.VISIBLE : View.GONE);
        binding.infoTextViewListingFragment.setText(failure == null ? getString(getEmptyText())
                : failure.describe(activity) + "\n" + getString(R.string.refresh_list_failed));
        binding.infoLinearLayoutListingFragment.setOnClickListener(failure == null ? null : view -> sync.refresh());
        binding.infoLinearLayoutListingFragment.setClickable(failure != null);
    }

    public void goBackToTop() {
        if (layoutManager != null) {
            layoutManager.scrollToPositionWithOffset(0, 0);
        }
    }
}
