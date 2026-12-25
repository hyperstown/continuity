package eu.toldi.infinityforlemmy.markdown;

import static org.junit.Assert.assertEquals;

import org.commonmark.node.Code;
import org.commonmark.node.Node;
import org.commonmark.node.Text;
import org.junit.Test;

public class TitleMarkdownTest {
    /** The title with the names of the nodes around their words. */
    private static String tree(String title) {
        StringBuilder out = new StringBuilder();
        for (Node node = TitleMarkdown.parse(title).getFirstChild(); node != null; node = node.getNext()) {
            write(node, out);
        }
        return out.toString();
    }

    private static void write(Node node, StringBuilder out) {
        if (node instanceof Text) {
            out.append(((Text) node).getLiteral());
            return;
        }
        out.append(node.getClass().getSimpleName()).append('(');
        if (node instanceof Code) {
            out.append(((Code) node).getLiteral());
        }
        for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
            write(child, out);
        }
        out.append(')');
    }

    @Test
    public void wordsCanBeStressedStruckOrCode() {
        assertEquals("Emphasis(One) and Emphasis(two)", tree("*One* and _two_"));
        assertEquals("StrongEmphasis(One) and StrongEmphasis(two)", tree("**One** and __two__"));
        assertEquals("Strikethrough(Sold) Code(cat *.txt)", tree("~~Sold~~ `cat *.txt`"));
        assertEquals("StrongEmphasis(All Emphasis(of) it)", tree("**All *of* it**"));
    }

    @Test
    public void theRestOfMarkdownStaysAsItWasTyped() {
        for (String title : new String[] {
                "# Not a heading", "> Not a quote", "- Not a list", "1. Not a list", "* Not a list", "---", "    Not code",
                "[A link](https://example.org) *", "![A picture](https://example.org/a.png) _", "[Solved]: thanks! ~", "<b>Not bold</b> *",
                "R&amp;D *", "^up^ and ~down~", "5 * 4 * 3", "snake_case_name", "A \\ B `",
        }) {
            assertEquals(title.trim(), tree(title));
        }
    }
}
