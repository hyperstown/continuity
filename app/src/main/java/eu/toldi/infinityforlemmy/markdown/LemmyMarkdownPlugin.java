package eu.toldi.infinityforlemmy.markdown;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.ReplacementSpan;
import android.text.style.URLSpan;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.commonmark.node.Node;
import org.commonmark.parser.Parser;

import java.util.Arrays;

import eu.toldi.infinityforlemmy.R;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.Markwon;
import io.noties.markwon.MarkwonVisitor;
import io.noties.markwon.core.MarkwonTheme;

/**
 * Renders the Lemmy Markdown that {@link LemmyMarkdown} parses. A spoiler shows its title after a triangle and keeps
 * its content out of the text until the title is tapped, in a single TextView as well as in a MarkwonAdapter row.
 * Add it as the last plugin and {@link #attach} the built Markwon, which re-renders a TextView when a spoiler toggles.
 */
public class LemmyMarkdownPlugin extends AbstractMarkwonPlugin {
    private static final String EXPANDED = "▼";

    private final String defaultSpoilerTitle;
    @Nullable
    private Markwon markwon;

    public LemmyMarkdownPlugin(@NonNull String defaultSpoilerTitle) {
        this.defaultSpoilerTitle = defaultSpoilerTitle;
    }

    public void attach(@NonNull Markwon markwon) {
        this.markwon = markwon;
    }

    @Override
    public void configureParser(@NonNull Parser.Builder builder) {
        LemmyMarkdown.configure(builder);
    }

    @Override
    public void configureVisitor(@NonNull MarkwonVisitor.Builder builder) {
        builder.on(SpoilerBlock.class, (visitor, block) -> {
            visitor.blockStart(block);
            int start = visitor.length();
            visitor.builder().append(LemmyMarkdown.COLLAPSED).append(' ');
            int titleStart = visitor.length();
            Node child = block.getFirstChild();
            if (child instanceof SpoilerBlock.Title) {
                visitor.visitChildren(child);
                child = child.getNext();
            }
            if (visitor.length() == titleStart) {
                visitor.builder().append(defaultSpoilerTitle);
            }
            SpoilerToggle toggle = new SpoilerToggle(this);
            visitor.builder().setSpan(toggle, start, visitor.length());
            int contentStart = visitor.length();
            if (child != null) {
                visitor.ensureNewLine();
                while (child != null) {
                    Node next = child.getNext();
                    child.accept(visitor);
                    child = next;
                }
            }
            if (visitor.length() > contentStart) {
                // Includes the line break after the title, so a closed spoiler takes up a single line.
                visitor.builder().setSpan(toggle.content, contentStart, visitor.length());
            }
            visitor.blockEnd(block);
        });
        builder.on(SpoilerBlock.Title.class, MarkwonVisitor::visitChildren);
        builder.on(ScriptNode.class, (visitor, script) -> {
            int start = visitor.length();
            visitor.visitChildren(script);
            visitor.builder().setSpan(new ScriptSpan(script.isSuperscript()), start, visitor.length());
        });
        builder.on(RubyNode.class, (visitor, ruby) -> {
            int start = visitor.length();
            visitor.visitChildren(ruby);
            visitor.builder().setSpan(new RubySpan(ruby.getBase(), ruby.getReading()), start, visitor.length());
        });
        builder.on(FootnoteMention.class, (visitor, mention) -> {
            int start = visitor.length();
            visitor.visitChildren(mention);
            visitor.builder().setSpan(new ScriptSpan(true), start, visitor.length());
            visitor.builder().setSpan(new FootnoteButton(this, visitor.configuration().theme(), mention.getEntry()), start, visitor.length());
        });
    }

    @Override
    public void afterSetText(@NonNull TextView textView) {
        CharSequence text = textView.getText();
        if (markwon == null || !(text instanceof Spanned)) {
            return;
        }
        Spanned spanned = (Spanned) text;
        if (spanned.getSpans(0, spanned.length(), SpoilerDisplay.class).length > 0
                || spanned.getSpans(0, spanned.length(), SpoilerToggle.class).length == 0) {
            return;
        }
        // A copy without the TextView's own watchers. Set again through Markwon so images and tables in the shown
        // text are scheduled as usual.
        markwon.setParsedMarkdown(textView, display(new SpannableStringBuilder(spanned)));
    }

