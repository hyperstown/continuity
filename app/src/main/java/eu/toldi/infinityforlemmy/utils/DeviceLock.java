package eu.toldi.infinityforlemmy.utils;

import static androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG;
import static androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK;
import static androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL;

import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

/** Asks for what unlocks the device, such as a fingerprint or a PIN, before the app shows something. */
public final class DeviceLock {
    /** Android 9 and 10 only accept the PIN together with all sensors, not together with the safer ones alone. */
    private static final int ACCEPTED = DEVICE_CREDENTIAL
            | (Build.VERSION.SDK_INT == Build.VERSION_CODES.P || Build.VERSION.SDK_INT == Build.VERSION_CODES.Q
            ? BIOMETRIC_WEAK : BIOMETRIC_STRONG);

    private DeviceLock() {
    }

    /** Whether the device has a lock at all. */
    public static boolean isSet(@NonNull Context context) {
        return BiometricManager.from(context).canAuthenticate(ACCEPTED) == BiometricManager.BIOMETRIC_SUCCESS;
    }

    /** @param refused what to do if the user cancels; null for nothing */
    public static void ask(@NonNull FragmentActivity activity, @StringRes int title, @NonNull Runnable confirmed, @Nullable Runnable refused) {
        new BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                confirmed.run();
            }

            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence message) {
                if (refused != null) {
                    refused.run();
                }
            }
        }).authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle(activity.getString(title))
                .setAllowedAuthenticators(ACCEPTED)
                .build());
    }
}
