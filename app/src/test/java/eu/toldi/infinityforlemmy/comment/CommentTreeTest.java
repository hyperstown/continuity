package eu.toldi.infinityforlemmy.comment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Comments are named by their paths: "1.2" stands for comment 2, which answers comment 1. "1:5" has five replies, "1!" is removed. */
public class CommentTreeTest {
    private static Comment comment(String name) {
        String[] parts = name.replace("!", "").split(":");
        String path = parts[0];
        int id = Integer.parseInt(path.substring(path.lastIndexOf('.') + 1));
        int replies = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
        String removed = name.endsWith("!") ? ",\"removed\":true" : "";
        try {
            return Comment.read(new JSONObject("{\"comment\":{\"id\":" + id + ",\"content\":\"Text " + id + "\","
                    + "\"published\":\"2023-06-01T10:00:00Z\",\"ap_id\":\"https://home.test/comment/" + id + "\",\"path\":\"0." + path + "\"" + removed + "},"
                    + "\"creator\":{\"id\":7,\"name\":\"bob\",\"actor_id\":\"https://home.test/u/bob\"},"
                    + "\"post\":{\"id\":5,\"name\":\"Tea\",\"creator_id\":8},"
                    + "\"community\":{\"id\":3,\"name\":\"tea\",\"actor_id\":\"https://home.test/c/tea\"},"
                    + "\"counts\":{\"upvotes\":1,\"downvotes\":0,\"child_count\":" + replies + "}}"));
        } catch (JSONException e) {
            throw new AssertionError(e);
        }
    }

    private static List<Comment> comments(String... names) {
        List<Comment> comments = new ArrayList<>();
        for (String name : names) {
            comments.add(comment(name));
        }
        return comments;
    }

    private static CommentTree tree(String... names) {
        CommentTree tree = new CommentTree(false, comment -> true);
        tree.show(comments(names), null);
        return tree;
    }

    /** One line for each: the id, after a space for each level. "+3" stands for three replies that are not here. */
    private static String describe(CommentTree tree) {
        StringBuilder text = new StringBuilder();
        for (DiscussionLine line : tree.lines()) {
            if (text.length() > 0) {
                text.append('\n');
            }
            if (line instanceof DiscussionLine.Shown) {
                DiscussionLine.Shown shown = (DiscussionLine.Shown) line;
                text.append(repeat(shown.getDepth())).append(shown.getComment().getId());
                text.append(shown.getFold() == DiscussionLine.Fold.OPEN ? "" : shown.getFold() == DiscussionLine.Fold.ALL ? " folded" : " closed");
            } else if (line instanceof DiscussionLine.More) {
                DiscussionLine.More more = (DiscussionLine.More) line;
                text.append(repeat(more.getDepth())).append("+").append(more.getCount());
                text.append(more.getLoading() == DiscussionLine.Loading.NOT_YET ? "" : " " + more.getLoading());
            } else if (line instanceof DiscussionLine.Continuation) {
                text.append(repeat(((DiscussionLine.Continuation) line).getDepth())).append("...");
            } else {
                text.append(line);
            }
        }
        return text.toString();
    }

    private static String repeat(int depth) {
        return String.join("", Collections.nCopies(depth, " "));
    }

    private static String lines(String... lines) {
        return String.join("\n", lines);
    }

    @Test
    public void putsRepliesBelowWhatTheyAnswer() {
        // The instance sends all comments on the post first, and then all replies to them.
        assertEquals(lines("1", " 3", "  6", " 4", "2", " 5"), describe(tree("1:3", "2:1", "1.3:1", "1.4", "2.5", "1.3.6")));
        assertEquals("", describe(tree()));
        assertTrue(tree().isEmpty());
    }

