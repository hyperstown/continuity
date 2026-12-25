package eu.toldi.infinityforlemmy.customtheme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import eu.toldi.infinityforlemmy.comment.DiscussionLine;
import eu.toldi.infinityforlemmy.post.Post;

public class ThemeSamplesTest {
    private final ThemeSamples samples = new ThemeSamples("me@home.example", "A title", "Some text", "A comment");

    @Test
    public void hasPostsInEveryState() {
        List<Post> posts = samples.getPosts();
        assertTrue(posts.get(0).isFeaturedInCommunity());
        assertTrue(posts.get(1).isNSFW() && posts.get(1).isLocked() && posts.get(1).isRead());
        assertEquals("https://join-lemmy.org", posts.get(2).getUrl());
    }

    @Test
    public void hasCommentsByEverybodyWhoCanBeToldApart() {
        List<DiscussionLine> lines = samples.getComments();
        Set<Integer> ids = new HashSet<>();
        for (DiscussionLine line : lines) {
            ids.add(((DiscussionLine.Shown) line).getComment().getId());
        }
        assertEquals("the list needs them to be different", lines.size(), ids.size());
        assertEquals(7, ((DiscussionLine.Shown) lines.get(7)).getDepth());
        assertTrue(((DiscussionLine.Shown) lines.get(3)).getComment().isBy("me@home.example"));
    }

    @Test
    public void hasAMessageInEachDirection() {
        assertEquals(2, samples.getMessages().size());
    }
}
