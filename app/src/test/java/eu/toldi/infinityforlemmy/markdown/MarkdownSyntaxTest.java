package eu.toldi.infinityforlemmy.markdown;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.commonmark.node.Node;
import org.commonmark.node.Paragraph;
import org.commonmark.parser.Parser;
import org.junit.Test;

public class MarkdownSyntaxTest {
    @Test
    public void spoilerWithoutSelectionLeavesTheCursorInside() {
        MarkdownSyntax.Edit edit = MarkdownSyntax.spoiler("", 0, 0, "Spoiler");
        assertEquals("::: spoiler Spoiler\n\n:::\n", edit.replacement);
        assertEquals("::: spoiler Spoiler\n".length(), edit.cursor);
    }

    @Test
    public void spoilerWrapsTheSelectionOnLinesOfItsOwn() {
        MarkdownSyntax.Edit edit = MarkdownSyntax.spoiler("Hello world", 6, 11, "Spoiler");
        assertEquals("\n::: spoiler Spoiler\nworld\n:::\n", edit.replacement);
        assertEquals(6 + "\n::: spoiler Spoiler\nworld".length(), edit.cursor);
        assertEquals("::: spoiler S\nb\n:::", MarkdownSyntax.spoiler("a\nb\nc", 2, 3, "S").replacement);
    }

    @Test
    public void lemmyReadsTheSpoilerTheToolbarWrites() {
        Node document = LemmyMarkdown.configure(Parser.builder()).build()
                .parse("Hello " + MarkdownSyntax.spoiler("Hello world", 6, 11, "Spoiler").replacement);
        assertTrue(document.getFirstChild() instanceof Paragraph);
        SpoilerBlock spoiler = (SpoilerBlock) document.getFirstChild().getNext();
        assertEquals("Spoiler", ((org.commonmark.node.Text) spoiler.getFirstChild().getFirstChild()).getLiteral());
        assertNull(spoiler.getNext());
    }
}
