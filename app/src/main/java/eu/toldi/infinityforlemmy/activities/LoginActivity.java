package eu.toldi.infinityforlemmy.activities;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.util.Log;
import android.view.InflateException;
import android.view.MenuItem;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatAutoCompleteTextView;
import androidx.appcompat.widget.Toolbar;
import androidx.coordinatorlayout.widget.CoordinatorLayout;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import butterknife.BindView;
import butterknife.ButterKnife;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.account.AccountSettingsAPI;
import eu.toldi.infinityforlemmy.adapters.CustomArrayAdapter;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.asynctasks.ParseAndInsertNewAccount;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.slidr.Slidr;
import eu.toldi.infinityforlemmy.dto.AccountLoginDTO;
import eu.toldi.infinityforlemmy.lemmyverse.FetchInstancesListener;
import eu.toldi.infinityforlemmy.lemmyverse.LemmyInstance;
import eu.toldi.infinityforlemmy.lemmyverse.LemmyVerseFetchInstances;
import eu.toldi.infinityforlemmy.site.FetchSiteInfo;
import eu.toldi.infinityforlemmy.site.SiteInfo;
import eu.toldi.infinityforlemmy.user.MyUserInfo;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
import okhttp3.HttpUrl;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.graphics.Insets;
import android.view.View;

public class LoginActivity extends BaseActivity {

    private static final String ENABLE_DOM_STATE = "EDS";
    private static final String IS_AGREE_TO_USER_AGGREMENT_STATE = "IATUAS";

    public static final String EXTRA_INPUT_USERNAME = "INPUT_USERNAME";
    public static final String EXTRA_INPUT_INSTANCE = "INPUT_INSTANCE";

    @BindView(R.id.coordinator_layout_login_activity)
    CoordinatorLayout coordinatorLayout;
    @BindView(R.id.appbar_layout_login_activity)
    AppBarLayout appBarLayout;
    @BindView(R.id.toolbar_login_activity)
    Toolbar toolbar;
    @BindView(R.id.two_fa_infO_text_view_login_activity)
    TextView twoFAInfoTextView;

    @BindView(R.id.instance_url_input)
    AppCompatAutoCompleteTextView instance_input;
    @BindView(R.id.username_input)
    TextInputEditText username_input;
    @BindView(R.id.user_password_input)
    TextInputEditText password_input;
    @BindView(R.id.user_2fa_token_input)
    TextInputEditText token_2fa_input;

    @BindView(R.id.user_login_button)
    Button loginButton;

    @BindView(R.id.login_progress)
    ProgressBar progressBar;
    @BindView(R.id.login_title)
    TextView titleTextView;
    @BindView(R.id.instance_layout)
    TextInputLayout instanceLayout;
    @BindView(R.id.username_layout)
    TextInputLayout usernameLayout;
    @BindView(R.id.password_layout)
    TextInputLayout passwordLayout;
    @BindView(R.id.token_layout)
    TextInputLayout tokenLayout;
    @BindView(R.id.register_on_instance)
    Button registerButton;
    @BindView(R.id.forgot_password)
    Button forgotPasswordButton;

    /** Large general-purpose instances, offered before the full list from Lemmyverse loads. */
    private static final String[] POPULAR_INSTANCES = {
            "lemmy.world", "lemmy.ml", "sh.itjust.works", "lemmy.dbzer0.com", "programming.dev", "feddit.org",
            "lemmy.zip", "lemmy.ca", "lemmy.blahaj.zone", "sopuli.xyz", "discuss.tchncs.de", "beehaw.org",
            "reddthat.com", "ani.social"
    };

    @Inject
    @Named("no_oauth")
    RetrofitHolder mRetrofit;

    @Inject
    @Named("lemmyVerse")
    Retrofit mLemmyVerseRetrofit;

