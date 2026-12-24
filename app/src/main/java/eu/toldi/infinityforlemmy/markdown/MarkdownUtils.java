package eu.toldi.infinityforlemmy.markdown;

import android.app.Activity;
import android.content.Context;
import android.text.util.Linkify;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.RequestManager;

import org.commonmark.ext.gfm.tables.TableBlock;

import java.util.regex.Pattern;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customviews.CustomMarkwonAdapter;
import io.noties.markwon.Markwon;
import io.noties.markwon.MarkwonPlugin;
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.image.glide.GlideImagesPlugin;
import io.noties.markwon.inlineparser.BangInlineProcessor;
import io.noties.markwon.inlineparser.HtmlInlineProcessor;
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin;
import io.noties.markwon.linkify.LinkifyPlugin;
import io.noties.markwon.movement.MovementMethodPlugin;
import io.noties.markwon.recycler.MarkwonAdapter;
import io.noties.markwon.recycler.table.TableEntry;
import io.noties.markwon.recycler.table.TableEntryPlugin;
import me.saket.bettermovementmethod.BetterLinkMovementMethod;

public class MarkdownUtils {
    /**
     * Creates a Markwon instance with all the plugins required for processing Lemmy's markdown.
     *
     * @return configured Markwon instance
     */
    @NonNull
    public static Markwon createFullRedditMarkwon(@NonNull Activity context,
                                                  @NonNull MarkwonPlugin miscPlugin,
                                                  int markdownColor,
                                                  int spoilerBackgroundColor, RequestManager mGlide,
                                                  @Nullable BetterLinkMovementMethod.OnLinkLongClickListener onLinkLongClickListener, boolean dataSaverEnabled) {
        return createFullRedditMarkwon(context, miscPlugin, markdownColor, spoilerBackgroundColor, mGlide,
                onLinkLongClickListener, dataSaverEnabled, false);
    }

    /**
     * @param imagesAsLinks show images as links to open them, as data-saving mode does, without loading them inline
     */
    public static Markwon createFullRedditMarkwon(@NonNull Activity context,
                                                  @NonNull MarkwonPlugin miscPlugin,
                                                  int markdownColor,
                                                  int spoilerBackgroundColor, RequestManager mGlide,
                                                  @Nullable BetterLinkMovementMethod.OnLinkLongClickListener onLinkLongClickListener,
                                                  boolean dataSaverEnabled, boolean imagesAsLinks) {
        return createFullMarkwon(context, miscPlugin, mGlide, onLinkLongClickListener,
                dataSaverEnabled || imagesAsLinks, TablePlugin.create(context));
    }

    /**
     * Renders Markdown for {@link #createTablesAdapter()}, which shows each block in a view of its own and lays tables
     * out as views. That needs TableEntryPlugin: with the TablePlugin of the other builders, which draw tables into a
     * text view, the adapter crashes on the first table.
     */
    @NonNull
    public static Markwon createTablesAdapterMarkwon(@NonNull Activity context, @NonNull MarkwonPlugin miscPlugin,
                                                     RequestManager glide,
                                                     @Nullable BetterLinkMovementMethod.OnLinkLongClickListener onLinkLongClickListener,
                                                     boolean imagesAsLinks) {
        return createFullMarkwon(context, miscPlugin, glide, onLinkLongClickListener, imagesAsLinks,
                TableEntryPlugin.create(context));
    }

    @NonNull
    private static Markwon createFullMarkwon(@NonNull Activity context, @NonNull MarkwonPlugin miscPlugin,
                                             RequestManager glide,
                                             @Nullable BetterLinkMovementMethod.OnLinkLongClickListener onLinkLongClickListener,
                                             boolean imagesAsLinks, @NonNull MarkwonPlugin tablePlugin) {
        MarkwonPlugin movementMethodPlugin = MovementMethodPlugin.create(
                new SpoilerAwareMovementMethod().setOnLinkLongClickListener(onLinkLongClickListener));
        if (imagesAsLinks) {
            return buildWithLemmyMarkdown(Markwon.builder(context)
                    .usePlugin(new ImagesAsLinksPlugin(context.getString(R.string.markdown_image_link)))
                    .usePlugin(miscPlugin)
                    .usePlugin(StrikethroughPlugin.create())
                    .usePlugin(tablePlugin)
                    .usePlugin(movementMethodPlugin)
                    .usePlugin(LinkifyPlugin.create(Linkify.WEB_URLS))
                    .usePlugin(new MarkwonLemmyLinkPlugin()), context);
        }
        return buildWithLemmyMarkdown(Markwon.builder(context)
                .usePlugin(GlideImagesPlugin.create(new GlideMarkdownLoader(glide)))
                .usePlugin(miscPlugin)
                .usePlugin(StrikethroughPlugin.create())
                .usePlugin(movementMethodPlugin)
                .usePlugin(LinkifyPlugin.create(Linkify.WEB_URLS))
                .usePlugin(tablePlugin)
                .usePlugin(ClickableGlideImagesPlugin.create(context))
                .usePlugin(new MarkwonLemmyLinkPlugin()), context);
    }

