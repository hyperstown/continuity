package eu.toldi.infinityforlemmy.markdown;

import org.commonmark.node.CustomNode;

/** Lemmy's {@code ^superscript^} or {@code ~subscript~}. Its only child is the plain text it raises or lowers. */
public class ScriptNode extends CustomNode {
    private final boolean superscript;

    ScriptNode(boolean superscript) {
        this.superscript = superscript;
    }

    public boolean isSuperscript() {
        return superscript;
    }
}
