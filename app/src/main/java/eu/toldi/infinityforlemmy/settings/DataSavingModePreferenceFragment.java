package eu.toldi.infinityforlemmy.settings;

import android.os.Bundle;

import androidx.preference.ListPreference;
import androidx.preference.SwitchPreference;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public class DataSavingModePreferenceFragment extends CustomFontPreferenceFragmentCompat {

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.data_saving_mode_preferences, rootKey);

        ListPreference mode = findPreference(SharedPreferencesUtils.DATA_SAVING_MODE);
        showDetails(mode.getValue());
        mode.setOnPreferenceChangeListener((preference, value) -> {
            showDetails((String) value);
            return true;
        });

        SwitchPreference noPreviews = findPreference(SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW);
        SwitchPreference noVideoPreviews = findPreference(SharedPreferencesUtils.ONLY_DISABLE_PREVIEW_IN_VIDEO_AND_GIF_POSTS);
        switchOffTogether(noPreviews, noVideoPreviews);
        switchOffTogether(noVideoPreviews, noPreviews);
    }

    /** What the mode does only matters while it is used. */
    private void showDetails(String mode) {
        for (String key : new String[]{SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW,
                SharedPreferencesUtils.ONLY_DISABLE_PREVIEW_IN_VIDEO_AND_GIF_POSTS,
                SharedPreferencesUtils.REDDIT_VIDEO_DEFAULT_RESOLUTION}) {
            findPreference(key).setVisible(!SharedPreferencesUtils.DATA_SAVING_MODE_OFF.equals(mode));
        }
    }

    /** Switching on the first one switches off the other: they contradict each other. */
    private static void switchOffTogether(SwitchPreference switched, SwitchPreference other) {
        switched.setOnPreferenceChangeListener((preference, isOn) -> {
            if ((Boolean) isOn) {
                other.setChecked(false);
            }
            return true;
        });
    }
}