    @Test
    public void tellsHowManyRepliesAreBelowTheDeepestLevel() {
        String path = "1";
        List<String> names = new ArrayList<>();
        for (int depth = 0; depth < CommentTree.LEVELS; depth++) {
            // Eleven comments below each other, of which the instance sends eight
            names.add(path + ":" + (10 - depth));
            path += "." + (depth + 2);
        }
        CommentTree tree = tree(names.toArray(new String[0]));
        assertEquals(lines("1", " 2", "  3", "   4", "    5", "     6", "      7", "       8", "        +3"), describe(tree));

        tree.setLoading(8, DiscussionLine.Loading.NOW);
        assertTrue(describe(tree).endsWith("+3 NOW"));
        tree.setLoading(8, DiscussionLine.Loading.FAILED);
        assertTrue(describe(tree).endsWith("+3 FAILED"));

        tree.add(comments("1.2.3.4.5.6.7.8:3", "1.2.3.4.5.6.7.8.9:2", "1.2.3.4.5.6.7.8.9.10:1", "1.2.3.4.5.6.7.8.9.10.11"), 8);
        assertTrue(describe(tree).endsWith(lines("       8", "        9", "         10", "          11")));
    }

    @Test
    public void aThreadGoesOnElsewhereWhenItGetsTooDeep() {
        StringBuilder path = new StringBuilder("1");
        List<Comment> first = new ArrayList<>();
        List<Comment> second = new ArrayList<>();
        for (int depth = 0; depth < 13; depth++) {
            (depth < CommentTree.LEVELS ? first : second).add(comment(path + ":" + (12 - depth)));
            path.append('.').append(depth + 2);
        }
        CommentTree tree = new CommentTree(false, comment -> true);
        tree.show(first, null);
        tree.add(second, 8);
        String[] lines = describe(tree).split("\n");
        assertEquals("          11", lines[10]);
        assertEquals("           ...", lines[11]);
        assertEquals(12, lines.length);
    }

    @Test
    public void doesNotOfferWhatTheInstanceKeepsToItself() {
        // Comment 1 has three replies, but two are from people whom the user has blocked.
        assertEquals(lines("1", " 2"), describe(tree("1:3", "1.2")));
    }

    @Test
    public void aFullAnswerCanBeCutOffAnywhere() {
        List<Comment> answer = new ArrayList<>();
        for (int i = 1; i <= CommentTree.MAX_ANSWER - 3; i++) {
            answer.add(comment(i + (i == 1 ? ":3" : i == 2 ? ":4" : i == 3 ? ":1" : "")));
        }
        // The replies to comment 1 are all there, except for one that the instance leaves out, those to comment 2 are cut off.
        answer.addAll(comments("1.901", "1.902", "2.903"));
        CommentTree tree = new CommentTree(false, comment -> true);
        tree.show(answer, null);
        assertTrue(describe(tree).startsWith(lines("1", " 901", " 902", "2", " 903", " +3", "3", " +1", "4", "5")));

        // Nothing is left that could come.
        tree.add(comments("2:4", "2.903", "2.904"), 2);
        assertTrue(describe(tree).startsWith(lines("1", " 901", " 902", "2", " 903", " 904", "3", " +1")));
    }

    @Test
    public void leavesOutWhatTheUserDoesNotWant() {
        Set<Integer> unwanted = new HashSet<>();
        CommentTree tree = new CommentTree(false, comment -> !unwanted.contains(comment.getId()));
        tree.show(comments("1:2", "2", "1.3:1", "1.3.4"), null);
        unwanted.add(3);
        tree.filterAgain();
        assertEquals(lines("1", "2"), describe(tree));
        unwanted.clear();
        tree.filterAgain();
        assertEquals(lines("1", " 3", "  4", "2"), describe(tree));
    }

    @Test
    public void folds() {
        CommentTree tree = tree("1:3", "2", "1.3:1", "1.4", "1.3.5");
        tree.toggle(3);
        assertEquals(lines("1", " 3 folded", " 4", "2"), describe(tree));
        tree.toggle(1);
        assertEquals(lines("1 folded", "2"), describe(tree));
        // What was folded before stays so.
        tree.toggle(1);
        assertEquals(lines("1", " 3 folded", " 4", "2"), describe(tree));
        tree.reveal(5);
        assertEquals(lines("1", " 3", "  5", " 4", "2"), describe(tree));
        assertEquals(Integer.valueOf(1), tree.foldThread(5));
        assertEquals(lines("1 folded", "2"), describe(tree));
        assertNull(tree.foldThread(99));

        // Loading everything again does not change that.
        tree.show(comments("2", "1:3", "1.3:1", "1.4", "1.3.5"), null);
        assertEquals(lines("2", "1 folded"), describe(tree));
    }

