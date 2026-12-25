package eu.toldi.infinityforlemmy.activities;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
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
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.media.MediaLink;
import eu.toldi.infinityforlemmy.utils.LemmyLink;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import okhttp3.HttpUrl;
import retrofit2.Call;

/**
 * Opens a link where it is shown best: pictures and videos in the app's viewers; communities, people, posts and comments
 * in their screens, also those of other instances; and every other page the way the user chose in the settings.
 */
public class LinkResolverActivity extends BaseActivity {

    public static final String EXTRA_IS_NSFW = "EIN";
    /** Whether the page is wanted, even if the app could show what is on it. */
    private static final String EXTRA_IS_FOR_BROWSER = "EIFB";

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

    /** Opens the page the way the user chose for pages in the settings, whatever it shows. */
    public static Intent browserIntent(Context context, String link) {
        return new Intent(context, LinkResolverActivity.class).setData(Uri.parse(link)).putExtra(EXTRA_IS_FOR_BROWSER, true);
    }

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
        } else if (getIntent().getBooleanExtra(EXTRA_IS_FOR_BROWSER, false)) {
            openPage();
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
            leaveFor(ViewPostDetailActivity.intent(this, link.id, 0));
        } else {
            // The screen needs the post that the comment belongs to.
            ask(mRetrofit.getRetrofit().create(LemmyAPI.class).getComment(link.id, accessToken),
                    body -> ViewPostDetailActivity.intent(this, Comment.readAnswer(body)), this::leaveFor,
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
                return ViewPostDetailActivity.intent(this, post.getJSONObject("post").getInt("id"), 0);
            } else if (comment != null) {
                return ViewPostDetailActivity.intent(this, Comment.read(comment));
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

    private Intent nameIntent(boolean isCommunity, String fullName) {
        return isCommunity ? ViewSubredditDetailActivity.intent(this, fullName) : ViewUserDetailActivity.intent(this, fullName);
    }

    private static String fullName(JSONObject communityOrPerson) throws JSONException {
        return LemmyUtils.fullName(communityOrPerson.getString("name"), communityOrPerson.getString("actor_id"));
    }

    /** The app's own viewer for a picture, a video or a page that shows one, or null for all other pages. */
    @Nullable
    private Intent getViewer() {
        MediaLink link = MediaLink.read(url, null);
        return link == null ? null
                : MediaActivity.intent(this, link, url.toString(), getIntent().getBooleanExtra(EXTRA_IS_NSFW, false));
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
        // If the user wants a browser, Android itself looks for the website's own app first.
        boolean isOpen = choice.equals("0") ? openInBrowser(this, page) || openInCustomTab(page)
                : openInOwnApp(page) || choice.equals("1") && (openInCustomTab(page) || openInBrowser(this, page));
        if (!isOpen) {
            startActivity(new Intent(this, WebViewActivity.class).setData(page));
        }
        finish();
    }

    private static boolean isForThisApp(Activity activity, Intent intent) {
        return new Intent(intent).setPackage(activity.getPackageName()).resolveActivity(activity.getPackageManager()) != null;
    }

    /** @return whether the website has an app of its own here, which the user lets open its links */
    private boolean openInOwnApp(Uri page) {
        Intent intent = new Intent(Intent.ACTION_VIEW, page).addCategory(Intent.CATEGORY_BROWSABLE);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || isForThisApp(this, intent)
                || !mSharedPreferences.getBoolean(SharedPreferencesUtils.PREFER_NATIVE_APPS, true)) {
            return false;
        }
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** @return whether there is an app for the page */
    static boolean openInBrowser(Activity activity, Uri page) {
        Intent intent = new Intent(Intent.ACTION_VIEW, page).addCategory(Intent.CATEGORY_BROWSABLE);
        if (isForThisApp(activity, intent)) {
            // This app opens the links of this website, so only a browser may be asked: anything else ends up here again.
            intent.setSelector(new Intent(Intent.ACTION_VIEW, Uri.fromParts("http", "", null))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        }
        try {
            activity.startActivity(intent);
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
