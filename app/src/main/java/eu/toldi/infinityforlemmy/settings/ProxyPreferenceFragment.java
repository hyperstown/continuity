package eu.toldi.infinityforlemmy.settings;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.preference.EditTextPreference;

import java.util.regex.Pattern;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat;
import eu.toldi.infinityforlemmy.utils.ProxySettings;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public class ProxyPreferenceFragment extends CustomFontPreferenceFragmentCompat {
    private static final Pattern HOST = Pattern.compile(
            "^(([a-zA-Z0-9]|[a-zA-Z0-9][a-zA-Z0-9-]*[a-zA-Z0-9])\\.)*([A-Za-z0-9]|[A-Za-z0-9][A-Za-z0-9-]*[A-Za-z0-9])$"
                    + "|^\\[?[0-9a-fA-F:.]+]?$");

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        getPreferenceManager().setSharedPreferencesName(SharedPreferencesUtils.PROXY_SHARED_PREFERENCES_FILE);
        setPreferencesFromResource(R.xml.proxy_preferences, rootKey);

        EditTextPreference host = findPreference(SharedPreferencesUtils.PROXY_HOSTNAME);
        if (host != null) {
            host.setOnPreferenceChangeListener((preference, newValue) -> {
                if (!HOST.matcher(((String) newValue).trim()).matches()) {
                    Toast.makeText(requireContext(), R.string.not_a_valid_ip_or_hostname, Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            });
        }

        EditTextPreference port = findPreference(SharedPreferencesUtils.PROXY_PORT);
        if (port != null) {
            port.setOnBindEditTextListener(editText ->
                    editText.setInputType(android.text.InputType.TYPE_CLASS_NUMBER));
            port.setOnPreferenceChangeListener((preference, newValue) -> {
                if (ProxySettings.parsePort((String) newValue) < 0) {
                    Toast.makeText(requireContext(), R.string.not_a_valid_port, Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            });
        }
    }
}