    @Test
    public void canStartWithTheCommentsOnThePost() {
        CommentTree tree = new CommentTree(true, comment -> true);
        tree.show(comments("1:2", "2", "1.3:1", "1.3.4"), null);
        assertEquals(lines("1 closed", "2"), describe(tree));
        tree.toggle(1);
        assertEquals(lines("1", " 3", "  4", "2"), describe(tree));
        tree.toggle(1);
        assertEquals(lines("1 folded", "2"), describe(tree));

        // A thread is there to be read.
        tree = new CommentTree(true, comment -> true);
        tree.show(comments("1:2", "1.3:1", "1.3.4"), 1);
        assertEquals(lines("1", " 3", "  4"), describe(tree));
    }

    @Test
    public void aThreadGrowsUpwards() {
        CommentTree tree = new CommentTree(false, comment -> true);
        tree.show(comments("1.2.3:1", "1.2.3.4"), 3);
        assertEquals(Integer.valueOf(3), tree.getTop());
        assertEquals(lines("3", " 4"), describe(tree));

        // Comment 2 has another reply.
        tree.addSingle(comments("1.2:3"));
        assertEquals(Integer.valueOf(2), tree.getTop());
        assertEquals(lines("2", " 3", "  4", " +1"), describe(tree));

        // It does not matter which one is first.
        tree.show(comments("1.2.3:1", "1.2.3.4"), 3);
        tree.addSingle(comments("1:3", "1.2:2"));
        assertEquals(lines("1", " 2", "  3", "   4"), describe(tree));

        // Without the one between them, a comment further up is of no use.
        tree.show(comments("1.2.3:1", "1.2.3.4"), 3);
        tree.addSingle(comments("1:3"));
        assertEquals(lines("3", " 4"), describe(tree));
    }

    @Test
    public void nothingIsLeftOfAThreadWhoseCommentIsMissing() {
        CommentTree tree = new CommentTree(false, comment -> true);
        tree.show(comments(), 3);
        assertEquals("", describe(tree));
    }

    @Test
    public void ownCommentsComeFirst() {
        CommentTree tree = tree("1:2", "2", "1.3", "1.4");
        tree.toggle(1);
        tree.addOwn(comment("1.9"));
        assertEquals(lines("1", " 9", " 3", " 4", "2"), describe(tree));
        assertEquals(3, tree.get(1).getReplies());
        tree.addOwn(comment("10"));
        assertEquals(lines("10", "1", " 9", " 3", " 4", "2"), describe(tree));
        // It can come twice, once from the screen that sent it and once with the others.
        tree.addOwn(comment("1.9"));
        assertEquals(3, tree.get(1).getReplies());
        tree.show(comments("1:3", "2", "10", "1.3", "1.4", "1.9"), null);
        assertEquals(lines("1", " 3", " 4", " 9", "2", "10"), describe(tree));
    }

    @Test
    public void takesOverChanges() {
        CommentTree tree = tree("1:1", "1.2");
        tree.update(tree.get(2).withVote(1));
        assertEquals(1, tree.get(2).getVote());
        tree.update(comment("3"));
        assertNull(tree.get(3));
    }

    @Test
    public void findsWords() {
        CommentTree tree = tree("1:3", "2", "3!", "13", "1.4:1", "1.23", "1.4.33");
        tree.toggle(1);
        // From top to bottom: 1, 4, 33, 23, 2, 3 (removed), 13
        assertEquals(33, tree.find("3", null, true).getId());
        assertEquals(23, tree.find("3", 33, true).getId());
        assertEquals(13, tree.find("text 1", 1, true).getId());
        assertEquals(13, tree.find("3", 23, true).getId());
        assertEquals(33, tree.find("3", 13, true).getId());
        assertEquals(13, tree.find("3", null, false).getId());
        assertEquals(33, tree.find("3", 23, false).getId());
        assertEquals(13, tree.find("3", 33, false).getId());
        assertEquals(2, tree.find("Text 2", 23, true).getId());
        // The only one is found again and again.
        assertEquals(33, tree.find("33", 33, true).getId());
        assertNull(tree.find("coffee", null, true));
        assertNull(tree().find("3", null, true));
    }
}
