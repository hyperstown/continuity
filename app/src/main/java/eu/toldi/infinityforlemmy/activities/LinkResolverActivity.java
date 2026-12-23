package eu.toldi.infinityforlemmy.activities;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.browser.customtabs.CustomTabColorSchemeParams;
import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsIntent;
import androidx.browser.customtabs.CustomTabsService;
import androidx.core.util.Consumer;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.comment.ParseComment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.post.ParsePost;
import eu.toldi.infinityforlemmy.utils.DownloadFileName;
import eu.toldi.infinityforlemmy.utils.LemmyLink;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.MediaKind;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import okhttp3.HttpUrl;
import retrofit2.Call;

/**
 * Opens a link where it is shown best: pictures and videos in the app's viewers; communities, people, posts and comments
 * in their screens, also those of other instances; and every other page the way the user chose in the settings.
 */
public class LinkResolverActivity extends BaseActivity {

    public static final String EXTRA_IS_NSFW = "EIN";

    private static final Pattern ADDRESS_IN_TEXT = Pattern.compile("(?:https?|vger)://\\S+");
    /** Links to things on this device. A text from the internet has no business with them. */
    private static final List<String> LOCAL_SCHEMES = Arrays.asList("file", "content", "android.resource", "javascript", "data");
    /** What is found faster than this needs no dialog. */
    private static final long DIALOG_DELAY_MILLIS = 400;

    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    @Named("no_oauth")
    RetrofitHolder mRetrofit;
    @Inject
    RedditDataRoomDatabase mRedditDataRoomDatabase;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    Executor mExecutor;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private HttpUrl url;
    @Nullable
    private String accessToken;
    @Nullable
    private Call<String> request;
    @Nullable
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        accessToken = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null);

        String link = getLink(getIntent());
        if (link == null || link.isEmpty()) {
            leaveWith(R.string.invalid_link);
            return;
        }
        url = LemmyLink.readAddress(link, mRetrofit.getBaseURL());
        if (url == null) {
            openInOtherApp(link);
        } else {
            open();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (request != null) {
            request.cancel();
        }
        if (dialog != null) {
            dialog.dismiss();
        }
        super.onDestroy();
    }

    /** Texts that other apps share often name the page before its address. */
    @Nullable
    private static String getLink(Intent intent) {
        if (intent.getDataString() != null) {
            return intent.getDataString();
        }
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        Matcher address = ADDRESS_IN_TEXT.matcher(text == null ? "" : text);
        return address.find() ? address.group() : null;
    }

    private void open() {
        Intent viewer = getViewer();
        // These websites have pages such as /c/name and /u/name, too.
        LemmyLink link = viewer != null || isOn("youtube.com") || isOn("reddit.com") || isOn("patreon.com") ? null
                : LemmyLink.read(url);
        if (viewer != null) {
            leaveFor(viewer);
        } else if (link == null) {
            openPage();
        } else if (link.fullName != null) {
            openName(link);
        } else if (!link.host.equals(LemmyUtils.host(mRetrofit.getBaseURL()))) {
            resolve(link.address, () -> askItsInstance(link));
        } else if (link.kind == LemmyLink.Kind.POST) {
            leaveFor(postIntent(link.id));
        } else {
            // The screen needs the post that the comment belongs to.
            ask(mRetrofit.getRetrofit().create(LemmyAPI.class).getComment(link.id, accessToken),
                    body -> commentIntent(new JSONObject(body).getJSONObject("comment_view")), this::leaveFor,
                    this::openUnresolved);
        }
    }

    /** Names work on every instance. All that can be wrong is that the website is no instance at all. */
    private void openName(LemmyLink link) {
        Intent screen = nameIntent(link.kind == LemmyLink.Kind.COMMUNITY, link.fullName);
        if (link.isHostNamed || link.host.equals(LemmyUtils.host(mRetrofit.getBaseURL()))) {
            leaveFor(screen);
            return;
        }
        mExecutor.execute(() -> {
            boolean isInstance = mRedditDataRoomDatabase.subscribedSubredditDao().hasCommunityOf(link.host);
            handler.post(() -> {
                if (isInstance) {
                    leaveFor(screen);
                } else {
                    resolve(link.address, this::openPage);
                }
            });
        });
    }

    /** Lets the user's instance find a thing by its address, because every instance has its own ids. */
    private void resolve(String address, Runnable otherwise) {
        ask(mRetrofit.getRetrofit().create(LemmyAPI.class).resolveObject(address, accessToken), body -> {
            JSONObject found = new JSONObject(body);
            JSONObject post = found.optJSONObject("post");
            JSONObject comment = found.optJSONObject("comment");
            JSONObject community = found.optJSONObject("community");
            if (post != null) {
                return postIntent(post.getJSONObject("post").getInt("id"));
            } else if (comment != null) {
                return commentIntent(comment);
            } else if (community != null) {
                return nameIntent(true, fullName(community.getJSONObject("community")));
            }
            return nameIntent(false, fullName(found.getJSONObject("person").getJSONObject("person")));
        }, this::leaveFor, otherwise);
    }

    /**
     * The link can lead to an instance's copy of something from a third one. Only the original address finds it
     * everywhere, and the instance of the link knows that.
     */
    private void askItsInstance(LemmyLink link) {
        LemmyAPI api = mRetrofit.forAccount(url.resolve("/").toString(), null).create(LemmyAPI.class);
        boolean isPost = link.kind == LemmyLink.Kind.POST;
        ask(isPost ? api.postInfo(link.id, null, null) : api.getComment(link.id, null),
                body -> new JSONObject(body).getJSONObject(isPost ? "post_view" : "comment_view")
                        .getJSONObject(isPost ? "post" : "comment").getString("ap_id"),
                original -> {
                    if (original.equals(link.address)) {
                        openUnresolved();
                    } else {
                        resolve(original, this::openUnresolved);
                    }
                }, this::openUnresolved);
    }

    private <T> void ask(Call<String> call, ApiCall.Reader<T> reader, Consumer<T> found, Runnable notFound) {
        if (dialog == null) {
            handler.postDelayed(this::showDialog, DIALOG_DELAY_MILLIS);
        }
        request = call;
        ApiCall.start(call, reader, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(T result) {
                if (!isFinishing() && !isDestroyed()) {
                    found.accept(result);
                }
            }

            @Override
            public void onFailure(LoadFailure failure) {
                if (!isFinishing() && !isDestroyed()) {
                    notFound.run();
                }
            }
        });
    }

    /** Some instances take long to look at another one, so the user can go on without them. */
    private void showDialog() {
        if (dialog != null || isFinishing()) {
            return;
        }
        ProgressBar progress = new ProgressBar(this);
        int padding = getResources().getDimensionPixelSize(R.dimen.link_progress_padding);
        progress.setPadding(padding, padding, padding, 0);
        dialog = new MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.opening_link)
                .setMessage(url.toString())
                .setView(progress)
                .setPositiveButton(R.string.open_in_browser, (view, which) -> openPage())
                .setNegativeButton(R.string.cancel, (view, which) -> finish())
                .setOnCancelListener(view -> finish())
                .show();
    }

    private Intent postIntent(int id) {
        return new Intent(this, ViewPostDetailActivity.class).putExtra(ViewPostDetailActivity.EXTRA_POST_ID, id);
    }

    private Intent commentIntent(JSONObject commentView) throws JSONException {
        Comment comment = ParseComment.parseSingleComment(commentView);
        return postIntent(comment.getPostId())
                .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID, comment.getId())
                .putExtra(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_PARENT_ID, comment.getParentId());
    }

    private Intent nameIntent(boolean isCommunity, String fullName) {
        return isCommunity ? ViewSubredditDetailActivity.intent(this, fullName) : ViewUserDetailActivity.intent(this, fullName);
    }

    private static String fullName(JSONObject communityOrPerson) throws JSONException {
        return LemmyUtils.fullName(communityOrPerson.getString("name"), communityOrPerson.getString("actor_id"));
    }

    /** The app's own viewer for a picture, a video or a page that shows one, or null for all other pages. */
    @Nullable
    private Intent getViewer() {
        boolean isNsfw = getIntent().getBooleanExtra(EXTRA_IS_NSFW, false);
        MediaKind kind = MediaKind.of(null, url.toString());
        if (kind == MediaKind.VIDEO) {
            boolean isImgur = isOn("imgur.com");
            return new Intent(this, ViewVideoActivity.class)
                    .setData(Uri.parse(isImgur ? ParsePost.imgurVideo(url).toString() : url.toString()))
                    .putExtra(ViewVideoActivity.EXTRA_VIDEO_TYPE,
                            isImgur ? ViewVideoActivity.VIDEO_TYPE_IMGUR : ViewVideoActivity.VIDEO_TYPE_DIRECT)
                    .putExtra(ViewVideoActivity.EXTRA_IS_NSFW, isNsfw);
        } else if (kind != MediaKind.NONE) {
            String fileName = DownloadFileName.fromUrl(url.toString(), "image");
            return new Intent(this, ViewImageOrGifActivity.class)
                    .putExtra(kind == MediaKind.GIF ? ViewImageOrGifActivity.EXTRA_GIF_URL_KEY
                            : ViewImageOrGifActivity.EXTRA_IMAGE_URL_KEY, url.toString())
                    .putExtra(ViewImageOrGifActivity.EXTRA_FILE_NAME_KEY, fileName)
                    .putExtra(ViewImageOrGifActivity.EXTRA_POST_TITLE_KEY, fileName)
                    .putExtra(ViewImageOrGifActivity.EXTRA_IS_NSFW, isNsfw);
        }

        List<String> path = new ArrayList<>(url.pathSegments());
        path.remove("");
        String streamable = ParsePost.streamableCode(url);
        if (streamable != null) {
            return new Intent(this, ViewVideoActivity.class)
                    .putExtra(ViewVideoActivity.EXTRA_VIDEO_TYPE, ViewVideoActivity.VIDEO_TYPE_STREAMABLE)
                    .putExtra(ViewVideoActivity.EXTRA_STREAMABLE_SHORT_CODE, streamable)
                    .putExtra(ViewVideoActivity.EXTRA_IS_NSFW, isNsfw);
        } else if (isOn("redgifs.com") && path.size() == 2 && path.get(0).equals("watch")) {
            return new Intent(this, ViewVideoActivity.class)
                    .putExtra(ViewVideoActivity.EXTRA_VIDEO_TYPE, ViewVideoActivity.VIDEO_TYPE_REDGIFS)
                    .putExtra(ViewVideoActivity.EXTRA_REDGIFS_ID, path.get(1))
                    .putExtra(ViewVideoActivity.EXTRA_IS_NSFW, true);
        } else if (isOn("imgur.com") && (path.size() == 1 || path.size() == 2)) {
            String album = path.size() == 1 ? "" : path.get(0).toLowerCase(Locale.ROOT);
            int type = album.isEmpty() ? ViewImgurMediaActivity.IMGUR_TYPE_IMAGE
                    : album.equals("gallery") ? ViewImgurMediaActivity.IMGUR_TYPE_GALLERY
                    : album.equals("a") || album.equals("album") ? ViewImgurMediaActivity.IMGUR_TYPE_ALBUM : -1;
            return type < 0 ? null : new Intent(this, ViewImgurMediaActivity.class)
                    .putExtra(ViewImgurMediaActivity.EXTRA_IMGUR_TYPE, type)
                    .putExtra(ViewImgurMediaActivity.EXTRA_IMGUR_ID, imgurId(path.get(path.size() - 1)));
        }
        return null;
    }

    /** The Imgur ID in a path segment, which may start with a title slug: funny-cat-AbC123 is AbC123. */
    static String imgurId(String pathSegment) {
        int dash = pathSegment.lastIndexOf('-');
        return dash < 0 || dash == pathSegment.length() - 1 ? pathSegment : pathSegment.substring(dash + 1);
    }

    private boolean isOn(String website) {
        return url.host().equals(website) || url.host().endsWith("." + website);
    }

    private void openUnresolved() {
        Toast.makeText(getApplicationContext(), R.string.could_not_resolve_link, Toast.LENGTH_SHORT).show();
        openPage();
    }

    private void openPage() {
        Uri page = Uri.parse(url.toString());
        String choice = mSharedPreferences.getString(SharedPreferencesUtils.LINK_HANDLER, "0");
        boolean isOpen = choice.equals("0") ? openInBrowser(page) || openInCustomTab(page)
                : choice.equals("1") && (openInCustomTab(page) || openInBrowser(page));
        if (!isOpen) {
            startActivity(new Intent(this, WebViewActivity.class).setData(page));
        }
        finish();
    }

    private boolean openInBrowser(Uri page) {
        Intent intent = new Intent(Intent.ACTION_VIEW, page).addCategory(Intent.CATEGORY_BROWSABLE);
        if (new Intent(intent).setPackage(getPackageName()).resolveActivity(getPackageManager()) != null) {
            // This app opens the links of this website, so only a browser may be asked: anything else ends up here again.
            intent.setSelector(new Intent(Intent.ACTION_VIEW, Uri.fromParts("http", "", null))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        }
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private boolean openInCustomTab(Uri page) {
        List<String> browsers = new ArrayList<>();
        for (ResolveInfo browser : getPackageManager().queryIntentServices(
                new Intent(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION), 0)) {
            browsers.add(browser.serviceInfo.packageName);
        }
        // The default browser if it can, otherwise another one
        String browser = CustomTabsClient.getPackageName(this, browsers);
        if (browser == null) {
            return false;
        }
        CustomTabsIntent intent = new CustomTabsIntent.Builder()
                .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                .setDefaultColorSchemeParams(new CustomTabColorSchemeParams.Builder()
                        .setToolbarColor(mCustomThemeWrapper.getColorPrimary())
                        .build())
                .build();
        intent.intent.setPackage(browser);
        try {
            intent.launchUrl(this, page);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** Mail addresses, Matrix rooms, magnet links and the like */
    private void openInOtherApp(String link) {
        Uri uri = Uri.parse(link);
        if (uri.getScheme() == null || LOCAL_SCHEMES.contains(uri.getScheme().toLowerCase(Locale.ROOT))) {
            leaveWith(R.string.invalid_link);
            return;
        }
        try {
            leaveFor(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException | SecurityException e) {
            leaveWith(R.string.no_app);
        }
    }

    private void leaveFor(@NonNull Intent intent) {
        startActivity(intent);
        finish();
    }

    private void leaveWith(int messageId) {
        Toast.makeText(getApplicationContext(), messageId, Toast.LENGTH_SHORT).show();
        finish();
    }

    /** Its window is empty; the screen behind stays visible. */
    @Override
    public boolean isImmersiveInterface() {
        return true;
    }

    @Override
    public SharedPreferences getDefaultSharedPreferences() {
        return mSharedPreferences;
    }

    @Override
    protected CustomThemeWrapper getCustomThemeWrapper() {
        return mCustomThemeWrapper;
    }

    @Override
    protected void applyCustomTheme() {
    }
}
