package eu.toldi.infinityforlemmy.markdown;

/** What the Markdown toolbar writes for Lemmy features that need more than a marker on each side of the selection. */
public final class MarkdownSyntax {
    private MarkdownSyntax() {
    }

    /** Text to put in place of the selection, and where the cursor goes after it. */
    public static final class Edit {
        public final String replacement;
        public final int cursor;

        Edit(String replacement, int cursor) {
            this.replacement = replacement;
            this.cursor = cursor;
        }
    }

    /**
     * Wraps the selection from {@code start} to {@code end} in a Lemmy spoiler block, with each fence on a line of its
     * own. The cursor goes to the end of the hidden text, which is where the author types when nothing was selected.
     */
    public static Edit spoiler(CharSequence text, int start, int end, String title) {
        String selection = text.subSequence(start, end).toString();
        String before = (start > 0 && text.charAt(start - 1) != '\n' ? "\n" : "") + "::: spoiler " + title + "\n";
        String after = "\n:::" + (end < text.length() && text.charAt(end) == '\n' ? "" : "\n");
        return new Edit(before + selection + after, start + before.length() + selection.length());
    }
}
