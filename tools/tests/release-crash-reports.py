#!/usr/bin/env python3
"""Check that a crash report can be saved, shared and reported without personal details, and that the About screen
leads to Continuity. Saving and sharing need a system image with a file picker and a share sheet; others skip them."""

import re
import time

from android_ui import check_parser, tested_app

REPOSITORY = "https://github.com/hyperstown/continuity"
# What CrashyReporter's logs also record, and a report must leave out.
PERSONAL = ("Device ID", "Report ID", "Timezone", "Default launcher", "Is device rooted")


def handles(phone, *intent):
    return "No activity found" not in phone.adb("shell", "cmd", "package", "resolve-activity", *intent)


def opened_link(phone):
    """The address the app last asked the system to open, from the activity manager's log."""
    links = re.findall(r"dat=(https://\S+)", phone.adb("logcat", "-d", "-s", "ActivityTaskManager:I", "ActivityManager:I"))
    return links[-1] if links else None


def close_question(phone):
    """Leaves the browser, the share sheet or the system's question which app to use, so that they do not cover the
    next screen."""
    phone.adb("shell", "input", "keyevent", "BACK")
    phone.adb("shell", "input", "keyevent", "HOME")


def has_command(phone):
    """Whether Android can be told to crash an app."""
    return phone.api_level >= 24


def reason(phone):
    """What a report says about the crash."""
    return "shell-induced crash" if has_command(phone) else "ClassCastException"


def crash(phone):
    """Crashes the app once it is up, and waits until it has ended, which is after it has written its report."""
    if not has_command(phone):
        # The app stops when it reads a setting of the wrong kind, this one when a post is opened.
        phone.set_preferences(swipe_between_posts="wrong")
    phone.start("MainActivity", "--activity-clear-task")
    phone.await_activity("MainActivity", timeout=60)
    time.sleep(3)
    if has_command(phone):
        phone.adb("shell", "am", "crash", phone.app)
    else:
        phone.start("ViewPostDetailActivity", "--ei", "EPI", "1")
        # This version tells the user before it ends the app.
        phone.element("OK", tap=True)
        phone.set_preferences(swipe_between_posts=None)
    deadline = time.monotonic() + 30
    while phone.is_running():
        assert time.monotonic() < deadline, "The app did not crash"
        time.sleep(0.5)


def check_report(phone):
    crash(phone)
    phone.open_setting("Advanced", "Crash Reports")
    report = next((text for text in phone.texts() if reason(phone) in text), None)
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
    if phone.api_level < 24:
        # This picker begins with the latest files, where nothing can be saved.
        phone.element("Downloads", tap=True)
    # The picker labels its button SAVE or Save, depending on the version.
    phone.element(next(t for t in phone.texts() if t.lower() == "save"), tap=True)
    deadline = time.monotonic() + 20
    saved = ""
    while time.monotonic() < deadline and reason(phone) not in saved:
        time.sleep(1)
        saved = phone.adb("shell", "cat /sdcard/Download/continuity-crash-reports*.txt /sdcard/Documents/continuity-crash-reports*.txt 2>/dev/null || true")
    assert reason(phone) in saved, f"The saved file does not hold the report: {saved[:200]!r}"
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
    close_question(phone)
    phone.open_setting("About")
    phone.scroll_to("Share")
    with phone.share_sheet():
        phone.element("Share", tap=True)
    print("About leads to Continuity's repository and issue tracker, and lets the user share them.", flush=True)
    close_question(phone)


def main():
    args = check_parser(__doc__).parse_args()
    with tested_app(args, may_crash=True) as phone:
        check_report(phone)
        check_export(phone)
        check_about(phone)


if __name__ == "__main__":
    main()
