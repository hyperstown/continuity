#!/usr/bin/env python3
"""Exercise the installed Continuity release on a disposable Android emulator."""

import argparse
import re
import time

from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import InboxFixture

GUEST_PORT = 19126


def check_inbox(phone, fixture):
    phone.start("MainActivity")
    phone.element("toolbar")
    phone.sign_in("tester", fixture.origin)
    phone.start("InboxActivity", "--ei", "inbox_tab", "2")
    phone.element("bob@remote.test", tap=True)
    phone.element("Incoming fixture")
    phone.element("Outgoing fixture")
    phone.enter("edit_text_view_private_messages_activity", "FixtureReply")
    phone.element("send_image_view_view_private_messages_activity", tap=True)
    phone.element("FixtureReply")

    phone.sign_in("second", fixture.origin)
    phone.start("InboxActivity", "--ei", "inbox_tab", "2")
    phone.element("Second account only")
    fixture.delay_site = True
    event_count = len(fixture.events)
    phone.start("InboxActivity", "--ei", "inbox_tab", "2", "--es", "ENAN", f"tester@127.0.0.1:{GUEST_PORT}")
    phone.element("FixtureReply")
    if ("inbox", "tester") not in fixture.events[event_count:]:
        raise AssertionError("The notification intent did not fetch the receiving account's inbox")

    phone.element("bob@remote.test", tap=True)
    phone.element("Incoming fixture", tap=True)
    phone.element("report_received_message", tap=True)
    phone.enter("report_reason", "FixtureReason")
    phone.element("also_block", tap=True)
    phone.element("android:id/button1", tap=True)
    deadline = time.monotonic() + 15
    while ("block", 7) not in fixture.events and time.monotonic() < deadline:
        time.sleep(0.1)
    expected = [("read", 1), ("reply", 7), ("report", 1), ("block", 7)]
    if [event for event in fixture.events if event[0] not in ("inbox", "poll")] != expected:
        raise AssertionError(f"Unexpected inbox actions: {fixture.events}")

    # The block callback finishes the conversation after the server acknowledges it.
    phone.await_activity("InboxActivity")

    for vote, direction in ((1, "Upvoted"), (-1, "Downvoted")):
        phone.start("AccountSavedThingActivity", "--ei", "vote_filter", str(vote))
        phone.element(f"{direction} fixture post")
        phone.element("Comments", tap=True)
        phone.element(f"{direction} fixture comment")
        for kind in ("post", "comment"):
            if ("votes", kind, direction) not in fixture.events:
                raise AssertionError(f"Missing authenticated {direction} {kind} request")


def check_post_undo(phone, fixture):
    phone.element("Posts", tap=True)
    phone.element("Downvoted fixture post", tap=True)
    phone.element("More options", tap=True)
    # UI Automator can take longer than a snackbar's default lifetime on a slow AVD.
    # Android 10+ supplies Material's timeout through the system accessibility preference.
    key = "accessibility_interactive_ui_timeout_ms"
    extended = int(phone.adb("shell", "getprop", "ro.build.version.sdk").strip()) >= 29
    if extended:
        previous = phone.adb("shell", "settings", "get", "secure", key).strip()
        phone.adb("shell", "settings", "put", "secure", key, "30000")
    try:
        phone.element("Hide Post", tap=True)
        phone.element("snackbar_action", tap=True)
        deadline = time.monotonic() + 10
        while fixture.hidden and time.monotonic() < deadline:
            time.sleep(0.1)
    finally:
        if extended:
            if previous == "null":
                phone.adb("shell", "settings", "delete", "secure", key)
            else:
                phone.adb("shell", "settings", "put", "secure", key, previous)
    phone.element("More options", tap=True)
    phone.element("Hide Post")
    visibility = [event for event in fixture.events if event[0] == "hide"]
    if visibility != [("hide", 22, True), ("hide", 22, False)] or fixture.hidden:
        raise AssertionError(f"Unexpected hide/undo requests: {visibility}")


def check_system_notification(phone, fixture):
    # A fresh app profile schedules its first periodic poll when MainActivity starts.
    for row in fixture.messages:
        if row["recipient"] == fixture.second:
            row["private_message"]["read"] = True
    phone.sign_in("tester", fixture.origin)
    phone.sign_in("second", fixture.origin)
    phone.start("MainActivity")
    phone.element("toolbar")
    owner = f"tester@127.0.0.1:{GUEST_PORT}"
    deadline = time.monotonic() + 120
    while time.monotonic() < deadline:
        posted = phone.adb("shell", "dumpsys", "notification")
        if any("NotificationRecord(" in line and APP in line and f"tag={owner}" in line
               for line in posted.splitlines()):
            break
        time.sleep(2)
    else:
        raise AssertionError(f"No system notification for {owner}. Fixture requests: {fixture.events}")
    if ("poll", "tester") not in fixture.events:
        raise AssertionError("The notification was not generated from the fixture's unread messages")

    phone.adb("shell", "input", "keyevent", "3")
    size = phone.adb("shell", "wm", "size")
    width, height = map(int, re.findall(r"(\d+)x(\d+)", size)[-1])
    phone.adb("shell", "input", "swipe", str(width // 2), "0", str(width // 2), str(height * 4 // 5), "480")
    fixture.delay_site = True
    event_count = len(fixture.events)
    phone.element(owner, tap=True)
    phone.element("Outgoing fixture")
    if ("inbox", "tester") not in fixture.events[event_count:]:
        raise AssertionError("Tapping the system notification did not load the receiving account")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="ADB serial of a disposable rooted emulator")
    parser.add_argument("--system-notification", action="store_true",
                        help="Test the notification shade on a fresh Android 6 app profile")
    parser.add_argument("--post-actions", action="store_true", help="Also test Hide and Undo on Continuity 0.1.4+")
    args = parser.parse_args()
    if args.system_notification and args.post_actions:
        parser.error("--post-actions runs after the inbox and vote-history test")
    phone = Emulator(args.serial)
    phone.check_disposable()
    with serve_fixture(phone, InboxFixture(GUEST_PORT), GUEST_PORT) as fixture:
        try:
            if args.system_notification:
                check_system_notification(phone, fixture)
            else:
                check_inbox(phone, fixture)
                if args.post_actions:
                    check_post_undo(phone, fixture)
        except AssertionError:
            print(f"Fixture requests: {fixture.events}", flush=True)
            raise
    print("System notification test passed." if args.system_notification else "Release inbox test passed.")


if __name__ == "__main__":
    main()
