package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.widget.RelativeLayout;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;

import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import butterknife.BindView;
import butterknife.ButterKnife;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.community.LemmyRandom;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;

public class FetchRandomSubredditOrPostActivity extends BaseActivity {

    private static final String EXTRA_IS_POST = "EIP";
    private static final String EXTRA_IS_NSFW = "EIN";

    @BindView(R.id.relative_layout_fetch_random_subreddit_or_post_activity)
    RelativeLayout relativeLayout;
    @Inject
    @Named("no_oauth")
    RetrofitHolder mRetrofit;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    Executor mExecutor;
    private boolean isCanceled = false;

    /** @param isPost whether to open a post, or else a community */
    public static Intent intent(Context context, boolean isPost, boolean isNsfw) {
        return new Intent(context, FetchRandomSubredditOrPostActivity.class)
                .putExtra(EXTRA_IS_POST, isPost)
                .putExtra(EXTRA_IS_NSFW, isNsfw);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplicationContext()).getAppComponent().inject(this);
        super.onCreate(savedInstanceState);
        getOnBackPressedDispatcher().addCallback(this, backCallback);
        setContentView(R.layout.activity_fetch_random_subreddit_or_post);
        applyEdgeToEdgeInsets(findViewById(R.id.relative_layout_fetch_random_subreddit_or_post_activity), null, false);

        ButterKnife.bind(this);

        boolean post = getIntent().getBooleanExtra(EXTRA_IS_POST, false);
        boolean nsfw = getIntent().getBooleanExtra(EXTRA_IS_NSFW, false);
        LemmyRandom.fetch(mRetrofit.getRetrofit(), post, nsfw, mExecutor, new Handler(), new LemmyRandom.Listener() {
            @Override
            public void community(@NonNull String qualifiedName) {
                if (!isCanceled) {
                    startActivity(ViewSubredditDetailActivity.intent(FetchRandomSubredditOrPostActivity.this, qualifiedName));
                    finish();
                }
            }

            @Override
            public void post(int id) {
                if (!isCanceled) {
                    Intent intent = new Intent(FetchRandomSubredditOrPostActivity.this, ViewPostDetailActivity.class);
                    intent.putExtra(ViewPostDetailActivity.EXTRA_POST_ID, id);
                    startActivity(intent);
                    finish();
                }
            }

            @Override
            public void failed() {
                if (!isCanceled) {
                    Toast.makeText(FetchRandomSubredditOrPostActivity.this, R.string.fetch_random_thing_failed, Toast.LENGTH_SHORT).show();
                    finish();
                }
            }
        });
    }

    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            handleBack();
        }
    };

    private void handleBack() {
        defaultBack();
        isCanceled = true;
    }

    /** Runs the default back handling, normally finishing the activity, without re-entering handleBack(). */
    private void defaultBack() {
        backCallback.setEnabled(false);
        getOnBackPressedDispatcher().onBackPressed();
        backCallback.setEnabled(true);
    }

    @Override
    protected SharedPreferences getDefaultSharedPreferences() {
        return mSharedPreferences;
    }

    @Override
    protected CustomThemeWrapper getCustomThemeWrapper() {
        return mCustomThemeWrapper;
    }

    @Override
    protected void applyCustomTheme() {
        relativeLayout.setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
    }
}