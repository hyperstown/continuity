#!/usr/bin/env bash
# Boots a disposable test device (Android 15 by default), installs an APK and runs the screen smoke test.
# Run it through tools/vm-job.sh with ANDROID_AVD_HOME pointing at the Continuity test devices.
# AVD, APK and APP_ID choose the device, the package file and its application id (the debug build by default).
# EMULATOR_MEMORY sets the guest RAM in MiB (1280 by default). Full system images need about 2048 and the
# emulator job profile: CONTINUITY_JOB_PROFILE=emulator tools/vm-job.sh env EMULATOR_MEMORY=2048 ...
set -uo pipefail
adb="$ANDROID_HOME/platform-tools/adb -s emulator-5554"
# Transparent huge pages make QEMU wait for memory compaction on this VM, which stalls the desktop and
# trips the job guard. PR_SET_THP_DISABLE (41) turns them off for the emulator and its children only.
python3 -c 'import ctypes, os, sys; ctypes.CDLL(None).prctl(41, 1, 0, 0, 0); os.execv(sys.argv[1], sys.argv[1:])' \
    "$ANDROID_HOME/emulator/emulator" -avd "${AVD:-Continuity_ATD35}" -port 5554 -no-window -no-audio -no-boot-anim \
    -gpu swiftshader_indirect -no-snapshot -memory "${EMULATOR_MEMORY:-1280}" > "${EMULATOR_LOG:-/dev/null}" 2>&1 &
emulator=$!
trap '$adb emu kill >/dev/null 2>&1; wait $emulator' EXIT
$adb wait-for-device
until [[ $($adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]; do sleep 3; done
$adb root >/dev/null; sleep 3; $adb wait-for-device
# boot_completed can come before the package service answers, and an install then fails.
until $adb shell pm path android 2>/dev/null | grep -q package:; do sleep 3; done
# Keep the display on so screenshots show the app rather than a sleeping, black screen.
$adb shell svc power stayon true; $adb shell input keyevent KEYCODE_WAKEUP; $adb shell wm dismiss-keyguard
# WM_SIZE and WM_DENSITY turn the device into another phone or a tablet, for example 1080x2400 at 420.
if [[ -n ${WM_SIZE:-} ]]; then $adb shell wm size "$WM_SIZE"; fi
if [[ -n ${WM_DENSITY:-} ]]; then $adb shell wm density "$WM_DENSITY"; fi
# Let the system UI settle after the boot and any display change before the app starts.
sleep 20
apk=${APK:-app/build/outputs/apk/debug/app-debug.apk}
app=${APP_ID:-io.github.hyperstown.continuity.debug}
# A copy signed with another key cannot be updated in place; the test devices are disposable. Android 6
# reports a failed install on standard output with a successful exit status, so check the text.
installed=$($adb install -r "$apk" 2>&1); echo "$installed"
if [[ $installed != *Success* ]]; then
    $adb uninstall "$app"
    installed=$($adb install "$apk" 2>&1); echo "$installed"
    [[ $installed == *Success* ]] || exit 1
fi
# Start from a signed-out app without wiping the device, which the VM memory guard does not tolerate.
$adb shell pm clear "$app" >/dev/null
# TEST picks another device test that takes --serial and --app, for example tools/tests/release-comments.py.
PYTHONDONTWRITEBYTECODE=1 python3 "${TEST:-tools/tests/smoke-lemmy-screens.py}" --serial emulator-5554 --app "$app" "$@"
