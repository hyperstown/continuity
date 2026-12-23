package eu.toldi.infinityforlemmy.markdown;

import android.content.Context;
import android.content.Intent;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Image;
import org.commonmark.node.Node;
import org.commonmark.node.Text;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.ViewImageOrGifActivity;
import eu.toldi.infinityforlemmy.utils.DownloadFileName;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.MarkwonSpansFactory;
import io.noties.markwon.RenderProps;
import io.noties.markwon.image.AsyncDrawableSpan;
import io.noties.markwon.image.ImageProps;
import io.noties.markwon.image.ImageSpanFactory;

public class ClickableGlideImagesPlugin extends AbstractMarkwonPlugin {

    public static Context context;

    public ClickableGlideImagesPlugin(Context context) {
        this.context = context;
    }

    public static ClickableGlideImagesPlugin create(Context context) {
        return new ClickableGlideImagesPlugin(context);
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
                    image.appendChild(new Text("🖼️ " + context.getString(R.string.markdown_image_link)));
                }
            }
        });
    }

    @Override
    public void configureSpansFactory(@NonNull MarkwonSpansFactory.Builder builder) {
        builder.setFactory(Image.class, new ClickableImageFactory());
    }

    class ClickableImageFactory extends ImageSpanFactory {
        @Override
        public Object getSpans(@NonNull MarkwonConfiguration configuration, @NonNull RenderProps props) {
            ImageProps.REPLACEMENT_TEXT_IS_LINK.set(props, true);  // A tap opens the image, also before it has loaded.
            AsyncDrawableSpan image = (AsyncDrawableSpan) super.getSpans(configuration, props);
            ClickableSpan clickableSpan = new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    Intent intent = new Intent(context, ViewImageOrGifActivity.class);
                    intent.putExtra(ViewImageOrGifActivity.EXTRA_IMAGE_URL_KEY, image.getDrawable().getDestination());
                    intent.putExtra(ViewImageOrGifActivity.EXTRA_FILE_NAME_KEY,
                            DownloadFileName.fromUrl(image.getDrawable().getDestination(), "image.jpg"));
                    context.startActivity(intent);
                }
            };
            Object[] objects = new Object[2];
            objects[0] = image;
            objects[1] = clickableSpan;
            return objects;
        }
    }


}