    /** The full rendering with the content of every closed spoiler removed. */
    private static Spanned display(Spanned full) {
        SpannableStringBuilder text = new SpannableStringBuilder(full);
        SpoilerToggle[] toggles = text.getSpans(0, text.length(), SpoilerToggle.class);
        // From the end, so removing an inner spoiler's content leaves the positions of earlier ones as they are.
        Arrays.sort(toggles, (a, b) -> Integer.compare(text.getSpanStart(b), text.getSpanStart(a)));
        for (SpoilerToggle toggle : toggles) {
            int start = text.getSpanStart(toggle);
            if (start < 0) {
                continue;
            }
            if (toggle.expanded) {
                text.setSpan(new ExpandedMarker(), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            int contentStart = text.getSpanStart(toggle.content);
            int contentEnd = text.getSpanEnd(toggle.content);
            if (contentStart < 0 || contentEnd <= contentStart) {
                continue;
            }
            for (Object span : text.getSpans(contentStart, contentEnd, Object.class)) {
                // Spans inside the removed text would otherwise stay behind with no length.
                if (text.getSpanStart(span) >= contentStart && text.getSpanEnd(span) <= contentEnd) {
                    text.removeSpan(span);
                }
            }
            text.delete(contentStart, contentEnd);
        }
        text.setSpan(new SpoilerDisplay(full), 0, text.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        return text;
    }

    /** Marks a text that {@link #display} built, and keeps the full rendering it came from. */
    private static final class SpoilerDisplay {
        final Spanned full;

        SpoilerDisplay(Spanned full) {
            this.full = full;
        }
    }

    /** The tappable title of a spoiler; {@link #content} marks the text it hides. */
    static final class SpoilerToggle extends ClickableSpan {
        final Object content = new Object();
        private final LemmyMarkdownPlugin plugin;
        boolean expanded;

        SpoilerToggle(LemmyMarkdownPlugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public void onClick(@NonNull View widget) {
            widget.cancelPendingInputEvents();
            if (!(widget instanceof TextView) || plugin.markwon == null) {
                return;
            }
            TextView textView = (TextView) widget;
            CharSequence text = textView.getText();
            if (!(text instanceof Spannable)) {
                return;
            }
            SpoilerDisplay[] displays = ((Spannable) text).getSpans(0, text.length(), SpoilerDisplay.class);
            if (displays.length == 0) {
                return;
            }
            expanded = !expanded;
            plugin.markwon.setParsedMarkdown(textView, display(displays[0].full));
        }

        @Override
        public void updateDrawState(@NonNull TextPaint ds) {
            // Drawn like the text around it rather than as a link.
        }
    }

    /** The number of a footnote. A tap shows what it says, which can be far away at the end of the text. */
    static final class FootnoteButton extends URLSpan {
        private final LemmyMarkdownPlugin plugin;
        private final MarkwonTheme theme;
        private final Node entry;

        FootnoteButton(LemmyMarkdownPlugin plugin, MarkwonTheme theme, Node entry) {
            super("#footnote");
            this.plugin = plugin;
            this.theme = theme;
            this.entry = entry;
        }

        @Override
        public void onClick(@NonNull View widget) {
            if (plugin.markwon != null) {
                AlertDialog dialog = new MaterialAlertDialogBuilder(widget.getContext(), R.style.MaterialAlertDialogTheme)
                        // There is no view for the text without one.
                        .setMessage(" ")
                        .setPositiveButton(R.string.ok, null)
                        .show();
                TextView message = dialog.findViewById(android.R.id.message);
                plugin.markwon.setParsedMarkdown(message, plugin.markwon.render(entry));
            }
        }

        @Override
        public void updateDrawState(@NonNull TextPaint ds) {
            theme.applyLinkStyle(ds);
        }
    }

    /** Draws the open triangle over the closed one while a spoiler is open. */
    private static final class ExpandedMarker extends ReplacementSpan {
        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            if (fm != null) {
                paint.getFontMetricsInt(fm);
            }
            return Math.round(paint.measureText(EXPANDED));
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y,
                         int bottom, @NonNull Paint paint) {
            canvas.drawText(EXPANDED, x, y, paint);
        }
    }

    /** Smaller text raised or lowered by half its ascent, as browsers draw sup and sub. */
    private static final class ScriptSpan extends MetricAffectingSpan {
        private final boolean superscript;

        ScriptSpan(boolean superscript) {
            this.superscript = superscript;
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            apply(paint);
        }

        @Override
        public void updateMeasureState(@NonNull TextPaint paint) {
            apply(paint);
        }

        private void apply(TextPaint paint) {
            paint.setTextSize(paint.getTextSize() * 0.75f);
            int shift = (int) (paint.ascent() / 2);
            paint.baselineShift += superscript ? shift : -shift;
        }
    }
}
