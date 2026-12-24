package eu.toldi.infinityforlemmy.post;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Predicate;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelKt;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStoreOwner;
import androidx.paging.Pager;
import androidx.paging.PagingConfig;
import androidx.paging.PagingData;
import androidx.paging.PagingDataTransforms;
import androidx.paging.PagingLiveData;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.filter.FilterPlace;
import eu.toldi.infinityforlemmy.filter.PostFilter;

/** The posts of a list. They stay loaded when the screen turns. */
public final class PostViewModel extends ViewModel {

    private static final class Selection {
        final SortType sortType;
        @Nullable
        final PostFilter filter;

        Selection(SortType sortType, @Nullable PostFilter filter) {
            this.sortType = sortType;
            this.filter = filter;
        }
    }

    /** The next page is loaded when so many posts are left below. */
    private static final int POSTS_AHEAD = 12;

    private final PostFeed feed;
    private final FeedLoaders loaders;
    private final MutableLiveData<Selection> selection;
    /** Posts that left the list after they were loaded, for example because the user hid them. */
    private final MutableLiveData<Set<Integer>> leftOut = new MutableLiveData<>(Collections.emptySet());
    /** Those among them that do not come back before the list is loaded again, whatever happens to them. */
    private final Set<Integer> gone = new HashSet<>();
    private final LiveData<PagingData<Post>> posts;
    private boolean leavesOutReadPosts;
    @Nullable
    private FeedLoader loader;

    private PostViewModel(FeedLoaders loaders, PostFeed feed, SortType sortType, @Nullable PostFilter filter) {
        this.loaders = loaders;
        this.feed = feed;
        selection = new MutableLiveData<>(new Selection(sortType, filter));
        LiveData<PagingData<Post>> loaded = PagingLiveData.cachedIn(Transformations.switchMap(selection, chosen ->
                PagingLiveData.getLiveData(new Pager<>(new PagingConfig(25, POSTS_AHEAD, false),
                        () -> new PostPagingSource(createLoader(chosen))))), ViewModelKt.getViewModelScope(this));
        posts = Transformations.switchMap(leftOut, ids -> Transformations.map(loaded, page ->
                PagingDataTransforms.filter(page, Runnable::run, post -> !ids.contains(post.getId()))));
    }

    /** The owner's view model; the other parameters are used only the first time. */
    public static PostViewModel of(ViewModelStoreOwner owner, FeedLoaders loaders, PostFeed feed, SortType sortType, @Nullable PostFilter filter) {
        return new ViewModelProvider(owner, new ViewModelProvider.NewInstanceFactory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> type) {
                return (T) new PostViewModel(loaders, feed, sortType, filter);
            }
        }).get(PostViewModel.class);
    }

    private FeedLoader createLoader(Selection chosen) {
        loader = loaders.create(feed, chosen.sortType, chosen.filter, Collections.emptyList());
        if (leavesOutReadPosts) {
            loader.leaveOutReadPosts();
        }
        return loader;
    }

    public LiveData<PagingData<Post>> getPosts() {
        return posts;
    }

    /** What loads the posts at the moment. Another screen can continue with it. */
    @Nullable
    public FeedLoader getLoader() {
        return loader;
    }

    public SortType getSortType() {
        return selection.getValue().sortType;
    }

    /** The filter that applies besides those that the user saved for this feed. */
    @Nullable
    public PostFilter getFilter() {
        return selection.getValue().filter;
    }

    public void changeSortType(SortType sortType) {
        selection.setValue(new Selection(sortType, getFilter()));
    }

    public void changeFilter(@Nullable PostFilter filter) {
        selection.setValue(new Selection(getSortType(), filter));
    }

    public void setLeftOut(int postId, boolean isLeftOut) {
        if (gone.contains(postId)) {
            return;
        }
        Set<Integer> ids = new HashSet<>(leftOut.getValue());
        if (isLeftOut ? ids.add(postId) : ids.remove(postId)) {
            leftOut.setValue(ids);
        }
    }

    /** Leaves out the posts that are read by now, also in the pages that are loaded later. */
    public void leaveOutReadPosts() {
        leavesOutReadPosts = true;
        if (loader != null) {
            loader.leaveOutReadPosts();
            leaveOut(Post::isRead);
        }
    }

    /** Leaves out what comes from something that the user has just blocked. The instance leaves it out from now on. */
    public void leaveOutBlocked(Block block) {
        if (!block.fullName.equals(feed.name)) {
            leaveOut(block::covers);
        }
    }

    /**
     * The user saved a filter or deleted one. What the filters allow now, but did not before, comes back when the list is
     * loaded again.
     *
     * @param saved leaves out posts of this feed at once; null for nothing
     */
    public void renewFilters(@Nullable PostFilter saved) {
        if (loader != null) {
            loader.readFiltersAgain();
        }
        if (saved != null && FilterPlace.isFor(saved.places, feed)) {
            leaveOut(post -> !saved.allows(post));
        }
    }

    private void leaveOut(Predicate<Post> condition) {
        if (loader == null) {
            return;
        }
        for (Post post : loader.getLoaded()) {
            if (condition.test(post)) {
                gone.add(post.getId());
            }
        }
        Set<Integer> ids = new HashSet<>(leftOut.getValue());
        ids.addAll(gone);
        leftOut.setValue(ids);
    }
}
