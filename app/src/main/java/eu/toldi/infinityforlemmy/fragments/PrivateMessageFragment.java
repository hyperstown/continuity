package eu.toldi.infinityforlemmy.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.RecyclerView;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.FragmentCommunicator;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.adapters.PrivateMessageRecycleViewAdapter;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.databinding.FragmentListingBinding;
import eu.toldi.infinityforlemmy.privatemessage.LemmyPrivateMessageAPI;
import eu.toldi.infinityforlemmy.privatemessage.PrivateMessageViewModel;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.graphics.Insets;

public class PrivateMessageFragment extends Fragment implements FragmentCommunicator {

    private PrivateMessageViewModel mMessageViewModel;
    private FragmentListingBinding binding;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;

    @Inject
    LemmyPrivateMessageAPI mLemmyPrivateMessageAPI;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    private boolean refreshOnReturn;
    private PrivateMessageRecycleViewAdapter mAdapter;
    private LinearLayoutManagerBugFixed mLinearLayoutManager;
    private BaseActivity mActivity;

    public PrivateMessageFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View rootView = inflater.inflate(R.layout.fragment_private_messages, container, false);

        ((Infinity) mActivity.getApplication()).getAppComponent().inject(this);

        binding = FragmentListingBinding.bind(rootView.findViewById(R.id.list));

        String account = mLemmyPrivateMessageAPI.getAccountName();
        if (account == null) return rootView;

        applyTheme();

        if (mActivity.isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(rootView, new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, false, mActivity.isForcedImmersiveInterface());
                    binding.recyclerViewListingFragment.setPadding(0, 0, 0, allInsets.bottom);
                    return WindowInsetsCompat.CONSUMED;
                }
            });
        }


        mAdapter = new PrivateMessageRecycleViewAdapter(mActivity, mCustomThemeWrapper, account);
        mLinearLayoutManager = new LinearLayoutManagerBugFixed(mActivity);
        binding.recyclerViewListingFragment.setLayoutManager(mLinearLayoutManager);
        binding.recyclerViewListingFragment.setAdapter(mAdapter);
        DividerItemDecoration dividerItemDecoration = new DividerItemDecoration(mActivity, mLinearLayoutManager.getOrientation());
        binding.recyclerViewListingFragment.addItemDecoration(dividerItemDecoration);

        if (mActivity instanceof RecyclerViewContentScrollingInterface) {
            binding.recyclerViewListingFragment.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    if (dy > 0) {
                        ((RecyclerViewContentScrollingInterface) mActivity).contentScrollDown();
                    } else if (dy < 0) {
                        ((RecyclerViewContentScrollingInterface) mActivity).contentScrollUp();
                    }
                }
            });
        }

        SharedPreferences settings = mSharedPreferences;
        PrivateMessageViewModel.Factory factory = new PrivateMessageViewModel.Factory(mLemmyPrivateMessageAPI, account, null,
                () -> settings.getBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, false));
        mMessageViewModel = new ViewModelProvider(this, factory).get(account, PrivateMessageViewModel.class);
        mMessageViewModel.getRows().observe(getViewLifecycleOwner(), mAdapter::submitList);
        android.widget.Button more = rootView.findViewById(R.id.private_message_history);
        more.setTextColor(mCustomThemeWrapper.getColorAccent());
        more.setOnClickListener(v -> mMessageViewModel.loadMore());
        mMessageViewModel.getState().observe(getViewLifecycleOwner(), state -> {
            boolean empty = mMessageViewModel.getRows().getValue().isEmpty();
            boolean error = state == PrivateMessageViewModel.State.ERROR;
            binding.swipeRefreshLayoutListingFragment.setRefreshing(state == PrivateMessageViewModel.State.LOADING);
            more.setVisibility(state == PrivateMessageViewModel.State.MORE || (error && !empty) ? View.VISIBLE : View.GONE);
            more.setText(error ? R.string.retry : R.string.older_private_messages);
            if (empty && (error || state == PrivateMessageViewModel.State.END)) {
                binding.infoTextViewListingFragment.setText(error ? R.string.load_messages_failed : R.string.no_messages);
                binding.infoLinearLayoutListingFragment.setOnClickListener(v -> refresh());
                binding.infoLinearLayoutListingFragment.setVisibility(View.VISIBLE);
            } else {
                binding.infoLinearLayoutListingFragment.setVisibility(View.GONE);
            }
        });
        binding.swipeRefreshLayoutListingFragment.setOnRefreshListener(this::refresh);
        return rootView;
    }

    @Override
    public void applyTheme() {
        binding.swipeRefreshLayoutListingFragment.setProgressBackgroundColorSchemeColor(mCustomThemeWrapper.getCircularProgressBarBackground());
        binding.swipeRefreshLayoutListingFragment.setColorSchemeColors(mCustomThemeWrapper.getColorAccent());
        binding.infoTextViewListingFragment.setTextColor(mCustomThemeWrapper.getSecondaryTextColor());
        if (mActivity.typeface != null) {
            binding.infoTextViewListingFragment.setTypeface(mActivity.typeface);
        }
    }

    public void goBackToTop() {
        if (mLinearLayoutManager != null) {
            mLinearLayoutManager.scrollToPositionWithOffset(0, 0);
        }
    }

    @Override
    public void refresh() {
        if (mMessageViewModel != null) mMessageViewModel.refresh();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (refreshOnReturn) refresh();
        refreshOnReturn = true;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        mActivity = (BaseActivity) context;
    }

}
