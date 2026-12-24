package eu.toldi.infinityforlemmy.activities;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;

import javax.inject.Inject;
import javax.inject.Named;

import butterknife.BindView;
import butterknife.ButterKnife;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.utils.DeviceLock;
import eu.toldi.infinityforlemmy.utils.Utils;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.graphics.Insets;
import android.view.View;

public class LockScreenActivity extends BaseActivity {

    @BindView(R.id.text_view_lock_screen_activity)
    TextView textView;
    @BindView(R.id.unlock_button_lock_screen_activity)
    MaterialButton unlockButton;
    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);

        setImmersiveModeNotApplicableBelowAndroid16();

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lock_screen);

        if (isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.constraint_layout_lock_screen_activity), new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, false, isForcedImmersiveInterface());

                    findViewById(R.id.constraint_layout_lock_screen_activity).setPadding(
                            allInsets.left,
                            allInsets.top,
                            allInsets.right,
                            allInsets.bottom
                    );

                    return WindowInsetsCompat.CONSUMED;
                }
            });
        }
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Authentication controls when this screen closes.
            }
        });

        ButterKnife.bind(this);

        applyCustomTheme();

        unlockButton.setOnClickListener(view -> {
            authenticate();
        });

        authenticate();
    }

    private void authenticate() {
        if (DeviceLock.isSet(this)) {
            DeviceLock.ask(this, R.string.unlock, this::finish, null);
        } else {
            finish();
        }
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
        textView.setTextColor(mCustomThemeWrapper.getPrimaryTextColor());
        unlockButton.setTextColor(mCustomThemeWrapper.getButtonTextColor());
        unlockButton.setBackgroundColor(mCustomThemeWrapper.getColorPrimaryLightTheme());
        if (typeface != null) {
            textView.setTypeface(typeface);
            unlockButton.setTypeface(typeface);
        }
    }

}