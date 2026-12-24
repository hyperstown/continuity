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

/** A list that the instance hands out page by page, such as comments, communities or people. */
public final class ListingViewModel<T> extends ViewModel {

    /** Where the items come from. It lives on when the screen turns, so it must not hold an activity. */
    public interface Listing<T> {
        /** Starts at the beginning. @param sort a sort type as the instance calls it */
        Pages<T> open(String sort);
    }

    /** The items from the beginning to the end. */
    public interface Pages<T> {
        /** Loads what comes next. After a failure, that is the same again. */
        void loadNext(ApiCall.Listener<Page<T>> listener);
    }

    public static final class Page<T> {
        public final List<T> items;
        public final boolean isLast;

        public Page(List<T> items, boolean isLast) {
            this.items = items;
            this.isLast = isLast;
        }
    }

    public interface Request {
        /** @param page the first one is 1 */
        Call<String> page(String sort, int page);
    }

    public interface ItemReader<T> {
        /** Reads one item; null leaves it out of the list. */
        @Nullable
        T read(JSONObject item) throws JSONException;
    }

    private interface Result<T> {
        void loaded(List<T> items, @Nullable Integer nextPage);
    }

    private final MutableLiveData<SortType> sortType;
    private final MutableLiveData<Source<T>> source = new MutableLiveData<>();
    private final LiveData<PagedList<T>> items;

    private ListingViewModel(Listing<T> listing, SortType sortType) {
        this.sortType = new MutableLiveData<>(sortType);
        PagedList.Config config = new PagedList.Config.Builder().setEnablePlaceholders(false).setPageSize(25)
                .setPrefetchDistance(10).setInitialLoadSizeHint(25).build();
        items = Transformations.switchMap(this.sortType, sort -> new LivePagedListBuilder<>(new DataSource.Factory<Integer, T>() {
            @NonNull
            @Override
            public DataSource<Integer, T> create() {
                Source<T> created = new Source<>(listing.open(sort.getType().value));
                source.postValue(created);
                return created;
            }
        }, config).build());
    }

    /** The owner's view model; the other parameters are used only the first time. */
    @SuppressWarnings("unchecked")
    public static <T> ListingViewModel<T> of(ViewModelStoreOwner owner, Listing<T> listing, SortType sortType) {
        return new ViewModelProvider(owner, new ViewModelProvider.NewInstanceFactory() {
            @NonNull
            @Override
            public <V extends ViewModel> V create(@NonNull Class<V> type) {
                return (V) new ListingViewModel<>(listing, sortType);
            }
        }).get(ListingViewModel.class);
    }

    /** The same for a list that comes from one kind of request. The key names it in the answers. */
    public static <T> ListingViewModel<T> of(ViewModelStoreOwner owner, Request request, String key, ItemReader<T> reader,
                                             SortType sortType) {
        return of(owner, sort -> new RequestedPages<>(request, key, reader, sort), sortType);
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
        Source<T> current = source.getValue();
        if (current != null) {
            current.invalidate();
        }
    }

    public void retryLoadingMore() {
        Source<T> current = source.getValue();
        if (current != null && current.failedPage != null) {
            Runnable failedPage = current.failedPage;
            // A second tap must not load the page twice.
            current.failedPage = null;
            failedPage.run();
        }
    }

    public SortType getSortType() {
        return sortType.getValue();
    }

    public void changeSortType(SortType sortType) {
        this.sortType.setValue(sortType);
    }

    private static final class Source<T> extends PageKeyedDataSource<Integer, T> {
        private final MutableLiveData<NetworkState> initialState = new MutableLiveData<>();
        private final MutableLiveData<NetworkState> paginationState = new MutableLiveData<>();
        private final MutableLiveData<Boolean> isEmpty = new MutableLiveData<>();
        private final Pages<T> pages;
        /** Loads the page again that has failed. */
        private volatile Runnable failedPage;

        Source(Pages<T> pages) {
            this.pages = pages;
        }

        @Override
        public void loadInitial(@NonNull LoadInitialParams<Integer> params, @NonNull LoadInitialCallback<Integer, T> callback) {
            load(1, initialState, (loaded, nextPage) -> {
                callback.onResult(loaded, null, nextPage);
                isEmpty.postValue(loaded.isEmpty());
            }, null);
        }

        @Override
        public void loadBefore(@NonNull LoadParams<Integer> params, @NonNull LoadCallback<Integer, T> callback) {
            // The list always starts with the first page.
        }

        @Override
        public void loadAfter(@NonNull LoadParams<Integer> params, @NonNull LoadCallback<Integer, T> callback) {
            load(params.key, paginationState, callback::onResult, () -> loadAfter(params, callback));
        }

        private void load(int page, MutableLiveData<NetworkState> state, Result<T> result, @Nullable Runnable retry) {
            state.postValue(NetworkState.LOADING);
            pages.loadNext(new ApiCall.Listener<>() {
                @Override
                public void onSuccess(Page<T> loaded) {
                    result.loaded(loaded.items, loaded.isLast ? null : page + 1);
                    state.postValue(NetworkState.LOADED);
                }

                @Override
                public void onFailure(LoadFailure failure) {
                    failedPage = retry;
                    state.postValue(NetworkState.failed(failure));
                }
            });
        }
    }

    private static final class RequestedPages<T> implements Pages<T> {
        /** How many pages in a row may turn out empty because all their items were left out. */
        private static final int MAX_EMPTY_PAGES = 5;

        private final Request request;
        private final String key;
        private final ItemReader<T> reader;
        private final String sort;
        private int nextPage = 1;

        RequestedPages(Request request, String key, ItemReader<T> reader, String sort) {
            this.request = request;
            this.key = key;
            this.reader = reader;
            this.sort = sort;
        }

        @Override
        public void loadNext(ApiCall.Listener<Page<T>> listener) {
            loadNext(0, listener);
        }

        /** @param emptyPages how many there were just before */
        private void loadNext(int emptyPages, ApiCall.Listener<Page<T>> listener) {
            ApiCall.start(request.page(sort, nextPage), this::read, new ApiCall.Listener<>() {
                @Override
                public void onSuccess(Page<T> page) {
                    nextPage++;
                    if (page.items.isEmpty() && !page.isLast && emptyPages < MAX_EMPTY_PAGES) {
                        loadNext(emptyPages + 1, listener);
                    } else {
                        listener.onSuccess(page);
                    }
                }

                @Override
                public void onFailure(LoadFailure failure) {
                    listener.onFailure(failure);
                }
            });
        }

        private Page<T> read(String body) throws JSONException {
            JSONArray listed = new JSONObject(body).getJSONArray(key);
            List<T> items = new ArrayList<>();
            for (int i = 0; i < listed.length(); i++) {
                try {
                    T item = reader.read(listed.getJSONObject(i));
                    if (item != null) {
                        items.add(item);
                    }
                } catch (JSONException e) {
                    e.printStackTrace();
                }
            }
            // Instances can hand out fewer items than asked for, so only an empty page ends the list.
            return new Page<>(items, listed.length() == 0);
        }
    }
}
