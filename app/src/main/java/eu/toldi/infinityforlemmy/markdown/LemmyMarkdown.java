package eu.toldi.infinityforlemmy.markdown;

import androidx.annotation.Nullable;

import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Block;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.CustomBlock;
import org.commonmark.node.Document;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.ListBlock;
import org.commonmark.node.ListItem;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.Parser;
import org.commonmark.parser.PostProcessor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import eu.toldi.infinityforlemmy.utils.MediaKind;
import okhttp3.HttpUrl;

/**
 * The parts of Lemmy's Markdown that commonmark lacks. Lemmy renders Markdown with markdown-it with raw HTML turned
 * off, markdown-it-container for {@code ::: spoiler} blocks, markdown-it-sup and -sub for {@code ^sup^} and
 * {@code ~sub~}, markdown-it-footnote for {@code [^1]} and {@code ^[note]}, and markdown-it-ruby for {@code {Ruby|text}}.
 * This class configures a commonmark parser to read the same text; {@link LemmyMarkdownPlugin} renders it.
 */
public final class LemmyMarkdown {
    /** Shown before a spoiler's title while its content is hidden. */
    public static final char COLLAPSED = '▶';

    // markdown-it-sup and -sub: the text between the markers can't contain whitespace. A run of two or more tildes is
    // strikethrough, so a single tilde opens a subscript only when no other tilde touches it.
    private static final Pattern SCRIPT = Pattern.compile("(?<!~)~(?!~)([^\\s~]+)~|\\^([^\\s^]+)\\^");
    private static final Pattern RUBY = Pattern.compile("\\{([^{}|\\n]+)\\|([^{}\\n]+)\\}");
    // What Lemmy's website turns into links, unless it is a part of a word or an address: !tea@example.org, @ann@example.org
    private static final Pattern NAME = Pattern.compile(
            "(?<![\\p{L}\\p{N}_@!/.:%+-])(/[cmu]/|!|@)([\\p{L}\\p{N}._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
    private static final Pattern DOMAIN_PATH = Pattern.compile("[A-Za-z0-9-]\\.[A-Za-z]{2,}/");
    private static final Parser PREVIEW_PARSER = configure(Parser.builder()
            .extensions(Arrays.asList(StrikethroughExtension.create(), TablesExtension.create()))).build();

    private LemmyMarkdown() {
    }

    /**
     * Teaches a commonmark parser Lemmy's spoilers, footnotes, ruby, superscript and subscript, and the names of communities and
     * people. Raw HTML shows as text.
     */
    public static Parser.Builder configure(Parser.Builder builder) {
        // Every block type except HtmlBlock: Lemmy shows HTML as typed.
        Set<Class<? extends Block>> blocks = new HashSet<>(Arrays.asList(BlockQuote.class, Heading.class,
                FencedCodeBlock.class, ThematicBreak.class, ListBlock.class, IndentedCodeBlock.class));
        return builder.enabledBlockTypes(blocks)
                .customBlockParserFactory(new SpoilerBlockParser.Factory())
                .customBlockParserFactory(new Footnotes.DefinitionFactory())
                .postProcessor(new LemmyPostProcessor());
    }

    /**
     * Plain text for a post preview in a feed: no Markdown syntax, and spoilers reduced to their titles so a feed never
     * shows what a spoiler hides.
     */
    public static String toPreviewText(String markdown) {
        return write(markdown, false).replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n");
    }

    /** What is left to read without the signs of Markdown. Nothing is hidden. */
    public static String toPlainText(String markdown) {
        return write(markdown, true);
    }

    private static String write(String markdown, boolean isWhole) {
        if (markdown == null || markdown.trim().isEmpty()) {
            return "";
        }
        PlainText plain = new PlainText(isWhole);
        PREVIEW_PARSER.parse(markdown).accept(plain);
        return plain.text.toString().trim();
    }

    /** A picture that a text shows. */
    public static final class Picture {
        public final String url;
        @Nullable
        public final String altText;

        private Picture(String url, @Nullable String altText) {
            this.url = url;
            this.altText = altText;
        }
    }

    /** Whether a picture is one of an instance's own emoji: ![a cup](address "emoji tea") */
    static boolean isEmoji(Image picture) {
        return picture.getTitle() != null && picture.getTitle().split(" ")[0].equals("emoji");
    }

    /** The pictures and videos in a text, without emoji and without those that a spoiler hides. */
    public static List<Picture> getPictures(String markdown) {
        List<Picture> pictures = new ArrayList<>();
        if (!markdown.contains("![")) {
            return pictures;
        }
        PREVIEW_PARSER.parse(markdown).accept(new AbstractVisitor() {
            @Override
            public void visit(Image node) {
                HttpUrl url = HttpUrl.parse(node.getDestination());
                if (isEmoji(node) || url == null || MediaKind.isSound(node.getDestination())) {
                    return;
                }
                PlainText description = new PlainText(false);
                description.visitChildren(node);
                String altText = description.text.toString().trim();
                pictures.add(new Picture(url.toString(), altText.isEmpty() ? null : altText));
            }

            @Override
            public void visit(CustomBlock node) {
                if (!(node instanceof SpoilerBlock)) {
                    visitChildren(node);
                }
            }
        });
        return pictures;
    }

    private static class LemmyPostProcessor implements PostProcessor {
        @Override
        public Node process(Node document) {
            clean(document);
            new Footnotes(document).moveToEnd(LemmyPostProcessor::insideUrl);
            replaceAll(document, RUBY, true, (found, out) -> RubyNode.read(found.group(1), found.group(2)).forEach(out));
            replaceAll(document, SCRIPT, true, (found, out) -> {
                boolean superscript = found.group(2) != null;
                ScriptNode script = new ScriptNode(superscript);
                script.appendChild(new Text(superscript ? found.group(2) : found.group(1)));
                out.accept(script);
            });
            replaceAll(document, NAME, false, (found, out) -> {
                boolean isPerson = found.group(1).equals("@") || found.group(1).equals("/u/");
                Link link = new Link((isPerson ? "/u/" : "/c/") + found.group(2), null);
                link.appendChild(new Text(found.group()));
                out.accept(link);
            });
            return document;
        }

        /** Leaves only one text where there are several side by side, so that what spans them is found. */
        private static void clean(Node parent) {
            Node node = parent.getFirstChild();
            while (node != null) {
                Node next = node.getNext();
                if (node instanceof SpoilerBlock.Fence) {
                    node.unlink();
                } else if (node instanceof HtmlInline) {
                    Text text = new Text(((HtmlInline) node).getLiteral());
                    node.insertBefore(text);
                    node.unlink();
                    next = text;
                } else if (node instanceof Text) {
                    while (next instanceof Text || next instanceof HtmlInline) {
                        String literal = next instanceof Text ? ((Text) next).getLiteral() : ((HtmlInline) next).getLiteral();
                        ((Text) node).setLiteral(((Text) node).getLiteral() + literal);
                        Node after = next.getNext();
                        next.unlink();
                        next = after;
                    }
                } else {
                    clean(node);
                }
                node = next;
            }
        }

        /**
         * Puts something else in the place of all that a pattern finds in the texts below a node.
         *
         * @param inLinks whether also to look into the texts of links and pictures
         */
        private static void replaceAll(Node parent, Pattern pattern, boolean inLinks, BiConsumer<Matcher, Consumer<Node>> replacement) {
            Node node = parent.getFirstChild();
            while (node != null) {
                Node next = node.getNext();
                if (node instanceof Text) {
                    replace((Text) node, pattern, replacement);
                } else if (inLinks || !(node instanceof Link) && !(node instanceof Image)) {
                    replaceAll(node, pattern, inLinks, replacement);
                }
                node = next;
            }
        }

        private static void replace(Text node, Pattern pattern, BiConsumer<Matcher, Consumer<Node>> replacement) {
            String literal = node.getLiteral();
            Matcher matcher = pattern.matcher(literal);
            int copied = 0;
            int from = 0;
            while (from < literal.length() && matcher.find(from)) {
                if (insideUrl(literal, matcher.start())) {
                    // markdown-it looks for addresses first, so what they contain is a part of them.
                    from = matcher.start() + 1;
                    continue;
                }
                if (matcher.start() > copied) {
                    node.insertBefore(new Text(literal.substring(copied, matcher.start())));
                }
                replacement.accept(matcher, node::insertBefore);
                copied = from = matcher.end();
            }
            if (copied == 0) {
                return;
            }
            if (copied < literal.length()) {
                node.insertBefore(new Text(literal.substring(copied)));
            }
            node.unlink();
        }

        private static boolean insideUrl(String text, int index) {
            int wordStart = index;
            while (wordStart > 0 && !Character.isWhitespace(text.charAt(wordStart - 1))) {
                wordStart--;
            }
            String word = text.substring(wordStart, index);
            return word.contains("://") || word.startsWith("www.") || DOMAIN_PATH.matcher(word).find();
        }
    }

    private static class PlainText extends AbstractVisitor {
        final StringBuilder text = new StringBuilder();
        /** Whether to write what spoilers hide, and to leave an empty line between paragraphs. */
        private final boolean isWhole;

        PlainText(boolean isWhole) {
            this.isWhole = isWhole;
        }

        @Override
        protected void visitChildren(Node parent) {
            boolean hasParagraphs = isWhole
                    && (parent instanceof Document || parent instanceof BlockQuote || parent instanceof SpoilerBlock);
            for (Node node = parent.getFirstChild(); node != null; node = node.getNext()) {
                node.accept(this);
                if (hasParagraphs) {
                    endParagraph();
                }
            }
        }

        private void endParagraph() {
            endBlock();
            int length = text.length();
            if (length > 1 && text.charAt(length - 2) != '\n') {
                text.append('\n');
            }
        }

        private void endBlock() {
            if (text.length() > 0 && text.charAt(text.length() - 1) != '\n') {
                text.append('\n');
            }
        }

        @Override
        public void visit(Text node) {
            text.append(node.getLiteral());
        }

        @Override
        public void visit(Code node) {
            text.append(node.getLiteral());
        }

        @Override
        public void visit(HtmlInline node) {
            text.append(node.getLiteral());
        }

        @Override
        public void visit(SoftLineBreak node) {
            text.append(' ');
        }

        @Override
        public void visit(HardLineBreak node) {
            text.append('\n');
        }

        @Override
        public void visit(Paragraph node) {
            visitChildren(node);
            endBlock();
        }

        @Override
        public void visit(Heading node) {
            visitChildren(node);
            endBlock();
        }

        @Override
        public void visit(BlockQuote node) {
            visitChildren(node);
            endBlock();
        }

        @Override
        public void visit(FencedCodeBlock node) {
            text.append(node.getLiteral());
            endBlock();
        }

        @Override
        public void visit(IndentedCodeBlock node) {
            text.append(node.getLiteral());
            endBlock();
        }

        @Override
        public void visit(HtmlBlock node) {
            text.append(node.getLiteral());
            endBlock();
        }

        @Override
        public void visit(ThematicBreak node) {
            endBlock();
        }

        @Override
        public void visit(ListItem node) {
            endBlock();
            Node list = node.getParent();
            if (list instanceof OrderedList) {
                int number = ((OrderedList) list).getStartNumber();
                for (Node item = list.getFirstChild(); item != node && item != null; item = item.getNext()) {
                    number++;
                }
                text.append(number).append(((OrderedList) list).getDelimiter()).append(' ');
            } else if (list instanceof BulletList) {
                text.append("• ");
            }
            visitChildren(node);
            endBlock();
        }

        @Override
        public void visit(CustomBlock node) {
            if (node instanceof SpoilerBlock && !isWhole) {
                endBlock();
                text.append(COLLAPSED).append(' ');
                Node title = node.getFirstChild();
                if (title instanceof SpoilerBlock.Title) {
                    visitChildren(title);
                }
                endBlock();
                return;
            }
            visitChildren(node);
            endBlock();
        }

        @Override
        public void visit(org.commonmark.node.CustomNode node) {
            if (node instanceof TableCell && node.getPrevious() != null) {
                text.append(' ');
            }
            visitChildren(node);
            if (node instanceof TableRow) {
                endBlock();
            }
        }
    }
}