    @Inject
    RedditDataRoomDatabase mRedditDataRoomDatabase;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    Executor mExecutor;
    private String authCode;
    private boolean enableDom = false;
    private boolean isAgreeToUserAgreement = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);

        setImmersiveModeNotApplicableBelowAndroid16();

        super.onCreate(savedInstanceState);

        try {
            setContentView(R.layout.activity_login);
        } catch (InflateException ie) {
            Log.e("LoginActivity", "Failed to inflate LoginActivity: " + ie.getMessage());
            Toast.makeText(LoginActivity.this, R.string.no_system_webview_error, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        ButterKnife.bind(this);

        applyCustomTheme();

        if (isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(coordinatorLayout, new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, true, isForcedImmersiveInterface());

                    setMargins(toolbar,
                            allInsets.left,
                            allInsets.top,
                            allInsets.right,
                            BaseActivity.IGNORE_MARGIN);

                    findViewById(R.id.nested_scroll_view_login_activity).setPadding(
                            allInsets.left,
                            0,
                            allInsets.right,
                            allInsets.bottom
                    );

                    return WindowInsetsCompat.CONSUMED;
                }
            });
        }

        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.SWIPE_RIGHT_TO_GO_BACK, true)) {
            mSliderPanel = Slidr.attach(this);
        }

        setSupportActionBar(toolbar);

        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        if (savedInstanceState != null) {
            enableDom = savedInstanceState.getBoolean(ENABLE_DOM_STATE);
            isAgreeToUserAgreement = savedInstanceState.getBoolean(IS_AGREE_TO_USER_AGGREMENT_STATE);
        }

        // Get username and instance from intent
        Intent intent = getIntent();
        String username_intent = intent.getStringExtra(EXTRA_INPUT_USERNAME);
        String instance_intent = intent.getStringExtra(EXTRA_INPUT_INSTANCE);
        if (username_intent != null) {
            username_input.setText(username_intent);
        }
        if (instance_intent != null) {
            instance_input.setText(instance_intent);
        }

        showInstances(java.util.Collections.emptyList());
        instance_input.setOnClickListener(view -> showInstanceListIfEmpty());
        instance_input.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) showInstanceListIfEmpty();
        });
        LemmyVerseFetchInstances.INSTANCE.fetchInstances(mLemmyVerseRetrofit, new FetchInstancesListener() {

            @Override
            public void onFetchInstancesSuccess(@NonNull List<LemmyInstance> instances) {
                ArrayList<String> instanceNames = new ArrayList<>();
                for (LemmyInstance instance : instances) {
                    instanceNames.add(instance.getFqdn());
                }
                showInstances(instanceNames);
            }
        });


        loginButton.setOnClickListener(view -> login());
        registerButton.setOnClickListener(v -> {
            String origin = instanceOrigin();
            if (origin != null) SignupDialog.forInstance(origin).show(getSupportFragmentManager(), "registration");
        });
        forgotPasswordButton.setOnClickListener(v -> askForEmail(false));
        getSupportFragmentManager().setFragmentResultListener("registration", this, (key, result) -> {
            String origin = result.getString("origin");
            instance_input.setText(origin);
            username_input.setText(result.getString("username"));
            String token = result.getString("jwt");
            if (token != null) {
                setLoginInProgress(true);
                loadAccount(origin, token);
            } else {
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setMessage(result.getString("message")).setPositiveButton(android.R.string.ok, null).show();
            }
        });
    }

    /** Offers the popular instances first, then every other known instance. */
    private void showInstances(List<String> more) {
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>(java.util.Arrays.asList(POPULAR_INSTANCES));
        names.addAll(more);
        instance_input.setAdapter(new CustomArrayAdapter(this, android.R.layout.simple_dropdown_item_1line,
                new ArrayList<>(names), mCustomThemeWrapper));
    }

    private void showInstanceListIfEmpty() {
        if (instance_input.getText().length() == 0 && !isFinishing()) {
            instance_input.showDropDown();
        }
    }

    private void login() {
        if (!checkFields()) return;

        String instance = instanceOrigin();
        if (instance == null) return;
        String username = username_input.getText().toString().trim();
        String twoFactorCode = token_2fa_input.getText().toString().trim();
        AccountLoginDTO credentials = new AccountLoginDTO(username, password_input.getText().toString(),
                twoFactorCode.isEmpty() ? null : twoFactorCode);
        setLoginInProgress(true);
        LemmyAPI api = mRetrofit.forAccount(instance, null).create(LemmyAPI.class);
        api.userLogin(credentials).enqueue(new Callback<String>() {
            @Override
            public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                if (!response.isSuccessful()) {
                    showLoginError(response.errorBody());
                    return;
                }
                try {
                    JSONObject result = new JSONObject(response.body() == null ? "{}" : response.body());
                    String token = result.getString("jwt");
                    if (result.isNull("jwt") || token.isEmpty()) throw new JSONException("Missing token");
                    loadAccount(instance, token);
                } catch (JSONException e) {
                    setLoginInProgress(false);
                    Toast.makeText(LoginActivity.this, R.string.invalid_response, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<String> call, @NonNull Throwable failure) {
                setLoginInProgress(false);
                Toast.makeText(LoginActivity.this, R.string.cannot_fetch_user_info, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private String instanceOrigin() {
        String value = instance_input.getText().toString().trim();
        HttpUrl url = value.isEmpty() ? null : HttpUrl.parse(correctURL(value));
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()) {
            instance_input.setError(getString(R.string.instance_cannot_be_empty));
            instance_input.requestFocus();
            return null;
        }
        return url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString();
    }

    LemmyAPI registrationApi(String origin) {
        return mRetrofit.forAccount(origin, null).create(LemmyAPI.class);
    }

    private void loadAccount(String instance, String token) {
        FetchSiteInfo.fetchSiteInfo(mRetrofit.forAccount(instance, token), token, new FetchSiteInfo.FetchSiteInfoListener() {
            @Override
            public void onFetchSiteInfoSuccess(SiteInfo siteInfo, MyUserInfo user) {
                if (user == null) {
                    onFetchSiteInfoFailed(true);
                    return;
                }
                boolean canDownvote = siteInfo.isEnable_downvotes();
                boolean bearerAuth = siteInfo.supportsBearerAuth();
                ParseAndInsertNewAccount.parseAndInsertNewAccount(mExecutor, new Handler(),
                        user.getQualifiedName(), user.getDisplayName(), token, user.getProfileImageUrl(),
                        user.getBannerImageUrl(), authCode, instance, canDownvote, mRedditDataRoomDatabase,
                        () -> {
                            mRetrofit.setAccount(instance, bearerAuth ? token : null);
                            mCurrentAccountSharedPreferences.edit()
                                    .putString(SharedPreferencesUtils.ACCESS_TOKEN, token)
                                    .putString(SharedPreferencesUtils.ACCOUNT_NAME, user.getDisplayName())
                                    .putString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, user.getQualifiedName())
                                    .putString(SharedPreferencesUtils.ACCOUNT_INSTANCE, instance)
                                    .putString(SharedPreferencesUtils.ACCOUNT_IMAGE_URL, user.getProfileImageUrl())
                                    .putBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, canDownvote)
                                    .putBoolean(SharedPreferencesUtils.ACCOUNT_IS_ADMIN, user.isAdmin())
                                    .putBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, bearerAuth)
                                    .putBoolean(SharedPreferencesUtils.instanceBearerAuthKey(instance), bearerAuth)
                                    .apply();
                            setResult(Activity.RESULT_OK, new Intent());
                            finish();
                        });
            }

            @Override
            public void onFetchSiteInfoFailed(boolean parseFailed) {
                setLoginInProgress(false);
                int error = parseFailed ? R.string.parse_user_info_error : R.string.cannot_fetch_user_info;
                Toast.makeText(LoginActivity.this, error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showLoginError(ResponseBody errorBody) {
        setLoginInProgress(false);
        String message = getString(R.string.cannot_fetch_user_info);
        if (errorBody != null) {
            try (ResponseBody body = errorBody) {
                String error = new JSONObject(body.string()).optString("error");
                if ("incorrect_login".equals(error)) {
                    message = getString(R.string.invalid_username_or_password);
                } else if ("email_not_verified".equals(error)) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.login_email_not_verified_title)
                            .setMessage(R.string.login_email_not_verified)
                            .setPositiveButton(R.string.login_resend_verification, (d, w) -> askForEmail(true))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                    return;
                } else if ("registration_application_is_pending".equals(error)) {
                    message = getString(R.string.login_application_pending);
                } else if ("registration_denied".equals(error)) {
                    message = getString(R.string.login_application_denied);
                } else if ("site_ban".equals(error) || "banned".equals(error)) {
                    message = getString(R.string.login_banned);
                } else if ("deleted".equals(error)) {
                    message = getString(R.string.login_account_deleted);
                } else if ("rate_limit_error".equals(error)) {
                    message = getString(R.string.account_settings_rate_limited);
                } else if ("missing_totp_token".equals(error) || "incorrect_totp_token".equals(error)) {
                    token_2fa_input.setError(getString(R.string.login_activity_2fa_prompt));
                    token_2fa_input.requestFocus();
                    return;
                }
            } catch (JSONException | IOException ignored) {
                // The default message also covers non-JSON responses from an instance proxy.
            }
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    /** Asks the instance to email a password reset link, or a new verification link. */
    private void askForEmail(boolean verification) {
        String instance = instanceOrigin();
        if (instance == null) return;
        EditText email = new EditText(this);
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setHint(R.string.account_settings_email);
        String typed = username_input.getText().toString().trim();
        if (typed.contains("@")) email.setText(typed);
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        frame.setPadding(padding, padding / 2, padding, 0);
        frame.addView(email);
        new MaterialAlertDialogBuilder(this)
                .setTitle(verification ? R.string.login_resend_verification : R.string.login_forgot_password)
                .setMessage(getString(R.string.login_email_prompt, instance))
                .setView(frame)
                .setPositiveButton(R.string.action_send, (d, w) -> {
                    String address = email.getText().toString().trim();
                    if (address.isEmpty()) return;
                    AccountSettingsAPI api = mRetrofit.forAccount(instance, null).create(AccountSettingsAPI.class);
                    java.util.Map<String, String> form = java.util.Collections.singletonMap("email", address);
                    (verification ? api.resendVerificationEmail(form) : api.passwordReset(form)).enqueue(new Callback<String>() {
                        @Override
                        public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                            int message = response.isSuccessful() ? R.string.login_email_sent : R.string.login_email_failed;
                            if (response.errorBody() != null) response.errorBody().close();
                            Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
                        }

                        @Override
                        public void onFailure(@NonNull Call<String> call, @NonNull Throwable t) {
                            Toast.makeText(LoginActivity.this, R.string.login_email_failed, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setLoginInProgress(boolean inProgress) {
        loginButton.setEnabled(!inProgress);
        registerButton.setEnabled(!inProgress);
        forgotPasswordButton.setEnabled(!inProgress);
        progressBar.setVisibility(inProgress ? ProgressBar.VISIBLE : ProgressBar.GONE);
    }

    private boolean checkFields() {
        boolean result = true;
        Editable username = username_input.getText();
        Editable password = password_input.getText();
        Editable instance = instance_input.getText();
        if(instance == null || instance.toString().trim().isEmpty()) {
            instance_input.setError(getString(R.string.instance_cannot_be_empty));
            result = false;
        }
        if(username == null || username.toString().trim().isEmpty()) {
            username_input.setError(getString(R.string.username_cannot_be_empty));
            result = false;
        }
        if(password == null || password.toString().isEmpty()) {
            password_input.setError(getString(R.string.password_cannot_be_empty));
            result = false;
        }
        return result;
    }
    private static String correctURL(String url) {
        if (url == null || url.isEmpty()) {
            throw new IllegalArgumentException("URL cannot be null or empty");
        }

        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://" + url;
        }

        return url;
    }


    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(ENABLE_DOM_STATE, enableDom);
        outState.putBoolean(IS_AGREE_TO_USER_AGGREMENT_STATE, isAgreeToUserAgreement);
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
        coordinatorLayout.setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(appBarLayout, null, toolbar);
        int primary = mCustomThemeWrapper.getPrimaryTextColor();
        int secondary = mCustomThemeWrapper.getSecondaryTextColor();
        int accent = mCustomThemeWrapper.getColorAccent();
        titleTextView.setTextColor(primary);
        twoFAInfoTextView.setTextColor(secondary);
        Drawable infoDrawable = Utils.getTintedDrawable(this, R.drawable.ic_info_preference_24dp, secondary);
        twoFAInfoTextView.setCompoundDrawablesWithIntrinsicBounds(infoDrawable, null, null, null);
        for (TextInputLayout layout : new TextInputLayout[]{instanceLayout, usernameLayout, passwordLayout, tokenLayout}) {
            layout.setBoxStrokeColor(accent);
            layout.setHintTextColor(android.content.res.ColorStateList.valueOf(accent));
            layout.setDefaultHintTextColor(android.content.res.ColorStateList.valueOf(secondary));
            layout.setHelperTextColor(android.content.res.ColorStateList.valueOf(secondary));
            layout.setEndIconTintList(android.content.res.ColorStateList.valueOf(secondary));
        }
        for (TextView field : new TextView[]{instance_input, username_input, password_input, token_2fa_input}) {
            field.setTextColor(primary);
        }
        applyButtonTheme(loginButton);
        registerButton.setTextColor(accent);
        forgotPasswordButton.setTextColor(accent);
        if (typeface != null) {
            Utils.setFontToAllTextViews(coordinatorLayout, typeface);
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return false;
    }
}
