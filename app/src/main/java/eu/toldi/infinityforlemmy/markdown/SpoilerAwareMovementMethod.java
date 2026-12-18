package eu.toldi.infinityforlemmy.markdown;

import android.text.Spannable;
import android.text.style.ClickableSpan;
import android.widget.TextView;

import me.saket.bettermovementmethod.BetterLinkMovementMethod;

/**
 * Extension of {@link BetterLinkMovementMethod} that treats the title of a Lemmy spoiler as a button, not a link:
 * it isn't highlighted like a link, and a long press doesn't offer to open or copy it.
 */
public class SpoilerAwareMovementMethod extends BetterLinkMovementMethod {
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
