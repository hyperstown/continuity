package eu.toldi.infinityforlemmy.markdown;

import org.commonmark.node.CustomBlock;
import org.commonmark.node.CustomNode;

/**
 * A Lemmy spoiler, written as {@code ::: spoiler title}, the hidden content, then {@code :::}.
 * Its first child is the {@link Title}; the children after it are the hidden content.
 */
public class SpoilerBlock extends CustomBlock {
    /** Set while the line that closes this spoiler is parsed. */
    boolean closing;

    /** The spoiler's title, parsed as inline Markdown as Lemmy does. Empty when the author gave none. */
    public static class Title extends CustomNode {
    }

    /** The closing {@code :::} line while parsing; {@link LemmyMarkdown} removes it from the document. */
    static class Fence extends CustomBlock {
    }
}
