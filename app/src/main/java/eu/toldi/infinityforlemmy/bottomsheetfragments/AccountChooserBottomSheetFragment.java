package eu.toldi.infinityforlemmy.bottomsheetfragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.adapters.AccountChooserRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LandscapeExpandedRoundedBottomSheetDialogFragment;
import eu.toldi.infinityforlemmy.utils.DeviceLock;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;

public class AccountChooserBottomSheetFragment extends LandscapeExpandedRoundedBottomSheetDialogFragment {

    @Inject
    RedditDataRoomDatabase redditDataRoomDatabase;
    @Inject
    CustomThemeWrapper customThemeWrapper;
    @Inject
    @Named("security")
    SharedPreferences sharedPreferences;
    BaseActivity activity;
    RecyclerView recyclerView;
    AccountChooserRecyclerViewAdapter adapter;

    public AccountChooserBottomSheetFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        View rootView = inflater.inflate(R.layout.fragment_account_chooser_bottom_sheet, container, false);

        ((Infinity) activity.getApplication()).getAppComponent().inject(this);

        Utils.hideKeyboard(activity);

        recyclerView = rootView.findViewById(R.id.recycler_view_account_chooser_bottom_sheet_fragment);
        adapter = new AccountChooserRecyclerViewAdapter(activity, customThemeWrapper, Glide.with(this),
                account -> {
                    if (activity instanceof AccountChooserListener) {
                        ((AccountChooserListener) activity).onAccountSelected(account);
                    }
                    dismiss();
                });
        recyclerView.setAdapter(adapter);
        return rootView;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (DeviceLock.isSet(activity) && sharedPreferences.getBoolean(
                SharedPreferencesUtils.REQUIRE_AUTHENTICATION_TO_GO_TO_ACCOUNT_SECTION_IN_NAVIGATION_DRAWER, false)) {
            DeviceLock.ask(activity, R.string.unlock, this::showAccounts, this::dismissAllowingStateLoss);
        } else {
            showAccounts();
        }
    }

    private void showAccounts() {
        if (getView() != null) {
            redditDataRoomDatabase.accountDao().getAllAccountsLiveData()
                    .observe(getViewLifecycleOwner(), adapter::changeAccountsDataset);
        }
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        activity = (BaseActivity) context;
    }

    public interface AccountChooserListener {
        void onAccountSelected(Account account);
    }
}