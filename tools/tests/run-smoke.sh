#!/usr/bin/env bash
# Boots a disposable test device (Android 15 by default), installs an APK and runs the screen smoke test.
# Run it through tools/vm-job.sh with ANDROID_AVD_HOME pointing at the Continuity test devices.
# AVD, APK and APP_ID choose the device, the package file and its application id (the debug build by default).
set -uo pipefail
adb="$ANDROID_HOME/platform-tools/adb -s emulator-5554"
"$ANDROID_HOME/emulator/emulator" -avd "${AVD:-Continuity_ATD35}" -port 5554 -no-window -no-audio -no-boot-anim \
    -gpu swiftshader_indirect -no-snapshot > "${EMULATOR_LOG:-/dev/null}" 2>&1 &
emulator=$!
trap '$adb emu kill >/dev/null 2>&1; wait $emulator' EXIT
$adb wait-for-device
until [[ $($adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]; do sleep 3; done
$adb root >/dev/null; sleep 3; $adb wait-for-device
apk=${APK:-app/build/outputs/apk/debug/app-debug.apk}
app=${APP_ID:-io.github.hyperstown.continuity.debug}
# A copy signed with another key cannot be updated in place; the test devices are disposable.
$adb install -r "$apk" || { $adb uninstall "$app"; $adb install "$apk"; } || exit 1
# Start from a signed-out app without wiping the device, which the VM memory guard does not tolerate.
$adb shell pm clear "$app" >/dev/null
python3 tools/tests/smoke-lemmy-screens.py --serial emulator-5554 --app "$app" "$@"
