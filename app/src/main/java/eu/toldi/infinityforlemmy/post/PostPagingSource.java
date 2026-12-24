package eu.toldi.infinityforlemmy.post;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.paging.ListenableFuturePagingSource;
import androidx.paging.PagingState;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.ListeningExecutorService;
import com.google.common.util.concurrent.MoreExecutors;

import java.util.List;
import java.util.concurrent.Executors;

import eu.toldi.infinityforlemmy.apis.LoadFailure;

/** Hands the posts of a loader to a list. Its keys are positions in the loader. */
final class PostPagingSource extends ListenableFuturePagingSource<Integer, Post> {
    /** Loading waits for the network, which would keep the threads of a common pool from other work. */
    static final ListeningExecutorService LOADERS = MoreExecutors.listeningDecorator(Executors.newCachedThreadPool());

    private final FeedLoader loader;

    PostPagingSource(FeedLoader loader) {
        this.loader = loader;
    }

    @Nullable
    @Override
    public Integer getRefreshKey(@NonNull PagingState<Integer, Post> state) {
        return null;
    }

    @NonNull
    @Override
    public ListenableFuture<LoadResult<Integer, Post>> loadFuture(@NonNull LoadParams<Integer> params) {
        int position = params.getKey() == null ? 0 : params.getKey();
        return LOADERS.submit(() -> {
            try {
                List<Post> posts = loader.load(position);
                int next = position + posts.size();
                return new LoadResult.Page<>(posts, null, posts.isEmpty() || loader.endsAt(next) ? null : next);
            } catch (LoadFailure failure) {
                return new LoadResult.Error<>(failure);
            }
        });
    }
}
