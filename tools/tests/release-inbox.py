#!/usr/bin/env python3
"""Exercise the installed Continuity release on a disposable Android emulator."""

import argparse
from contextlib import ExitStack
from pathlib import Path
import os
import re
import shutil
import subprocess
import threading
import time
from xml.etree import ElementTree

from inbox_fixture import InboxFixture

APP = "io.github.hyperstown.continuity"
ACTIVITIES = APP + "/eu.toldi.infinityforlemmy.activities."
GUEST_PORT = 19126


class Emulator:
    def __init__(self, serial):
        sdk = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk"))
        self.command = [shutil.which("adb") or str(sdk / "platform-tools/adb"), "-s", serial]

    def adb(self, *args):
        return subprocess.check_output(self.command + list(args), timeout=40, text=True)

    def start(self, activity, *extras):
        print(f"Opening {activity}", flush=True)
        result = self.adb("shell", "am", "start", "-n", ACTIVITIES + activity, *extras)
        if "Exception" in result or "Error:" in result:
            raise RuntimeError(result)

    def element(self, name, tap=False):
        deadline = time.monotonic() + 40
        labels = []
        while time.monotonic() < deadline:
            path = "/sdcard/continuity-inbox-ui.xml"
            result = self.adb("shell", "uiautomator", "dump", path)
            if "dumped to:" not in result.lower():
                time.sleep(0.5)
                continue
            xml = self.adb("exec-out", "cat", path)
            try:
                nodes = ElementTree.fromstring(xml).iter("node")
            except ElementTree.ParseError:
                time.sleep(0.5)
                continue
            labels = []
            for node in nodes:
                resource = node.get("resource-id", "")
                label = node.get("text", "")
                labels.append(label or resource)
                if name not in (resource, resource.removeprefix(APP + ":id/"), label, node.get("content-desc")):
                    continue
                if tap:
                    if node.get("enabled") != "true":
                        continue
                    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                    self.adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                return
            time.sleep(0.5)
        raise AssertionError(f"Missing UI element {name}. Visible elements: {[label for label in labels if label]}")

    def enter(self, field, text):
        self.element(field, tap=True)
        self.adb("shell", "input", "text", text)
        if "mInputShown=true" in self.adb("shell", "dumpsys", "input_method"):
            self.adb("shell", "input", "keyevent", "4")

    def sign_in(self, name, origin):
        self.start("LoginActivity", "--es", "INPUT_INSTANCE", origin, "--es", "INPUT_USERNAME", name)
        self.enter("user_password_input", "fixture")
        self.element("user_login_button", tap=True)
        deadline = time.monotonic() + 30
        while time.monotonic() < deadline:
            activity = self.adb("shell", "dumpsys", "activity", "activities")
            resumed = [s for s in activity.splitlines() if
                       "mResumedActivity:" in s or "topResumedActivity=" in s]
            if resumed and all("LoginActivity" not in s for s in resumed):
                return
            time.sleep(0.5)
        raise AssertionError(f"Sign-in for {name} did not finish")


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
    phone.element("Hide Post", tap=True)
    phone.element("snackbar_action", tap=True)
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
    if phone.adb("shell", "getprop", "ro.kernel.qemu").strip() != "1" or phone.adb("shell", "id", "-u").strip() != "0":
        parser.error("Use a disposable emulator with adb root so internal activities can be opened.")
    guest = f"tcp:{GUEST_PORT}"
    if any(line.split()[1:2] == [guest] for line in phone.adb("reverse", "--list").splitlines()):
        parser.error(f"The emulator already uses {guest}")
    with ExitStack() as cleanup:
        fixture = InboxFixture(GUEST_PORT)
        cleanup.callback(fixture.server_close)
        serving = threading.Thread(target=fixture.serve_forever)
        serving.start()
        cleanup.callback(serving.join)
        cleanup.callback(fixture.shutdown)
        phone.adb("reverse", guest, f"tcp:{fixture.server_port}")
        cleanup.callback(phone.adb, "reverse", "--remove", guest)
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
