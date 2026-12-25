package eu.toldi.infinityforlemmy.markdown;

import android.text.Layout;
import android.text.Spannable;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.view.MotionEvent;
import android.widget.TextView;

import androidx.annotation.Nullable;

import io.noties.markwon.ext.tables.TableRowSpan;
import me.saket.bettermovementmethod.BetterLinkMovementMethod;

/**
 * Extension of {@link BetterLinkMovementMethod} that treats the title of a Lemmy spoiler as a button, not a link:
 * it isn't highlighted like a link, and a long press doesn't offer to open or copy it, as with the number of a footnote.
 * It also finds the links in tables.
 */
public class SpoilerAwareMovementMethod extends BetterLinkMovementMethod {
    @Override
    protected ClickableSpan findClickableSpanUnderTouch(TextView textView, Spannable text, MotionEvent event) {
        ClickableSpan link = super.findClickableSpanUnderTouch(textView, text, event);
        return link == null ? findLinkInTable(textView, text, event) : link;
    }

    /** A table row is one span that draws its cells, so the links in the cells have to be looked up in it. */
    @Nullable
    private static ClickableSpan findLinkInTable(TextView textView, Spannable text, MotionEvent event) {
        int x = (int) event.getX() - textView.getTotalPaddingLeft() + textView.getScrollX();
        int y = (int) event.getY() - textView.getTotalPaddingTop() + textView.getScrollY();
        Layout layout = textView.getLayout();
        int line = layout.getLineForVertical(y);
        int position = layout.getOffsetForHorizontal(line, x);
        TableRowSpan[] rows = text.getSpans(position, position, TableRowSpan.class);
        Layout cell = rows.length == 0 ? null : rows[0].findLayoutForHorizontalOffset(x);
        if (cell == null || !(cell.getText() instanceof Spanned)) {
            return null;
        }
        int width = rows[0].cellWidth();
        int cellX = x % width - (width - cell.getWidth()) / 2;
        int cellLine = cell.getLineForVertical(y - layout.getLineTop(line));
        if (cellX < cell.getLineLeft(cellLine) || cellX > cell.getLineRight(cellLine)) {
            return null;
        }
        int cellPosition = cell.getOffsetForHorizontal(cellLine, cellX);
        ClickableSpan[] links = ((Spanned) cell.getText()).getSpans(cellPosition, cellPosition, ClickableSpan.class);
        return links.length == 0 ? null : links[0];
    }

    @Override
    protected void dispatchUrlLongClick(TextView textView, ClickableSpan clickableSpan) {
        if (clickableSpan instanceof LemmyMarkdownPlugin.SpoilerToggle || clickableSpan instanceof LemmyMarkdownPlugin.FootnoteButton) {
            return;
        }
        super.dispatchUrlLongClick(textView, clickableSpan);
    }

    @Override
    protected void highlightUrl(TextView textView, ClickableSpan clickableSpan, Spannable text) {
        // A link in a table is not a part of this text.
        if (clickableSpan instanceof LemmyMarkdownPlugin.SpoilerToggle || text.getSpanStart(clickableSpan) < 0) {
            return;
        }
        super.highlightUrl(textView, clickableSpan, text);
    }
}
