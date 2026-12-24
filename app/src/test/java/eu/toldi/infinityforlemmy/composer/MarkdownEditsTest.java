package eu.toldi.infinityforlemmy.composer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.commonmark.node.Node;
import org.commonmark.node.Paragraph;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.junit.Test;

import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown;
import eu.toldi.infinityforlemmy.markdown.SpoilerBlock;

/** In the texts here, "|" stands for the cursor, or two of them for both ends of the selection. */
public class MarkdownEditsTest {
    private interface Action {
        TextEdit apply(String text, int start, int end);
    }

    private static final MarkdownEdits EDITS = MarkdownEdits.INSTANCE;

    private static String after(String marked, Action action) {
        int start = marked.indexOf('|');
        int end = Math.max(marked.lastIndexOf('|') - 1, start);
        String text = marked.replace("|", "");
        TextEdit edit = action.apply(text, start, end);
        StringBuilder changed = new StringBuilder(edit.applyTo(text));
        changed.insert(edit.getSelectionEnd(), '|');
        return (edit.getSelectionStart() == edit.getSelectionEnd() ? changed : changed.insert(edit.getSelectionStart(), '|')).toString();
    }

    private static String surround(String marked, String marker) {
        return after(marked, (text, start, end) -> EDITS.surround(text, start, end, marker));
    }

    private static String quote(String marked) {
        return after(marked, EDITS::quote);
    }

    private static String list(String marked, boolean isOrdered) {
        return after(marked, (text, start, end) -> EDITS.list(text, start, end, isOrdered));
    }

    @Test
    public void anAnswerGoesBelowTheQuote() {
        Action quotation = (text, start, end) -> EDITS.quotation(text, start, end, "One\n\nTwo\n");
        assertEquals("> One\n>\n> Two\n\n|", after("|", quotation));
        assertEquals("a\n\n> One\n>\n> Two\n\n|", after("a|", quotation));
        assertEquals("a\n\n> One\n>\n> Two\n\n|b", after("a\n|b", quotation));
        assertEquals("ab\n\n> One\n>\n> Two\n\n|", after("ab\n\n|", quotation));
        assertEquals("a b\n\n> One\n>\n> Two\n\n| c", after("a |b| c", quotation));
    }

    @Test
    public void markersAreAddedAndTakenAway() {
        assertEquals("a **|b|** c", surround("a |b| c", "**"));
        assertEquals("a |b| c", surround("a **|b|** c", "**"));
        assertEquals("**|**", surround("|", "**"));
        assertEquals("|", surround("**|**", "**"));
    }

    @Test
    public void markersDoNotTouchSpaces() {
        assertEquals("a **|b|**  c", surround("a |b | c", "**"));
        assertEquals("a ~~|b c|~~", surround("a| b c|", "~~"));
    }

    @Test
    public void boldAndItalicAreToldApart() {
        assertEquals("***|b|***", surround("**|b|**", "*"));
        assertEquals("***|b|***", surround("*|b|*", "**"));
        assertEquals("**|b|**", surround("***|b|***", "*"));
        assertEquals("*|b|*", surround("***|b|***", "**"));
        assertEquals("~~~|b|~~~", surround("~~|b|~~", "~"));
    }

    @Test
    public void headingsGoDownThreeLevels() {
        assertEquals("# a|b", after("a|b", EDITS::heading));
        assertEquals("## a|b", after("# a|b", EDITS::heading));
        assertEquals("### a|b", after("## a|b", EDITS::heading));
        assertEquals("a|b", after("### a|b", EDITS::heading));
        assertEquals("x\n# |\ny", after("x\n|\ny", EDITS::heading));
    }

    @Test
    public void everySelectedLineIsQuoted() {
        assertEquals("|> a\n> \n> b|", quote("|a\n\nb|"));
        assertEquals("|a\n\nb|", quote("|> a\n> \n> b|"));
        assertEquals("> ab|", quote("ab|"));
        assertEquals("> |", quote("|"));
    }

    @Test
    public void theLineBelowDoesNotBecomePartOfAQuoteOrList() {
        assertEquals("|> a|\n\nb", quote("|a|\nb"));
        assertEquals("|> a|\n\nb", quote("|a|\n\nb"));
        assertEquals("|> a|\n> b", quote("|a|\n> b"));
        assertEquals("|- a|\n\nb", list("|a|\nb", false));
        // A selected line break belongs to its own line.
        assertEquals("|> a|\n\nb", quote("|a\n|b"));
    }

    @Test
    public void listsAreMadeTurnedAndTakenAway() {
        assertEquals("|- a\n- b|", list("|a\nb|", false));
        assertEquals("|1. a\n2. b|", list("|- a\n- b|", true));
        assertEquals("|a\nb|", list("|1. a\n2. b|", true));
        assertEquals("a\n1. |", list("a\n|", true));
    }

    @Test
    public void codeIsPartOfALineOrWholeLines() {
        assertEquals("a `|b|` c", after("a |b| c", EDITS::code));
        assertEquals("a\n```\n|b\nc|\n```\n", after("a\n|b\nc|", EDITS::code));
        assertEquals("a\n```\n|\n```\n b", after("a| b", EDITS::code));
    }

