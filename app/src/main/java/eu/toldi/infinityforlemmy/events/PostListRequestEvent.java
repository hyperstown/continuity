package eu.toldi.infinityforlemmy.events;

import androidx.annotation.NonNull;

import eu.toldi.infinityforlemmy.post.PostPagerViewModel;

/** Asks a list to hand its posts to the post screen, so that the user can swipe from post to post. */
public final class PostListRequestEvent {
    /** The number of the list, see {@code ViewPostDetailActivity.EXTRA_POST_FRAGMENT_ID}. */
    public final long listId;
    @NonNull
    public final PostPagerViewModel receiver;

    public PostListRequestEvent(long listId, @NonNull PostPagerViewModel receiver) {
        this.listId = listId;
        this.receiver = receiver;
    }
}
