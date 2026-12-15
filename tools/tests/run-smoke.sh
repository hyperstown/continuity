#!/usr/bin/env bash
# Boots the disposable Android 15 test device, installs the debug APK and runs the screen smoke test.
# Run it through tools/vm-job.sh with ANDROID_AVD_HOME pointing at the Continuity test devices.
set -uo pipefail
adb="$ANDROID_HOME/platform-tools/adb -s emulator-5554"
"$ANDROID_HOME/emulator/emulator" -avd "${AVD:-Continuity_ATD35}" -port 5554 -no-window -no-audio -no-boot-anim \
    -gpu swiftshader_indirect -no-snapshot > "${EMULATOR_LOG:-/dev/null}" 2>&1 &
emulator=$!
trap '$adb emu kill >/dev/null 2>&1; wait $emulator' EXIT
$adb wait-for-device
until [[ $($adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]; do sleep 3; done
$adb root >/dev/null; sleep 3; $adb wait-for-device
$adb install -r app/build/outputs/apk/debug/app-debug.apk
# Start from a signed-out app without wiping the device, which the VM memory guard does not tolerate.
$adb shell pm clear io.github.hyperstown.continuity.debug >/dev/null
python3 tools/tests/smoke-lemmy-screens.py --serial emulator-5554 --app io.github.hyperstown.continuity.debug "$@"
