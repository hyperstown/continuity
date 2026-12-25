package eu.toldi.infinityforlemmy.settings;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;

import org.greenrobot.eventbus.EventBus;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat;
import eu.toldi.infinityforlemmy.events.RecreateActivityEvent;
import eu.toldi.infinityforlemmy.network.ImageProxyFallback;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public class MiscellaneousPreferenceFragment extends CustomFontPreferenceFragmentCompat {

    public MiscellaneousPreferenceFragment() {
        // Required empty public constructor
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.miscellaneous_preferences, rootKey);

        ListPreference languageListPreference = findPreference(SharedPreferencesUtils.LANGUAGE);
        EditTextPreference anonymousAccountInstance = findPreference(SharedPreferencesUtils.ANONYMOUS_ACCOUNT_INSTANCE);
        ListPreference imageProxyFallback = findPreference(SharedPreferencesUtils.IMAGE_PROXY_FALLBACK);
        EditTextPreference postFeedMaxResolution = findPreference(SharedPreferencesUtils.POST_FEED_MAX_RESOLUTION);
        ListPreference iconPreference = findPreference(SharedPreferencesUtils.ICON_PREFERENCE);

        // Older versions of Android ask the user themselves which app opens a link.
        findPreference(SharedPreferencesUtils.PREFER_NATIVE_APPS).setVisible(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R);
        Preference openByDefault = findPreference(SharedPreferencesUtils.OPEN_BY_DEFAULT);
        openByDefault.setVisible(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S);
        openByDefault.setOnPreferenceClickListener(preference -> {
            Uri app = Uri.fromParts("package", activity.getPackageName(), null);
            try {
                startActivity(new Intent("android.settings.APP_OPEN_BY_DEFAULT_SETTINGS", app));
            } catch (ActivityNotFoundException | SecurityException e) {
                // Some makers have moved that screen. The page about the app leads there, too.
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app));
            }
            return true;
        });

        if (languageListPreference != null) {
            languageListPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                EventBus.getDefault().post(new RecreateActivityEvent());
                return true;
            });
        }

        if (anonymousAccountInstance != null) {
            anonymousAccountInstance.setOnPreferenceChangeListener((preference, newValue) -> {
                String instance = LemmyUtils.instanceUrl((String) newValue);
                if (instance == null) {
                    Toast.makeText(activity, R.string.invalid_instance_address, Toast.LENGTH_LONG).show();
                } else {
                    // Keeps the complete address instead of what was typed. The home screen notices the change.
                    anonymousAccountInstance.setText(instance);
                }
                return false;
            });
        }

        if (imageProxyFallback != null) {
            imageProxyFallback.setSummaryProvider(preference ->
                    getString(R.string.settings_image_proxy_fallback_summary, imageProxyFallback.getEntry()));
            imageProxyFallback.setOnPreferenceChangeListener((preference, newValue) -> {
                ImageProxyFallback.setMode(ImageProxyFallback.Mode.fromValue((String) newValue));
                return true;
            });
        }

        if (postFeedMaxResolution != null) {
            postFeedMaxResolution.setOnPreferenceChangeListener((preference, newValue) -> {
                try {
                    int resolution = Integer.parseInt((String) newValue);
                    if (resolution <= 0) {
                        Toast.makeText(activity, R.string.not_a_valid_number, Toast.LENGTH_SHORT).show();
                        return false;
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(activity, R.string.not_a_valid_number, Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            });
        }

        if (iconPreference != null) {
            iconPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                updateIcon((String) newValue);
                return true;
            });
        }
    }

    private void updateIcon(String choice) {
        boolean isOriginal = "original_icon".equals(choice);
        // There always has to be one, or launchers can remove the app from the home screen.
        switchIcon(isOriginal ? "OriginalIcon" : "DefaultIcon", PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
        switchIcon(isOriginal ? "DefaultIcon" : "OriginalIcon", PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
    }

    private void switchIcon(String name, int state) {
        activity.getPackageManager().setComponentEnabledSetting(new ComponentName(activity, "eu.toldi.infinityforlemmy." + name),
                state, PackageManager.DONT_KILL_APP);
    }

}