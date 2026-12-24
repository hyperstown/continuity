package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.fragments.CommunityPickerFragment;

/** Picks several communities, from the ones that the current account follows or from a search. */
public class CommunityPickerActivity extends ThingListActivity {
    /** The full names of the picked communities, both for this screen and in its result. */
    public static final String EXTRA_COMMUNITIES = "communities";
    private static final int SEARCH_REQUEST_CODE = 1;

    private final MutableLiveData<Set<String>> picked = new MutableLiveData<>();

    /** @param picked the full names of the communities that are picked at first */
    public static Intent intent(Context context, Collection<String> picked) {
        return new Intent(context, CommunityPickerActivity.class)
                .putStringArrayListExtra(EXTRA_COMMUNITIES, new ArrayList<>(picked));
    }

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    @Override
    int[] getListTitles() {
        return new int[]{R.string.community_multiselection_activity_label};
    }

    @Override
    CommunityPickerFragment createList(int position) {
        return new CommunityPickerFragment();
    }

    @Override
    int getMenu() {
        return R.menu.community_picker_activity;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // The list may be shown again within super.onCreate.
        pick(savedInstanceState == null ? getIntent().getStringArrayListExtra(EXTRA_COMMUNITIES)
                : savedInstanceState.getStringArrayList(EXTRA_COMMUNITIES));
        super.onCreate(savedInstanceState);
    }

    /** The full names of the picked communities, in alphabetical order. */
    public LiveData<Set<String>> getPicked() {
        return picked;
    }

    public void toggle(String fullName) {
        Set<String> names = copyPicked();
        if (!names.remove(fullName)) {
            names.add(fullName);
        }
        picked.setValue(names);
    }

    private void pick(@Nullable Collection<String> more) {
        Set<String> names = copyPicked();
        if (more != null) {
            names.addAll(more);
        }
        picked.setValue(names);
    }

    private Set<String> copyPicked() {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (picked.getValue() != null) {
            names.addAll(picked.getValue());
        }
        return names;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArrayList(EXTRA_COMMUNITIES, new ArrayList<>(copyPicked()));
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_find_others_community_picker_activity) {
            startActivityForResult(new Intent(this, SearchActivity.class)
                    .putExtra(SearchActivity.EXTRA_SEARCH_ONLY_SUBREDDITS, true)
                    .putExtra(SearchActivity.EXTRA_IS_MULTI_SELECTION, true), SEARCH_REQUEST_CODE);
            return true;
        } else if (item.getItemId() == R.id.action_save_community_picker_activity) {
            setResult(RESULT_OK, new Intent().putStringArrayListExtra(EXTRA_COMMUNITIES, new ArrayList<>(copyPicked())));
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SEARCH_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            pick(data.getStringArrayListExtra(SearchActivity.RETURN_EXTRA_SELECTED_SUBREDDIT_NAMES));
        }
    }
}
