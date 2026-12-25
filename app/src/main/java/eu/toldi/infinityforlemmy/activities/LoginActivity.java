package eu.toldi.infinityforlemmy.activities;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.account.AccountSettingsAPI;
import eu.toldi.infinityforlemmy.account.AccountSync;
import eu.toldi.infinityforlemmy.adapters.CustomArrayAdapter;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LemmyAPI;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ActivityLoginBinding;
import eu.toldi.infinityforlemmy.dto.AccountLoginDTO;
import eu.toldi.infinityforlemmy.lemmyverse.FetchInstancesListener;
import eu.toldi.infinityforlemmy.lemmyverse.LemmyInstance;
import eu.toldi.infinityforlemmy.lemmyverse.LemmyVerseFetchInstances;
import eu.toldi.infinityforlemmy.site.FetchSiteInfo;
import eu.toldi.infinityforlemmy.site.SiteInfo;
import eu.toldi.infinityforlemmy.user.MyUserInfo;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;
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

    public static final String EXTRA_INPUT_USERNAME = "INPUT_USERNAME";
    public static final String EXTRA_INPUT_INSTANCE = "INPUT_INSTANCE";

    private ActivityLoginBinding binding;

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
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    AccountSync mAccountSync;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);

        setImmersiveModeNotApplicableBelowAndroid16();

        super.onCreate(savedInstanceState);

        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyCustomTheme();

        if (isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.coordinatorLayoutLoginActivity, new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, true, isForcedImmersiveInterface());

                    setMargins(binding.toolbarLoginActivity,
                            allInsets.left,
                            allInsets.top,
                            allInsets.right,
                            BaseActivity.IGNORE_MARGIN);

                    binding.nestedScrollViewLoginActivity.setPadding(
                            allInsets.left,
                            0,
                            allInsets.right,
                            allInsets.bottom
                    );

                    return WindowInsetsCompat.CONSUMED;
                }
            });
        }

        enableSwipeRightToGoBack();

        setSupportActionBar(binding.toolbarLoginActivity);

        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        // Get username and instance from intent
        Intent intent = getIntent();
        String username_intent = intent.getStringExtra(EXTRA_INPUT_USERNAME);
        String instance_intent = intent.getStringExtra(EXTRA_INPUT_INSTANCE);
        if (username_intent != null) {
            binding.usernameInput.setText(username_intent);
        }
        if (instance_intent != null) {
            binding.instanceUrlInput.setText(instance_intent);
        }

        showInstances(java.util.Collections.emptyList());
        binding.instanceUrlInput.setOnClickListener(view -> showInstanceListIfEmpty());
        binding.instanceUrlInput.setOnFocusChangeListener((view, hasFocus) -> {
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


        binding.userLoginButton.setOnClickListener(view -> login());
        binding.registerOnInstance.setOnClickListener(v -> {
            String origin = instanceOrigin();
            if (origin != null) SignupDialog.forInstance(origin).show(getSupportFragmentManager(), "registration");
        });
        binding.forgotPassword.setOnClickListener(v -> askForEmail(false));
        getSupportFragmentManager().setFragmentResultListener("registration", this, (key, result) -> {
            String origin = result.getString("origin");
            binding.instanceUrlInput.setText(origin);
            binding.usernameInput.setText(result.getString("username"));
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
        binding.instanceUrlInput.setAdapter(new CustomArrayAdapter(this, android.R.layout.simple_dropdown_item_1line,
                new ArrayList<>(names), mCustomThemeWrapper));
    }

    private void showInstanceListIfEmpty() {
        if (binding.instanceUrlInput.getText().length() == 0 && !isFinishing()) {
            binding.instanceUrlInput.showDropDown();
        }
    }

    private void login() {
        if (!checkFields()) return;

        String instance = instanceOrigin();
        if (instance == null) return;
        String username = binding.usernameInput.getText().toString().trim();
        String twoFactorCode = binding.user2faTokenInput.getText().toString().trim();
        AccountLoginDTO credentials = new AccountLoginDTO(username, binding.userPasswordInput.getText().toString(),
                twoFactorCode.isEmpty() ? null : twoFactorCode);
        setLoginInProgress(true);
        LemmyAPI api = mRetrofit.forAccount(instance, null).create(LemmyAPI.class);
        api.userLogin(credentials).enqueue(new Callback<String>() {
            @Override
            public void onResponse(@NonNull Call<String> call, @NonNull Response<String> response) {
                if (isLeft()) {
                    return;
                } else if (!response.isSuccessful()) {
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
                if (!isLeft()) {
                    setLoginInProgress(false);
                    Toast.makeText(LoginActivity.this, R.string.cannot_fetch_user_info, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private String instanceOrigin() {
        String text = binding.instanceUrlInput.getText().toString();
        String instance = LemmyUtils.instanceUrl(text);
        if (instance == null) {
            binding.instanceUrlInput.setError(getString(text.trim().isEmpty()
                    ? R.string.instance_cannot_be_empty : R.string.invalid_instance_address));
            binding.instanceUrlInput.requestFocus();
        }
        return instance;
    }

    LemmyAPI registrationApi(String origin) {
        return mRetrofit.forAccount(origin, null).create(LemmyAPI.class);
    }

    private void loadAccount(String instance, String token) {
        FetchSiteInfo.fetchSiteInfo(mRetrofit, instance, token, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(SiteInfo siteInfo) {
                if (isLeft()) {
                    return;
                }
                MyUserInfo user = siteInfo.getUser();
                if (user == null) {
                    onFailure(new LoadFailure(200, null));
                    return;
                }
                boolean canDownvote = siteInfo.isEnable_downvotes();
                boolean bearerAuth = siteInfo.supportsBearerAuth();
                mAccountSync.signIn(new Account(user.getQualifiedName(), user.getDisplayName(), token, null,
                        user.getProfileImageUrl(), user.getBannerImageUrl(), true, instance, canDownvote), siteInfo, () -> {
                    mRetrofit.setAccount(instance, bearerAuth ? token : null);
                    SharedPreferencesUtils.putRoles(mCurrentAccountSharedPreferences.edit(), user)
                            .putString(SharedPreferencesUtils.ACCESS_TOKEN, token)
                            .putString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, user.getQualifiedName())
                            .putString(SharedPreferencesUtils.ACCOUNT_INSTANCE, instance)
                            .putString(SharedPreferencesUtils.ACCOUNT_IMAGE_URL, user.getProfileImageUrl())
                            .putBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, canDownvote)
                            .putBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, bearerAuth)
                            .putBoolean(SharedPreferencesUtils.instanceBearerAuthKey(instance), bearerAuth)
                            .apply();
                    setResult(Activity.RESULT_OK, new Intent());
                    finish();
                });
            }

            @Override
            public void onFailure(LoadFailure failure) {
                if (!isLeft()) {
                    setLoginInProgress(false);
                    Toast.makeText(LoginActivity.this, getString(R.string.cannot_fetch_user_info) + "\n"
                            + failure.describe(LoginActivity.this), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    /** Whether the user has changed their mind. An account must not become the current one after that. */
    private boolean isLeft() {
        return isFinishing() || isDestroyed();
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
                    binding.user2faTokenInput.setError(getString(R.string.login_activity_2fa_prompt));
                    binding.user2faTokenInput.requestFocus();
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
        String typed = binding.usernameInput.getText().toString().trim();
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
        binding.userLoginButton.setEnabled(!inProgress);
        binding.registerOnInstance.setEnabled(!inProgress);
        binding.forgotPassword.setEnabled(!inProgress);
        binding.loginProgress.setVisibility(inProgress ? View.VISIBLE : View.GONE);
    }

    private boolean checkFields() {
        boolean result = true;
        Editable username = binding.usernameInput.getText();
        Editable password = binding.userPasswordInput.getText();
        Editable instance = binding.instanceUrlInput.getText();
        if(instance == null || instance.toString().trim().isEmpty()) {
            binding.instanceUrlInput.setError(getString(R.string.instance_cannot_be_empty));
            result = false;
        }
        if(username == null || username.toString().trim().isEmpty()) {
            binding.usernameInput.setError(getString(R.string.username_cannot_be_empty));
            result = false;
        }
        if(password == null || password.toString().isEmpty()) {
            binding.userPasswordInput.setError(getString(R.string.password_cannot_be_empty));
            result = false;
        }
        return result;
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
        binding.coordinatorLayoutLoginActivity.setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbarLayoutLoginActivity, null, binding.toolbarLoginActivity);
        int primary = mCustomThemeWrapper.getPrimaryTextColor();
        int secondary = mCustomThemeWrapper.getSecondaryTextColor();
        int accent = mCustomThemeWrapper.getColorAccent();
        binding.loginTitle.setTextColor(primary);
        binding.twoFaInfOTextViewLoginActivity.setTextColor(secondary);
        Drawable infoDrawable = Utils.getTintedDrawable(this, R.drawable.ic_info_preference_24dp, secondary);
        binding.twoFaInfOTextViewLoginActivity.setCompoundDrawablesWithIntrinsicBounds(infoDrawable, null, null, null);
        for (TextInputLayout layout : new TextInputLayout[]{binding.instanceLayout, binding.usernameLayout, binding.passwordLayout, binding.tokenLayout}) {
            layout.setBoxStrokeColor(accent);
            layout.setHintTextColor(android.content.res.ColorStateList.valueOf(accent));
            layout.setDefaultHintTextColor(android.content.res.ColorStateList.valueOf(secondary));
            layout.setHelperTextColor(android.content.res.ColorStateList.valueOf(secondary));
            layout.setEndIconTintList(android.content.res.ColorStateList.valueOf(secondary));
        }
        for (TextView field : new TextView[]{binding.instanceUrlInput, binding.usernameInput, binding.userPasswordInput, binding.user2faTokenInput}) {
            field.setTextColor(primary);
        }
        applyButtonTheme(binding.userLoginButton);
        binding.registerOnInstance.setTextColor(accent);
        binding.forgotPassword.setTextColor(accent);
        if (typeface != null) {
            Utils.setFontToAllTextViews(binding.coordinatorLayoutLoginActivity, typeface);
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
