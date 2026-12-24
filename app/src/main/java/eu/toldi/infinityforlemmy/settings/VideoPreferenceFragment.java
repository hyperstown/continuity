package eu.toldi.infinityforlemmy.settings;

import android.os.Bundle;

import androidx.annotation.StringRes;
import androidx.preference.SeekBarPreference;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.videoautoplay.VideoMuteState;

public class VideoPreferenceFragment extends CustomFontPreferenceFragmentCompat {

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.video_preferences, rootKey);

        findPreference(SharedPreferencesUtils.REMEMBER_MUTING_OPTION_IN_POST_FEED).setOnPreferenceChangeListener((preference, remember) -> {
            if (!(Boolean) remember) {
                VideoMuteState.clear();
            }
            return true;
        });
        showValueInSummary(SharedPreferencesUtils.START_AUTOPLAY_VISIBLE_AREA_OFFSET_PORTRAIT,
                R.string.settings_start_autoplay_visible_area_offset_portrait_summary);
        showValueInSummary(SharedPreferencesUtils.START_AUTOPLAY_VISIBLE_AREA_OFFSET_LANDSCAPE,
                R.string.settings_start_autoplay_visible_area_offset_landscape_summary);
    }

    private void showValueInSummary(String key, @StringRes int summary) {
        SeekBarPreference bar = findPreference(key);
        bar.setSummary(getString(summary, bar.getValue()));
        bar.setOnPreferenceChangeListener((preference, value) -> {
            preference.setSummary(getString(summary, (Integer) value));
            return true;
        });
    }
}
