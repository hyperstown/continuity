package eu.toldi.infinityforlemmy.apis;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStoreOwner;
import androidx.paging.DataSource;
import androidx.paging.LivePagedListBuilder;
import androidx.paging.PageKeyedDataSource;
import androidx.paging.PagedList;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.NetworkState;
import eu.toldi.infinityforlemmy.SortType;
import retrofit2.Call;

/** A list of comments, communities or users that the instance hands out page by page. */
public final class ListingViewModel<T> extends ViewModel {

    /** The request for one page. It lives on when the screen turns, so it must not hold an activity. */
    public interface Request {
        Call<String> page(String sort, int page);
    }

    public interface ItemReader<T> {
        /** Reads one item; null leaves it out of the list. */
        @Nullable
        T read(JSONObject item) throws JSONException;
    }

    private interface Result<T> {
        void loaded(List<T> items, Integer nextPage);
    }

    private static final class Page<T> {
        final List<T> items = new ArrayList<>();
        boolean isLast;
    }

    /** How many pages in a row may turn out empty because all their items were left out. */
    private static final int MAX_EMPTY_PAGES = 5;

    private final Request request;
    private final String key;
    private final ItemReader<T> reader;
    private final MutableLiveData<SortType> sortType;
    private final MutableLiveData<Source> source = new MutableLiveData<>();
    private final LiveData<PagedList<T>> items;

    private ListingViewModel(Request request, String key, ItemReader<T> reader, SortType sortType) {
        this.request = request;
        this.key = key;
        this.reader = reader;
        this.sortType = new MutableLiveData<>(sortType);
        PagedList.Config config = new PagedList.Config.Builder().setEnablePlaceholders(false).setPageSize(25)
                .setPrefetchDistance(10).setInitialLoadSizeHint(25).build();
        items = Transformations.switchMap(this.sortType, sort -> new LivePagedListBuilder<>(new DataSource.Factory<Integer, T>() {
            @NonNull
            @Override
            public DataSource<Integer, T> create() {
                Source created = new Source(sort.getType().value);
                source.postValue(created);
                return created;
            }
        }, config).build());
    }

    /** The owner's view model; the other parameters are used only the first time. The key names the list in the answer. */
    @SuppressWarnings("unchecked")
    public static <T> ListingViewModel<T> of(ViewModelStoreOwner owner, Request request, String key, ItemReader<T> reader,
                                             SortType sortType) {
        return new ViewModelProvider(owner, new ViewModelProvider.NewInstanceFactory() {
            @NonNull
            @Override
            public <V extends ViewModel> V create(@NonNull Class<V> type) {
                return (V) new ListingViewModel<>(request, key, reader, sortType);
            }
        }).get(ListingViewModel.class);
    }

    public LiveData<PagedList<T>> getItems() {
        return items;
    }

    /** The state of the first page. */
    public LiveData<NetworkState> getInitialLoadingState() {
        return Transformations.switchMap(source, current -> current.initialState);
    }

    /** The state of the pages after the first one. */
    public LiveData<NetworkState> getPaginationState() {
        return Transformations.switchMap(source, current -> current.paginationState);
    }

    public LiveData<Boolean> isEmpty() {
        return Transformations.switchMap(source, current -> current.isEmpty);
    }

    public void refresh() {
        Source current = source.getValue();
        if (current != null) {
            current.invalidate();
        }
    }

    public void retryLoadingMore() {
        Source current = source.getValue();
        if (current != null && current.failedPage != null) {
            current.failedPage.run();
        }
    }

    public SortType getSortType() {
        return sortType.getValue();
    }

    public void changeSortType(SortType sortType) {
        this.sortType.setValue(sortType);
    }

    private final class Source extends PageKeyedDataSource<Integer, T> {
        private final MutableLiveData<NetworkState> initialState = new MutableLiveData<>();
        private final MutableLiveData<NetworkState> paginationState = new MutableLiveData<>();
        private final MutableLiveData<Boolean> isEmpty = new MutableLiveData<>();
        private final String sort;
        private volatile Runnable failedPage;

        private Source(String sort) {
            this.sort = sort;
        }

        @Override
        public void loadInitial(@NonNull LoadInitialParams<Integer> params, @NonNull LoadInitialCallback<Integer, T> callback) {
            load(1, 0, initialState, (loaded, nextPage) -> {
                callback.onResult(loaded, null, nextPage);
                isEmpty.postValue(loaded.isEmpty());
            });
        }

        @Override
        public void loadBefore(@NonNull LoadParams<Integer> params, @NonNull LoadCallback<Integer, T> callback) {
            // The list always starts with the first page.
        }

        @Override
        public void loadAfter(@NonNull LoadParams<Integer> params, @NonNull LoadCallback<Integer, T> callback) {
            failedPage = () -> loadAfter(params, callback);
            load(params.key, 0, paginationState, callback::onResult);
        }

        private void load(int page, int emptyPages, MutableLiveData<NetworkState> state, Result<T> result) {
            state.postValue(NetworkState.LOADING);
            ApiCall.start(request.page(sort, page), ListingViewModel.this::read, new ApiCall.Listener<>() {
                @Override
                public void onSuccess(Page<T> answer) {
                    if (answer.items.isEmpty() && !answer.isLast && emptyPages < MAX_EMPTY_PAGES) {
                        load(page + 1, emptyPages + 1, state, result);
                        return;
                    }
                    result.loaded(answer.items, answer.isLast ? null : page + 1);
                    state.postValue(NetworkState.LOADED);
                }

                @Override
                public void onFailure(LoadFailure failure) {
                    state.postValue(NetworkState.failed(failure));
                }
            });
        }
    }

    private Page<T> read(String body) throws JSONException {
        JSONArray listed = new JSONObject(body).getJSONArray(key);
        Page<T> page = new Page<>();
        // Instances can hand out fewer items than asked for, so only an empty page ends the list.
        page.isLast = listed.length() == 0;
        for (int i = 0; i < listed.length(); i++) {
            try {
                T item = reader.read(listed.getJSONObject(i));
                if (item != null) {
                    page.items.add(item);
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return page;
    }
}