    @Test
    public void aLineDoesNotMakeAHeading() {
        assertEquals("a\n\n---\n|", after("a|", EDITS::horizontalLine));
        assertEquals("a\n\n---\n|", after("a\n|", EDITS::horizontalLine));
        assertEquals("a\n\n---\n|", after("a\n\n|", EDITS::horizontalLine));
        assertEquals("---\n|", after("|", EDITS::horizontalLine));
    }

    @Test
    public void linksAndPicturesKeepTheirBrackets() {
        assertEquals("see [a \\[1\\]](https://a.example/b)", EDITS.link(4, 4, " a [1] ", "https://a.example/b ").applyTo("see "));
        assertEquals("[a](<https://a.example/b_(c)>)", EDITS.link(0, 0, "a", "https://a.example/b_(c)").applyTo(""));
        assertEquals("https://a.example", EDITS.link(0, 0, "", "https://a.example").applyTo(""));
        assertEquals("![](https://a.example/c.png)", EDITS.picture("", 0, 0, "https://a.example/c.png").applyTo(""));
        assertEquals("Yes\n![](<https://a.example/c (1).png>)", EDITS.picture("Yes", 3, 3, "https://a.example/c (1).png").applyTo("Yes"));
    }

    @Test
    public void spoilerWithoutSelectionLeavesTheCursorInside() {
        assertEquals("::: spoiler S\n|\n:::\n", spoiler("|"));
        assertEquals("Hello \n::: spoiler S\n|world|\n:::\n", spoiler("Hello |world|"));
        assertEquals("a\n::: spoiler S\n|b|\n:::\nc", spoiler("a\n|b|\nc"));
    }

    private static String spoiler(String marked) {
        return after(marked, (text, start, end) -> EDITS.spoiler(text, start, end, "S"));
    }

    @Test
    public void lemmyReadsTheSpoiler() {
        Node document = LemmyMarkdown.configure(Parser.builder()).build().parse(spoiler("Hello |world|").replace("|", ""));
        assertTrue(document.getFirstChild() instanceof Paragraph);
        SpoilerBlock spoiler = (SpoilerBlock) document.getFirstChild().getNext();
        assertEquals("S", ((Text) spoiler.getFirstChild().getFirstChild()).getLiteral());
        assertNull(spoiler.getNext());
    }

    /** Presses Enter at the cursor. */
    private static String enter(String marked) {
        int cursor = marked.indexOf('|') + 1;
        String text = marked.replace('|', '\n');
        TextEdit edit = EDITS.continueLine(text, cursor);
        if (edit == null) {
            return null;
        }
        return new StringBuilder(edit.applyTo(text)).insert(edit.getSelectionStart(), '|').toString();
    }

    @Test
    public void enterGoesOnWithListsAndQuotes() {
        assertEquals("- a\n- |", enter("- a|"));
        assertEquals("* a\n* |b", enter("* a|b"));
        assertEquals("9. a\n10. |", enter("9. a|"));
        assertEquals("  1) a\n  2) |", enter("  1) a|"));
        assertEquals("> a\n> |", enter("> a|"));
        assertEquals("> - a\n> - |\n> b", enter("> - a|\n> b"));
    }

    @Test
    public void enterEndsAnEmptyItem() {
        assertEquals("- a\n|", enter("- a\n- |"));
        assertEquals("1. a\n|", enter("1. a\n2. |"));
        assertEquals("> a\n|", enter("> a\n> |"));
    }

    @Test
    public void enterIsOrdinaryElsewhere() {
        assertNull(enter("a|"));
        assertNull(enter("|"));
        assertNull(enter("**a**|"));
        assertNull(enter("---|"));
        assertNull(enter("-a|"));
        assertNull(enter("2024.|"));
        assertNull(enter("- a\n\nb|"));
    }

    @Test
    public void mentionsAreFoundWhereTheyAreTyped() {
        assertEquals(new Mention(4, 8, false, "bob"), Mention.Companion.find("Hey @bob", 8));
        assertEquals(new Mention(0, 12, true, "tea@other.t"), Mention.Companion.find("!tea@other.t", 12));
        assertEquals(new Mention(1, 6, true, "te"), Mention.Companion.find("(/c/te", 6));
        assertEquals(new Mention(2, 3, false, ""), Mention.Companion.find("a\n@", 3));
        // The search is for what is left of the cursor, but the whole word gives way to the name.
        assertEquals(new Mention(0, 4, false, "b"), Mention.Companion.find("@bob", 2));
        assertNull(Mention.Companion.find("bob@remote.test", 15));
        assertNull(Mention.Companion.find("@bob ", 5));
        assertNull(Mention.Companion.find("wow!", 4));
    }

    @Test
    public void mentionsLinkToTheirHome() {
        Mention mention = Mention.Companion.find("Hey @bo and", 7);
        TextEdit edit = mention.complete("Hey @bo and", "bob@remote.test", "https://remote.test/u/bob");
        assertEquals("Hey [@bob@remote.test](https://remote.test/u/bob) and", edit.applyTo("Hey @bo and"));
        assertEquals("Hey [@bob@remote.test](https://remote.test/u/bob) ".length(), edit.getSelectionStart());
        assertEquals("Hey [@bob@remote.test](https://remote.test/u/bob) ",
                mention.complete("Hey @bo", "bob@remote.test", "https://remote.test/u/bob").applyTo("Hey @bo"));
    }
}
