package eu.toldi.infinityforlemmy.events;

import eu.toldi.infinityforlemmy.post.Post;

/** Another screen changed a post or loaded it again, so the lists that contain it should show it as it is now. */
public class PostUpdateEventToPostList {
    public final Post post;

    public PostUpdateEventToPostList(Post post) {
        this.post = post;
    }
}
