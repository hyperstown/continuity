package eu.toldi.infinityforlemmy.fragments;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import java.util.Collections;
import java.util.List;

import eu.toldi.infinityforlemmy.AppComponent;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.LinkedInstancesActivity;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.site.LinkedInstance;

/** The instances that the current one exchanges posts with, or those that its administrators have cut off. */
public class InstanceListFragment extends ThingListFragment<LinkedInstance> {
    private static final String ARE_BLOCKED = "ILFB";

    public static InstanceListFragment of(boolean areBlocked) {
        InstanceListFragment fragment = new InstanceListFragment();
        Bundle arguments = new Bundle();
        arguments.putBoolean(ARE_BLOCKED, areBlocked);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    void inject(AppComponent component) {
        component.inject(this);
    }

    /** The lists of the screen come in one answer. */
    @Override
    LoadingViewModel<List<LinkedInstance>> getLoader() {
        LemmyAPI api = retrofit.getRetrofit().create(LemmyAPI.class);
        return LoadingViewModel.of(activity, executor,
                listener -> ApiCall.start(api.getFederatedInstances(), LinkedInstance::read, listener));
    }

    @Override
    LiveData<List<LinkedInstance>> find(String query) {
        boolean areBlocked = requireArguments().getBoolean(ARE_BLOCKED);
        MediatorLiveData<List<LinkedInstance>> found = new MediatorLiveData<>();
        // Until there is an answer the list is empty, so that a failure shows in its place.
        found.setValue(Collections.emptyList());
        found.addSource(getLoader().getData(), all -> found.setValue(LinkedInstance.find(all, query, areBlocked)));
        return found;
    }

    @Override
    int getEmptyText() {
        return R.string.no_instances;
    }

    @Override
    ThingListAdapter<LinkedInstance> createAdapter() {
        return new ThingListAdapter<>(activity, theme, theme.getPrimaryTextColor(), null, new ThingListAdapter.Content<>() {
            @Override
            public Object getId(LinkedInstance instance) {
                return instance.getId();
            }

            @Override
            public String getName(LinkedInstance instance) {
                return instance.getDomain();
            }

            @Override
            public String getDetail(LinkedInstance instance) {
                return instance.getSoftware();
            }

            @Override
            public boolean hasIcons() {
                return false;
            }

            @Override
            public int getButtonIcon(LinkedInstance instance) {
                return 0;
            }

            @Override
            public void onOpen(@Nullable LinkedInstance instance) {
                if (instance != null) {
                    ((LinkedInstancesActivity) activity).open(instance);
                }
            }
        });
    }
}
