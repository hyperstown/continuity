#!/usr/bin/env python3
"""Check that a crash report can be saved, shared and reported without personal details, and that the About screen
leads to Continuity. Saving and sharing need a system image with a file picker and a share sheet; others skip them."""

import argparse
import re
import time

import android_ui
from android_ui import APP, Emulator

REPOSITORY = "https://github.com/hyperstown/continuity"
# What CrashyReporter's logs also record, and a report must leave out.
PERSONAL = ("Device ID", "Report ID", "Timezone", "Default launcher", "Is device rooted")


def handles(phone, *intent):
    return "No activity found" not in phone.adb("shell", "cmd", "package", "resolve-activity", *intent)


def opened_link(phone):
    """The address the app last asked the system to open, from the activity manager's log."""
    links = re.findall(r"dat=(https://\S+)", phone.adb("logcat", "-d", "-s", "ActivityTaskManager:I"))
    return links[-1] if links else None


def close_question(phone):
    """Leaves the browser, the share sheet or the system's question which app to use, so that they do not cover the
    next screen."""
    phone.adb("shell", "input", "keyevent", "BACK")
    phone.adb("shell", "input", "keyevent", "HOME")


def crash(phone):
    """Crashes the app once it is up, and waits until it has ended, which is after it has written its report."""
    phone.adb("shell", "pm", "grant", APP, "android.permission.POST_NOTIFICATIONS")
    phone.start("MainActivity", "--activity-clear-task")
    phone.await_activity("MainActivity", timeout=60)
    time.sleep(3)
    phone.adb("shell", "am", "crash", APP)
    deadline = time.monotonic() + 30
    while phone.adb("shell", f"pidof {APP} || true").strip():
        assert time.monotonic() < deadline, "The app did not crash"
        time.sleep(0.5)


def check_report(phone):
    crash(phone)
    phone.open_setting("Advanced", "Crash Reports")
    report = next((text for text in phone.texts() if "shell-induced crash" in text), None)
    assert report, f"The crash is not listed: {phone.texts()}"
    assert re.search(r"^Continuity \S+.* on .+, Android \S+ \(API \d+\)$", report, re.M), f"No app or device in the report: {report[:300]}"
    leaked = [name for name in PERSONAL if name in report]
    assert not leaked, f"The report shows {leaked}"
    print("The report names the app, the device and the stack trace, and nothing personal.", flush=True)

    phone.adb("logcat", "-c")
    phone.element("More options", tap=True)
    phone.element("Report on GitHub", tap=True)
    time.sleep(3)
    link = opened_link(phone)
    assert link and link.startswith("https://github.com/"), f"Report on GitHub opened {link}"
    print("Report on GitHub opens GitHub.", flush=True)
    close_question(phone)


def check_export(phone):
    if not handles(phone, "-a", "android.intent.action.CREATE_DOCUMENT", "-c", "android.intent.category.OPENABLE", "-t", "text/plain"):
        print("Skipped saving and sharing: this system image has no file picker.", flush=True)
        return
    phone.open_setting("Advanced", "Crash Reports")
    phone.adb("shell", "rm", "-f", "/sdcard/Download/continuity-crash-reports*.txt")
    phone.element("Save to File", tap=True)
    phone.element("continuity-crash-reports.txt", timeout=30)
    # The picker labels its button SAVE or Save, depending on the version.
    phone.element(next(t for t in phone.texts() if t.lower() == "save"), tap=True)
    deadline = time.monotonic() + 20
    saved = ""
    while time.monotonic() < deadline and "shell-induced crash" not in saved:
        time.sleep(1)
        saved = phone.adb("shell", "cat /sdcard/Download/continuity-crash-reports*.txt /sdcard/Documents/continuity-crash-reports*.txt 2>/dev/null || true")
    assert "shell-induced crash" in saved, f"The saved file does not hold the report: {saved[:200]!r}"
    assert not any(name in saved for name in PERSONAL), "The saved file holds personal details"
    print("Save to File writes the reports.", flush=True)

    phone.element("Share", tap=True)
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        activities = phone.adb("shell", "dumpsys", "activity", "activities")
        if re.search(r"(?:mResumedActivity:|topResumedActivity=).*(?:ChooserActivity|ResolverActivity)", activities):
            break
        time.sleep(1)
    else:
        raise AssertionError("Share did not open the share sheet")
    print("Share opens the share sheet.", flush=True)
    close_question(phone)


def check_about(phone):
    phone.open_setting("About")
    seen = set(phone.texts())
    phone.scroll_to("Report a Problem")
    seen |= set(phone.texts())
    old = [text for text in seen if re.search(r"eternity|codeberg|bazsalanszky|mastodon", text, re.I)]
    assert not old, f"About still names {old}"
    phone.adb("logcat", "-c")
    phone.element("Report a Problem", tap=True)
    time.sleep(3)
    link = opened_link(phone)
    assert link and link.startswith("https://github.com/"), f"Report a Problem opened {link}"
    print("About leads to Continuity's repository and issue tracker.", flush=True)
    close_question(phone)


def main():
    global APP
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable rooted emulator with English locale")
    parser.add_argument("--app", default=APP, help="Application id, for example the .debug variant")
    args = parser.parse_args()
    APP = android_ui.APP = args.app
    android_ui.ACTIVITIES = args.app + "/eu.toldi.infinityforlemmy.activities."
    phone = Emulator(args.serial)
    phone.check_disposable()
    check_report(phone)
    check_export(phone)
    check_about(phone)


if __name__ == "__main__":
    main()
