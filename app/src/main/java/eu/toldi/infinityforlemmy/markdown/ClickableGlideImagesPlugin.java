package eu.toldi.infinityforlemmy.markdown;

import android.content.Context;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Image;
import org.commonmark.node.Node;
import org.commonmark.node.Text;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.MediaActivity;
import eu.toldi.infinityforlemmy.media.Media;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.MarkwonSpansFactory;
import io.noties.markwon.RenderProps;
import io.noties.markwon.image.AsyncDrawableSpan;
import io.noties.markwon.image.ImageProps;
import io.noties.markwon.image.ImageSpanFactory;

/** Opens an image in a text on the whole screen when it is tapped. */
public class ClickableGlideImagesPlugin extends AbstractMarkwonPlugin {
    /** Stands for the description of an image that has none. */
    private final String label;

    private ClickableGlideImagesPlugin(String label) {
        this.label = label;
    }

    public static ClickableGlideImagesPlugin create(Context context) {
        return new ClickableGlideImagesPlugin("🖼️ " + context.getString(R.string.markdown_image_link));
    }

    /**
     * An image's description is what shows until it loads, and what stays if it does not. Images without one get a
     * label, or a failed image would leave nothing to see or tap.
     */
    @Override
    public void beforeRender(@NonNull Node node) {
        node.accept(new AbstractVisitor() {
            @Override
            public void visit(Image image) {
                if (image.getFirstChild() == null) {
                    image.appendChild(new Text(label));
                }
            }
        });
    }

    @Override
    public void configureSpansFactory(@NonNull MarkwonSpansFactory.Builder builder) {
        builder.setFactory(Image.class, new ClickableImageFactory());
    }

    private final class ClickableImageFactory extends ImageSpanFactory {
        @Override
        public Object getSpans(@NonNull MarkwonConfiguration configuration, @NonNull RenderProps props) {
            ImageProps.REPLACEMENT_TEXT_IS_LINK.set(props, true);  // A tap opens the image, also before it has loaded.
            AsyncDrawableSpan image = (AsyncDrawableSpan) super.getSpans(configuration, props);
            return new Object[]{image, new Opener(image.getDrawable().getDestination())};
        }
    }

    private final class Opener extends ClickableSpan {
        private final String address;

        Opener(String address) {
            this.address = address;
        }

        @Override
        public void onClick(@NonNull View view) {
            Context context = view.getContext();
            context.startActivity(MediaActivity.intent(context, Media.inText(address, getDescription((TextView) view)), ""));
        }

        /** The image takes the place of its description, which is still in the text. */
        private String getDescription(TextView view) {
            Spanned text = view.getText() instanceof Spanned ? (Spanned) view.getText() : null;
            // The images in a table have a text of their own.
            int start = text == null ? -1 : text.getSpanStart(this);
            String description = start < 0 ? "" : text.subSequence(start, text.getSpanEnd(this)).toString();
            return description.equals(label) ? "" : description;
        }
    }
}
