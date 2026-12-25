package eu.toldi.infinityforlemmy.markdown;

import static org.junit.Assert.assertEquals;

import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Code;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.junit.Test;

import java.util.Arrays;

public class LemmyMarkdownTest {
    private static final Parser PARSER = LemmyMarkdown.configure(Parser.builder()
            .extensions(Arrays.asList(StrikethroughExtension.create(), TablesExtension.create()))).build();

    /** The document as nested node names, with the text of Text and Code nodes and the destinations of links in parentheses. */
    private static String tree(String markdown) {
        StringBuilder out = new StringBuilder();
        dump(PARSER.parse(markdown), out);
        return out.toString();
    }

    private static void dump(Node parent, StringBuilder out) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNext()) {
            if (node.getPrevious() != null) {
                out.append(' ');
            }
            if (node instanceof SpoilerBlock) {
                out.append("Spoiler");
            } else if (node instanceof ScriptNode) {
                out.append(((ScriptNode) node).isSuperscript() ? "Sup" : "Sub");
            } else if (node instanceof FootnoteMention) {
                out.append("Mention");
            } else if (node instanceof RubyNode) {
                out.append("Ruby");
            } else {
                out.append(node.getClass().getSimpleName());
            }
            if (node instanceof Text) {
                out.append('(').append(((Text) node).getLiteral()).append(')');
            } else if (node instanceof Code) {
                out.append('(').append(((Code) node).getLiteral()).append(')');
            } else if (node.getFirstChild() != null) {
                if (node instanceof Link) {
                    out.append('(').append(((Link) node).getDestination()).append(')');
                }
                out.append('[');
                dump(node, out);
                out.append(']');
            }
        }
    }

    @Test
    public void spoilerHoldsTheLinesUpToItsClosingFence() {
        assertEquals("Paragraph[Text(Intro)] Spoiler[Title[Text(Plot twist)] Paragraph[Text(The butler did it)]] Paragraph[Text(After)]",
                tree("Intro\n\n::: spoiler Plot twist\nThe butler did it\n:::\n\nAfter"));
    }

    @Test
    public void spoilerHoldsParagraphsListsAndQuotes() {
        assertEquals("Spoiler[Title[Text(List)] Paragraph[Text(First)] BulletList[ListItem[Paragraph[Text(a)]] ListItem[Paragraph[Text(b)]]]"
                        + " BlockQuote[Paragraph[Text(quote)]]] Paragraph[Text(Outside)]",
                tree("::: spoiler List\nFirst\n\n- a\n- b\n\n> quote\n:::\nOutside"));
        assertEquals("Spoiler[Title[Text(code)] FencedCodeBlock]", tree("::: spoiler code\n```\nfoo\n```\n:::"));
    }

    @Test
    public void spoilerTitleIsInlineMarkdown() {
        assertEquals("Spoiler[Title[StrongEmphasis[Text(Bold)] Text( title)] Paragraph[Text(x)]]",
                tree("::: spoiler **Bold** title\nx\n:::"));
    }

    @Test
    public void spoilerCanFollowTextOnTheNextLine() {
        assertEquals("Paragraph[Text(Text before)] Spoiler[Title[Text(t)] Paragraph[Text(hidden)]]",
                tree("Text before\n::: spoiler t\nhidden\n:::"));
        assertEquals("Spoiler[Title[Text(t)] Paragraph[Text(x)]]", tree(":::spoiler t\nx\n:::"));
    }

    @Test
    public void unclosedSpoilerRunsToTheEndOfItsContainer() {
        assertEquals("Spoiler[Title[Text(t)] Paragraph[Text(hidden)] Paragraph[Text(still hidden)]]",
                tree("::: spoiler t\nhidden\n\nstill hidden"));
        assertEquals("BlockQuote[Spoiler[Title[Text(t)] Paragraph[Text(hidden)]] Paragraph[Text(after)]]",
                tree("> ::: spoiler t\n> hidden\n> :::\n> after"));
    }

    @Test
    public void spoilerWithoutTitleGetsTheDefaultOne() {
        assertEquals("Spoiler[Title Paragraph[Text(x)]]", tree("::: spoiler\nx\n:::"));
    }

    @Test
    public void colonsOutsideASpoilerStayText() {
        assertEquals("Paragraph[Text(Ratio 3:2) SoftLineBreak Text(:::) SoftLineBreak Text(end)]", tree("Ratio 3:2\n:::\nend"));
        assertEquals("Paragraph[Text(::: spoilers ahead)]", tree("::: spoilers ahead"));
    }

    @Test
    public void nestedSpoilersCloseLikeLemmys() {
        // markdown-it-container closes the outer block at the first fence at least as long as its own.
        assertEquals("Spoiler[Title[Text(outer)] Spoiler[Title[Text(inner)] Paragraph[Text(x)]]] Paragraph[Text(y) SoftLineBreak Text(:::)]",
                tree("::: spoiler outer\n::: spoiler inner\nx\n:::\ny\n:::"));
        assertEquals("Spoiler[Title[Text(outer)] Spoiler[Title[Text(inner)] Paragraph[Text(x)]] Paragraph[Text(y)]]",
                tree("::::: spoiler outer\n::: spoiler inner\nx\n:::\ny\n:::::"));
    }

    @Test
    public void superscriptAndSubscript() {
        assertEquals("Paragraph[Text(x) Sup[Text(2)] Text( and H) Sub[Text(2)] Text(O)]", tree("x^2^ and H~2~O"));
        assertEquals("Paragraph[Sub[Text(<x>)]]", tree("~<x>~"));
    }

    @Test
    public void scriptsCannotContainSpaces() {
        assertEquals("Paragraph[Text(It takes ~5 minutes, maybe ~10 and 2^10 or 3^4)]",
                tree("It takes ~5 minutes, maybe ~10 and 2^10 or 3^4"));
        assertEquals("Paragraph[Text(^^ cute ^^)]", tree("^^ cute ^^"));
    }

    @Test
    public void doubleTildesStayStrikethrough() {
        assertEquals("Paragraph[Strikethrough[Text(gone)] Text( and ~~~)]", tree("~~gone~~ and ~~~"));
    }

    @Test
    public void scriptsAreNotFoundInCodeOrUrls() {
        assertEquals("Paragraph[Code(a^b^) Text( and)] FencedCodeBlock", tree("`a^b^` and\n\n```\nc~d~\n```"));
        assertEquals("Paragraph[Text(https://git.sr.ht/~sircmpwn/hare~x and www.example.com/~a~ and example.org/~b~)]",
                tree("https://git.sr.ht/~sircmpwn/hare~x and www.example.com/~a~ and example.org/~b~"));
    }

    @Test
    public void footnotesComeAtTheEnd() {
        assertEquals("Paragraph[Text(Tea) Mention[Text([1])] Text( and milk) Mention[Text([2])] Text(.)] Paragraph[Text(More)] ThematicBreak"
                        + " OrderedList[ListItem[Paragraph[Text(Black)]] ListItem[Paragraph[Text(Or none)]]]",
                tree("Tea[^b] and milk[^1].\n\n[^1]: Or none\n[^b]: Black\n\nMore"));
        assertEquals("Paragraph[Text(Example) Mention[Text([1])]] ThematicBreak OrderedList[ListItem[Paragraph[Text(Footnote)]]]",
                tree("Example^[Footnote]"));
    }

    @Test
    public void footnotesCanBeLong() {
        assertEquals("Paragraph[Text(Tea) Mention[Text([1])]] Paragraph[Text(After)] ThematicBreak OrderedList[ListItem["
                        + "Paragraph[Text(Black) SoftLineBreak Text(or green)] BulletList[ListItem[Paragraph[Text(warm)]]]]]",
                tree("Tea[^1]\n\n[^1]: Black\nor green\n\n    - warm\n\nAfter"));
        assertEquals("Paragraph[Text(Tea) Mention[Text([1])] Text( and)] ThematicBreak OrderedList[ListItem[Paragraph["
                        + "Text(See ) Link(https://example.org)[Text(this)] Text( [now])]]]",
                tree("Tea^[See [this](https://example.org) [now]] and"));
    }

    @Test
    public void footnotesCanBeMentionedTwiceAndInFootnotes() {
        assertEquals("Paragraph[Mention[Text([1])] Mention[Text([1:1])]] ThematicBreak"
                        + " OrderedList[ListItem[Paragraph[Text(a) Mention[Text([2])]]] ListItem[Paragraph[Text(b)]]]",
                tree("[^1][^1]\n\n[^1]: a[^2]\n[^2]: b\n[^3]: never mentioned"));
    }

    @Test
    public void whatOnlyLooksLikeAFootnoteStays() {
        assertEquals("Paragraph[Text(Tea[^1] ^[ and [^ 2])]", tree("Tea[^1] ^[ and [^ 2]"));
        assertEquals("Paragraph[Code([^1])] ThematicBreak", tree("`[^1]`\n\n[^1]: a\n\n---"));
        assertEquals("Paragraph[Text(x) Sup[Text(2)] Text( and [y])]", tree("x^2^ and [y]"));
    }

    @Test
    public void rubyHasASmallTextAbove() {
        assertEquals("Paragraph[Text(A ) Ruby[Text(Ruby(text))] Text(.)]", tree("A {Ruby|text}."));
        assertEquals("Paragraph[Ruby[Text(漢(かん))] Ruby[Text(字(じ))]]", tree("{漢字|かん|じ}"));
        assertEquals("Paragraph[Ruby[Text(漢字(a|b|c))]]", tree("{漢字|a|b|c}"));
        assertEquals("Paragraph[Text({a} {|b} {c|})]", tree("{a} {|b} {c|}"));
    }

    @Test
    public void namesAreLinks() {
        assertEquals("Paragraph[Text(Ask ) Link(/c/tea@a.test)[Text(!tea@a.test)] Text( or ) StrongEmphasis[Link(/u/ann@b.test)[Text(@ann@b.test)]]"
                + " Text(.)]", tree("Ask !tea@a.test or **@ann@b.test**."));
        assertEquals("Paragraph[Link(/c/tea@a.test)[Text(/c/tea@a.test)] Text(, ) Link(/c/tea@a.test)[Text(/m/tea@a.test)] Text( or )"
                + " Link(/u/ann@b.test)[Text(/u/ann@b.test)]]", tree("/c/tea@a.test, /m/tea@a.test or /u/ann@b.test"));
        assertEquals("Paragraph[Link(/c/\u0447\u0430\u0439@a.test)[Text(!\u0447\u0430\u0439@a.test)]]", tree("!\u0447\u0430\u0439@a.test"));
    }

    @Test
    public void namesAreNotFoundInWordsCodeOrLinks() {
        String text = "me@a.test, wow!tea@a.test, !tea, @ann and https://a.test/c/tea@b.test?to=@ann@b.test";
        assertEquals("Paragraph[Text(" + text + ")]", tree(text));
        assertEquals("Paragraph[Code(!tea@a.test) Text( and ) Link(https://a.test)[Text(!tea@a.test)]]", tree("`!tea@a.test` and [!tea@a.test](https://a.test)"));
    }

    @Test
    public void htmlShowsAsTyped() {
        assertEquals("Paragraph[Text(Run ssh <user>@host)] Paragraph[Text(<div>) SoftLineBreak Text(block) SoftLineBreak Text(</div>)]",
                tree("Run ssh <user>@host\n\n<div>\nblock\n</div>"));
    }

    @Test
    public void previewTextHasNoSyntaxAndNoSpoilerContent() {
        assertEquals("Intro bold link\n▶ Ending\n• one\n• two\n1. first\n2. second\ncode x2\na b\n1 2",
                LemmyMarkdown.toPreviewText("Intro **bold** [link](https://x.y)\n\n::: spoiler Ending\nThe butler did it\n:::\n\n"
                        + "- one\n- two\n\n1. first\n2. second\n\n`code` x^2^\n\n| a | b |\n|---|---|\n| 1 | 2 |"));
        assertEquals("", LemmyMarkdown.toPreviewText(null));
        assertEquals("", LemmyMarkdown.toPreviewText("  \n"));
    }

    @Test
    public void plainTextIsWhatOneReads() {
        assertEquals("Title\n\nFirst line and second\nthird link\n\nEnding\n\nThe butler did it\n\nTwice\n\n• one\n• two\n\nLast words",
                LemmyMarkdown.toPlainText("# Title\n\nFirst *line*\nand second  \nthird [link](https://x.y)\n\n::: spoiler Ending\n"
                        + "The butler did it\n\nTwice\n:::\n\n- one\n- two\n\n> Last **words**"));
        assertEquals("if (a) {\n\n\n    b\n}", LemmyMarkdown.toPlainText("```\nif (a) {\n\n\n    b\n}\n```"));
        assertEquals("a train", LemmyMarkdown.toPlainText("![a train](https://x.y/z.png)"));
        assertEquals("", LemmyMarkdown.toPlainText("![](https://x.y/z.png)"));
    }
}
