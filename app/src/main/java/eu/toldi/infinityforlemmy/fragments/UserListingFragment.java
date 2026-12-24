package eu.toldi.infinityforlemmy.fragments;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.activities.SearchUsersResultActivity;
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity;
import eu.toldi.infinityforlemmy.adapters.ListingAdapter;
import eu.toldi.infinityforlemmy.adapters.UserListingRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.ListingViewModel;
import eu.toldi.infinityforlemmy.user.ParseUserData;
import eu.toldi.infinityforlemmy.user.UserData;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** The people found by a search. */
public class UserListingFragment extends ListingFragment<UserData> {
    public static final String EXTRA_QUERY = "EQ";
    /** Whether a tap hands the person to {@link SearchUsersResultActivity} instead of opening the profile. */
    public static final String EXTRA_IS_GETTING_USER_INFO = "EIGUI";
    public static final String EXTRA_IS_MULTI_SELECTION = "EIMS";

    private UserListingRecyclerViewAdapter adapter;

    @Override
    protected void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    protected ListingViewModel<UserData> createModel(SortType sortType) {
        LemmyAPI api = retrofit.getRetrofit().create(LemmyAPI.class);
        String query = getArguments().getString(EXTRA_QUERY);
        String token = accessToken;
        return ListingViewModel.of(this,
                (sort, page) -> api.search(query, null, null, null, "Users", sort, "All", page, 25, token),
                "users", ParseUserData::readPerson, sortType);
    }

    @Override
    protected ListingAdapter<UserData, ?> createAdapter(Runnable retryLoadingMore) {
        adapter = new UserListingRecyclerViewAdapter(activity, theme, getArguments().getBoolean(EXTRA_IS_MULTI_SELECTION), user -> {
            if (getArguments().getBoolean(EXTRA_IS_GETTING_USER_INFO)) {
                ((SearchUsersResultActivity) activity).getSelectedUser(user.getName(), user.getIconUrl(), user.getFullName());
            } else {
                activity.startActivity(ViewUserDetailActivity.intent(activity, user.getFullName()));
            }
        }, retryLoadingMore);
        return adapter;
    }

    /** The full names of the selected people. */
    public ArrayList<String> getSelectedUsernames() {
        ArrayList<String> selected = new ArrayList<>();
        List<UserData> users = adapter == null ? null : adapter.getCurrentList();
        for (int i = 0; users != null && i < users.size(); i++) {
            UserData user = users.get(i);
            if (user != null && user.isSelected()) {
                selected.add(user.getFullName());
            }
        }
        return selected;
    }

    @Override
    protected String getSortTypeKey() {
        return SharedPreferencesUtils.SORT_TYPE_SEARCH_USER;
    }

    @Override
    protected SortType.Type getDefaultSortType() {
        return SortType.Type.TOP_ALL;
    }

    @Override
    protected int getEmptyText() {
        return R.string.no_users;
    }

    @Override
    protected int getFailureText() {
        return R.string.search_users_error;
    }
}