    @NonNull
    public static Markwon createDescriptionMarkwon(Activity context, MarkwonPlugin miscPlugin,
                                                   BetterLinkMovementMethod.OnLinkLongClickListener onLinkLongClickListener, boolean dataSaverEnabled) {
        Markwon result;
        if (dataSaverEnabled) {
            result = buildWithLemmyMarkdown(Markwon.builder(context)
                    .usePlugin(miscPlugin)
                    .usePlugin(StrikethroughPlugin.create())
                    .usePlugin(MovementMethodPlugin.create(new SpoilerAwareMovementMethod()
                            .setOnLinkLongClickListener(onLinkLongClickListener)))
                    .usePlugin(LinkifyPlugin.create(Linkify.WEB_URLS))
                    .usePlugin(TablePlugin.create(context))
                    .usePlugin(new MarkwonLemmyLinkPlugin()), context);
        } else {
            result = buildWithLemmyMarkdown(Markwon.builder(context)
                    .usePlugin(miscPlugin)
                    .usePlugin(StrikethroughPlugin.create())
                    .usePlugin(MovementMethodPlugin.create(new SpoilerAwareMovementMethod()
                            .setOnLinkLongClickListener(onLinkLongClickListener)))
                    .usePlugin(LinkifyPlugin.create(Linkify.WEB_URLS))
                    .usePlugin(TablePlugin.create(context))
                    .usePlugin(GlideImagesPlugin.create(context.getApplicationContext()))
                    .usePlugin(new MarkwonLemmyLinkPlugin()), context);
        }
        return result;
    }

    /**
     * Creates a Markwon instance that processes only the links.
     * @return configured Markwon instance
     */
    @NonNull
    public static Markwon createLinksOnlyMarkwon(@NonNull Context context,
                                                  @NonNull MarkwonPlugin miscPlugin,
                                                  @Nullable BetterLinkMovementMethod.OnLinkLongClickListener onLinkLongClickListener) {
        return Markwon.builder(context)
                .usePlugin(MarkwonInlineParserPlugin.create(plugin -> {
                    plugin.excludeInlineProcessor(HtmlInlineProcessor.class);
                    plugin.excludeInlineProcessor(BangInlineProcessor.class);
                }))
                .usePlugin(miscPlugin)
                .usePlugin(MovementMethodPlugin.create(BetterLinkMovementMethod.newInstance().setOnLinkLongClickListener(onLinkLongClickListener)))
                .usePlugin(LinkifyPlugin.create(Linkify.WEB_URLS))
                .build();
    }

    /**
     * Creates a MarkwonAdapter configured with support for tables. Give it Markdown rendered by
     * {@link #createTablesAdapterMarkwon}, the only builder that works with it.
     */
    @NonNull
    public static MarkwonAdapter createTablesAdapter() {
        return MarkwonAdapter.builder(R.layout.adapter_default_entry, R.id.markdown_text)
                .include(TableBlock.class, TableEntry.create(builder -> builder
                        .tableLayout(R.layout.adapter_table_block, R.id.table_layout)
                        .textLayoutIsRoot(R.layout.view_table_entry_cell)))
                .build();
    }

    @NonNull
    public static MarkwonAdapter createTablesAndImagesAdapter(@NonNull Context context) {
        return MarkwonAdapter.builder(R.layout.adapter_default_entry, R.id.markdown_text)
                .include(TableBlock.class, TableEntry.create(builder -> builder
                        .tableLayout(R.layout.adapter_table_block, R.id.table_layout)
                        .textLayoutIsRoot(R.layout.view_table_entry_cell)))
                .build();
    }

    /**
     * Creates a CustomMarkwonAdapter configured with support for tables.
     */
    @NonNull
    public static CustomMarkwonAdapter createCustomTablesAdapter() {
        return CustomMarkwonAdapter.builder(R.layout.adapter_default_entry, R.id.markdown_text)
                .include(TableBlock.class, TableEntry.create(builder -> builder
                        .tableLayout(R.layout.adapter_table_block, R.id.table_layout)
                        .textLayoutIsRoot(R.layout.view_table_entry_cell)))
                .build();
    }

    /**
     * Adds Lemmy's Markdown last, as {@link LemmyMarkdownPlugin} needs, and builds. Lemmy renders Markdown without raw
     * HTML, so no HtmlPlugin: tags show as typed.
     */
    @NonNull
    private static Markwon buildWithLemmyMarkdown(@NonNull Markwon.Builder builder, @NonNull Context context) {
        LemmyMarkdownPlugin lemmyMarkdown = new LemmyMarkdownPlugin(context.getString(R.string.spoiler));
        Markwon markwon = builder.usePlugin(lemmyMarkdown).build();
        lemmyMarkdown.attach(markwon);
        return markwon;
    }

    private static final Pattern emptyPattern = Pattern.compile("!\\[\\]\\((.*?)\\)");
    private static final Pattern nonEmptyPattern = Pattern.compile("!\\[(.*?)\\]\\((.*?)\\)");

}
