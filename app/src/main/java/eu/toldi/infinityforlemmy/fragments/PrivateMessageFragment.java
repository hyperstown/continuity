package eu.toldi.infinityforlemmy.fragments;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;


import javax.inject.Inject;

import butterknife.BindView;
import butterknife.ButterKnife;
import eu.toldi.infinityforlemmy.FragmentCommunicator;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.adapters.PrivateMessageRecycleViewAdapter;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.privatemessage.LemmyPrivateMessageAPI;
import eu.toldi.infinityforlemmy.privatemessage.PrivateMessageViewModel;
import eu.toldi.infinityforlemmy.utils.Utils;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.graphics.Insets;

public class PrivateMessageFragment extends Fragment implements FragmentCommunicator {

    @BindView(R.id.swipe_refresh_layout_inbox_fragment)
    SwipeRefreshLayout mSwipeRefreshLayout;
    @BindView(R.id.recycler_view_inbox_fragment)
    RecyclerView mRecyclerView;
    @BindView(R.id.fetch_messages_info_linear_layout_inbox_fragment)
    LinearLayout mFetchMessageInfoLinearLayout;
    @BindView(R.id.fetch_messages_info_image_view_inbox_fragment)
    ImageView mFetchMessageInfoImageView;
    @BindView(R.id.fetch_messages_info_text_view_inbox_fragment)
    TextView mFetchMessageInfoTextView;
    PrivateMessageViewModel mMessageViewModel;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;

    @Inject
    LemmyPrivateMessageAPI mLemmyPrivateMessageAPI;
    private boolean refreshOnReturn;
    private PrivateMessageRecycleViewAdapter mAdapter;
    private RequestManager mGlide;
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

        ButterKnife.bind(this, rootView);

        String account = mLemmyPrivateMessageAPI.getAccountName();
        if (account == null) return rootView;

        applyTheme();

        mGlide = Glide.with(this);

        if (mActivity.isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(rootView, new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, false, mActivity.isForcedImmersiveInterface());
                    mRecyclerView.setPadding(0, 0, 0, allInsets.bottom);
                    return WindowInsetsCompat.CONSUMED;
                }
            });
        }


        mAdapter = new PrivateMessageRecycleViewAdapter(mActivity, mCustomThemeWrapper, account);
        mLinearLayoutManager = new LinearLayoutManagerBugFixed(mActivity);
        mRecyclerView.setLayoutManager(mLinearLayoutManager);
        mRecyclerView.setAdapter(mAdapter);
        DividerItemDecoration dividerItemDecoration = new DividerItemDecoration(mActivity, mLinearLayoutManager.getOrientation());
        mRecyclerView.addItemDecoration(dividerItemDecoration);

        if (mActivity instanceof RecyclerViewContentScrollingInterface) {
            mRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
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

        PrivateMessageViewModel.Factory factory = new PrivateMessageViewModel.Factory(mLemmyPrivateMessageAPI, account, null);
        mMessageViewModel = new ViewModelProvider(this, factory).get(account, PrivateMessageViewModel.class);
        mMessageViewModel.getRows().observe(getViewLifecycleOwner(), mAdapter::submitList);
        android.widget.Button more = rootView.findViewById(R.id.private_message_history);
        more.setTextColor(mCustomThemeWrapper.getColorAccent());
        more.setOnClickListener(v -> mMessageViewModel.loadMore());
        mMessageViewModel.getState().observe(getViewLifecycleOwner(), state -> {
            boolean empty = mMessageViewModel.getRows().getValue().isEmpty();
            boolean error = state == PrivateMessageViewModel.State.ERROR;
            mSwipeRefreshLayout.setRefreshing(state == PrivateMessageViewModel.State.LOADING);
            more.setVisibility(state == PrivateMessageViewModel.State.MORE || (error && !empty) ? View.VISIBLE : View.GONE);
            more.setText(error ? R.string.retry : R.string.older_private_messages);
            if (empty && (error || state == PrivateMessageViewModel.State.END)) {
                showErrorView(error ? R.string.load_messages_failed : R.string.no_messages);
                mFetchMessageInfoLinearLayout.setOnClickListener(v -> refresh());
            } else {
                mFetchMessageInfoLinearLayout.setVisibility(View.GONE);
            }
        });
        mSwipeRefreshLayout.setOnRefreshListener(this::refresh);
        return rootView;
    }

    private void showErrorView(int stringResId) {
        mSwipeRefreshLayout.setRefreshing(false);
        mFetchMessageInfoLinearLayout.setVisibility(View.VISIBLE);
        mFetchMessageInfoTextView.setText(stringResId);
        mGlide.load(R.mipmap.ic_launcher_round).into(mFetchMessageInfoImageView);
    }

    @Override
    public void applyTheme() {
        mSwipeRefreshLayout.setProgressBackgroundColorSchemeColor(mCustomThemeWrapper.getCircularProgressBarBackground());
        mSwipeRefreshLayout.setColorSchemeColors(mCustomThemeWrapper.getColorAccent());
        mFetchMessageInfoTextView.setTextColor(mCustomThemeWrapper.getSecondaryTextColor());
        if (mActivity.typeface != null) {
            mFetchMessageInfoTextView.setTypeface(mActivity.typeface);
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
