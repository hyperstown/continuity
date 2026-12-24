package eu.toldi.infinityforlemmy.post;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStoreOwner;
import androidx.paging.LoadState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.postfilter.PostFilter;

/** The posts that the user goes through by swiping on the post screen. It starts with those of a list and loads the next ones. */
public final class PostPagerViewModel extends ViewModel {

    private final FeedLoaders loaders;
    private final MutableLiveData<List<Post>> posts = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<LoadState> state = new MutableLiveData<>(new LoadState.NotLoading(true));
    @Nullable
    private PostFeed feed;
    @Nullable
    private PostFilter filter;
    private SortType sortType;
    private FeedLoader loader;
    /** Up to where the loader's posts are used. While something loads, this belongs to the thread that does it. */
    private int position;

    private PostPagerViewModel(FeedLoaders loaders) {
        this.loaders = loaders;
    }

    public static PostPagerViewModel of(ViewModelStoreOwner owner, FeedLoaders loaders) {
        return new ViewModelProvider(owner, new ViewModelProvider.NewInstanceFactory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> type) {
                return (T) new PostPagerViewModel(loaders);
            }
        }).get(PostPagerViewModel.class);
    }

    /**
     * @param posts  what the list shows
     * @param filter applies besides the filters that the user saved for this feed
     * @param loader the loader of the list, which goes on where the list stopped; null if it is gone
     */
    public void start(List<Post> posts, PostFeed feed, @Nullable PostFilter filter, SortType sortType, @Nullable FeedLoader loader) {
        this.feed = feed;
        this.filter = filter;
        this.sortType = sortType;
        this.loader = loader == null ? loaders.create(feed, sortType, filter, posts) : loader;
        position = this.loader.positionAfter(posts.isEmpty() ? null : posts.get(posts.size() - 1));
        this.posts.setValue(new ArrayList<>(posts));
        state.setValue(new LoadState.NotLoading(false));
    }

    /** Where the posts come from; null if there is no list. */
    @Nullable
    public PostFeed getFeed() {
        return feed;
    }

    @Nullable
    public PostFilter getFilter() {
        return filter;
    }

    public SortType getSortType() {
        return sortType;
    }

    /** All posts so far. New ones are added at the end. */
    public LiveData<List<Post>> getPosts() {
        return posts;
    }

    public LiveData<LoadState> getState() {
        return state;
    }

    /** Does nothing if more posts are already on their way, or if there are none. */
    public void loadMore() {
        LoadState current = state.getValue();
        if (current instanceof LoadState.Loading || current.getEndOfPaginationReached()) {
            return;
        }
        state.setValue(LoadState.Loading.INSTANCE);
        List<Post> before = posts.getValue();
        PostPagingSource.LOADERS.execute(() -> load(before));
    }

    private void load(List<Post> before) {
        Set<Post> all = new LinkedHashSet<>(before);
        try {
            boolean isAtEnd;
            do {
                List<Post> page = loader.load(position);
                position += page.size();
                for (Post post : page) {
                    if (loader.stillShows(post)) {
                        all.add(post);
                    }
                }
                isAtEnd = page.isEmpty() || loader.endsAt(position);
            } while (all.size() == before.size() && !isAtEnd);
            if (all.size() > before.size()) {
                posts.postValue(new ArrayList<>(all));
            }
            state.postValue(new LoadState.NotLoading(isAtEnd));
        } catch (LoadFailure failure) {
            state.postValue(new LoadState.Error(failure));
        }
    }
}
