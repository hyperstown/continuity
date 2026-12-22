package eu.toldi.infinityforlemmy.markdown;

import android.text.Spannable;
import android.text.style.ClickableSpan;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.TextView;

import io.noties.markwon.ext.tables.TableAwareMovementMethod;
import me.saket.bettermovementmethod.BetterLinkMovementMethod;

/**
 * Extension of {@link BetterLinkMovementMethod} that treats the title of a Lemmy spoiler as a button, not a link:
 * it isn't highlighted like a link, and a long press doesn't offer to open or copy it. It also opens links in tables.
 */
public class SpoilerAwareMovementMethod extends BetterLinkMovementMethod {
    @Override
    public boolean onTouchEvent(TextView textView, Spannable text, MotionEvent event) {
        if (super.onTouchEvent(textView, text, event)) {
            return true;
        }
        // A table row is one span that draws its cells, so the links in the cells have to be looked up in it. The text
        // view reports a long press on its own, so lifting the finger after one is not a tap.
        return event.getEventTime() - event.getDownTime() < ViewConfiguration.getLongPressTimeout()
                && TableAwareMovementMethod.handleTableRowTouchEvent(textView, text, event);
    }

    @Override
    protected void dispatchUrlLongClick(TextView textView, ClickableSpan clickableSpan) {
        if (clickableSpan instanceof LemmyMarkdownPlugin.SpoilerToggle) {
            return;
        }
        super.dispatchUrlLongClick(textView, clickableSpan);
    }

    @Override
    protected void highlightUrl(TextView textView, ClickableSpan clickableSpan, Spannable text) {
        if (clickableSpan instanceof LemmyMarkdownPlugin.SpoilerToggle) {
            return;
        }
        super.highlightUrl(textView, clickableSpan, text);
    }
}
