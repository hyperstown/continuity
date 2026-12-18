package eu.toldi.infinityforlemmy.markdown;

import org.commonmark.node.Block;
import org.commonmark.node.Node;
import org.commonmark.parser.InlineParser;
import org.commonmark.parser.block.AbstractBlockParser;
import org.commonmark.parser.block.AbstractBlockParserFactory;
import org.commonmark.parser.block.BlockContinue;
import org.commonmark.parser.block.BlockStart;
import org.commonmark.parser.block.MatchedBlockParser;
import org.commonmark.parser.block.ParserState;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Lemmy's spoiler blocks the way Lemmy's markdown-it-container rule does: a line of three or more colons
 * followed by {@code spoiler} and a title opens the block, and the first line of at least as many colons with nothing
 * else on it closes it. An unclosed spoiler runs to the end of the text, or of the list item or quote that holds it.
 */
class SpoilerBlockParser extends AbstractBlockParser {
    private static final Pattern OPENING = Pattern.compile("(:{3,})\\s*spoiler(?:\\s+(.*))?", Pattern.CASE_INSENSITIVE);

    private final SpoilerBlock block = new SpoilerBlock();
    private final SpoilerBlock.Title title = new SpoilerBlock.Title();
    private final int fenceLength;
    private final String titleText;

    private SpoilerBlockParser(int fenceLength, String titleText) {
        this.fenceLength = fenceLength;
        this.titleText = titleText;
        block.appendChild(title);
    }

    @Override
    public Block getBlock() {
        return block;
    }

    @Override
    public boolean isContainer() {
        return true;
    }

    @Override
    public boolean canContain(Block childBlock) {
        return true;
    }

    @Override
    public BlockContinue tryContinue(ParserState state) {
        if (closingFenceLength(state) >= fenceLength) {
            // The factory turns this line into a Fence, which closes this block and everything inside it.
            block.closing = true;
            return BlockContinue.none();
        }
        return BlockContinue.atIndex(state.getIndex());
    }

    @Override
    public void parseInlines(InlineParser inlineParser) {
        if (!titleText.isEmpty()) {
            inlineParser.parse(titleText, title);
        }
    }

    /** The number of colons if the line is only a fence, otherwise 0. */
    private static int closingFenceLength(ParserState state) {
        if (state.getIndent() >= 4) {
            return 0;
        }
        CharSequence line = state.getLine();
        int index = state.getNextNonSpaceIndex();
        int colons = 0;
        while (index < line.length() && line.charAt(index) == ':') {
            index++;
            colons++;
        }
        if (colons < 3) {
            return 0;
        }
        for (; index < line.length(); index++) {
            if (!Character.isWhitespace(line.charAt(index))) {
                return 0;
            }
        }
        return colons;
    }

    static class Factory extends AbstractBlockParserFactory {
        @Override
        public BlockStart tryStart(ParserState state, MatchedBlockParser matchedBlockParser) {
            if (state.getIndent() >= 4) {
                return BlockStart.none();
            }
            CharSequence line = state.getLine();
            if (closingFenceLength(state) > 0) {
                // Only a fence that one of the blocks being closed stopped at is consumed; any other line of colons
                // stays text, as on Lemmy.
                Block matched = matchedBlockParser.getMatchedBlockParser().getBlock();
                for (Node node = state.getActiveBlockParser().getBlock(); node != null && node != matched; node = node.getParent()) {
                    if (node instanceof SpoilerBlock && ((SpoilerBlock) node).closing) {
                        return BlockStart.of(new FenceParser()).atIndex(line.length());
                    }
                }
                return BlockStart.none();
            }
            Matcher matcher = OPENING.matcher(line.subSequence(state.getNextNonSpaceIndex(), line.length()).toString().trim());
            if (!matcher.matches()) {
                return BlockStart.none();
            }
            String title = matcher.group(2) == null ? "" : matcher.group(2).trim();
            return BlockStart.of(new SpoilerBlockParser(matcher.group(1).length(), title)).atIndex(line.length());
        }
    }

    private static class FenceParser extends AbstractBlockParser {
        private final SpoilerBlock.Fence fence = new SpoilerBlock.Fence();

        @Override
        public Block getBlock() {
            return fence;
        }

        @Override
        public BlockContinue tryContinue(ParserState parserState) {
            return BlockContinue.none();
        }
    }
}
