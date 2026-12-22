#!/usr/bin/env python3
"""Check parent navigation and nested replies against a disposable Lemmy instance."""

import argparse
import json
import re
import subprocess
import time
from urllib.parse import parse_qs, urlsplit
from xml.etree import ElementTree

import android_ui
from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture

GUEST_PORT = 19130
ROOT, PARENT, LEAF, LATER = 740, 741, 742, 743


class ThreadHandler(Handler):
    def comment(self, path, body, children=0):
        comment = self.server.vote_view("comment", "Downvoted")
        ident = path[-1]
        comment["comment"].update(id=ident, path="0." + ".".join(map(str, path)),
                                  content=body, ap_id=f"{self.server.origin}/comment/{ident}")
        comment["counts"]["child_count"] = children
        return comment

    def do_GET(self):
        uri = urlsplit(self.path)
        query = parse_qs(uri.query)
        if uri.path != "/api/v3/comment/list":
            return super().do_GET()
        root = self.comment([ROOT], "Root of discussion", 2)
        parent = self.comment([ROOT, PARENT], "Immediate parent", 2)
        leaf = self.comment([ROOT, PARENT, LEAF], "Nested reply")
        later = self.comment([ROOT, PARENT, LATER], "Reply on the second page")
        page = query.get("page", ["1"])[0]
        self.server.events.append(("list", {key: values[0] for key, values in query.items()}))
        if query.get("disliked_only") == ["true"]:
            rows = [leaf] if page == "1" else []
        elif query.get("parent_id") == [str(PARENT)]:
            # A second page inside a single comment thread used to break the list's item positions.
            if page == "1":
                self.server.events.append(("thread", PARENT))
            rows = {"1": [parent, leaf], "2": [later]}.get(page, [])
        elif query.get("post_id") == ["22"]:
            self.server.events.append(("all", page))
            rows = [root, parent, leaf] if page == "1" else []
        else:
            rows = []
        self.send_json(200, {"comments": rows})

    def do_POST(self):
        if self.path == "/api/v3/comment/like":
            form = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            if self.account() != self.server.owner:
                return self.send_json(403, {})
            self.server.events.append(("like", form.get("comment_id"), form.get("score")))
            return self.send_json(200, {"comment_view": self.comment([ROOT], "Root of discussion", 2)})
        if self.path != "/api/v3/comment":
            return super().do_POST()
        form = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if self.account() != self.server.owner or form.get("post_id") != 22 or form.get("parent_id") != PARENT:
            return self.send_json(422, {})
        body = form["content"]
        self.server.events.append(("reply", PARENT, body))
        self.send_json(200, {"comment_view": self.comment([ROOT, PARENT, 750], body)})


def tap_comment_action(phone, body, action):
    # Both the main list and thread detail reuse item_comment. Only tap this comment's button.
    for attempt in range(12):
        path = "/sdcard/continuity-thread-ui.xml"
        phone.adb("shell", "uiautomator", "dump", path)
        xml = ElementTree.fromstring(phone.adb("exec-out", "cat", path))
        for row in xml.iter("node"):
            if row.get("resource-id") != APP + ":id/linear_layout_item_comment":
                continue
            if not any(n.get("text") == body for n in row.iter("node")):
                continue
            for button in row.iter("node"):
                if button.get("resource-id") == APP + ":id/" + action:
                    left, top, right, bottom = map(int, re.findall(r"\d+", button.get("bounds")))
                    if right > left and bottom > top:
                        phone.adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                        return
        size = phone.adb("shell", "wm", "size")
        width, height = map(int, re.findall(r"(\d+)x(\d+)", size)[-1])
        phone.adb("shell", "input", "swipe", str(width // 2), str(height * 3 // 4),
                  str(width // 2), str(height // 2), "450")
    raise AssertionError(f"Could not tap {action} on {body}")


def visible_texts(phone):
    path = "/sdcard/continuity-thread-ui.xml"
    phone.adb("shell", "uiautomator", "dump", path)
    return [node.get("text") for node in ElementTree.fromstring(phone.adb("exec-out", "cat", path)).iter("node")]


def tap_after_scrolling(phone, label):
    # Long bottom sheets can hide their last options below the screen edge on small devices.
    for attempt in range(4):
        try:
            return phone.element(label, tap=True, timeout=6)
        except AssertionError:
            width, height = map(int, re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1])
            phone.adb("shell", "input", "swipe", str(width // 2), str(height * 4 // 5),
                      str(width // 2), str(height // 3), "450")
    return phone.element(label, tap=True, timeout=6)


def set_preferences(phone, **values):
    """Writes switches into the app's default preferences while the app is stopped."""
    # Signing in saves the account in the background, so let it finish before stopping the app.
    time.sleep(5)
    phone.adb("shell", "am", "force-stop", APP)
    prefs = f"/data/data/{APP}/shared_prefs/{APP}_preferences.xml"
    exists = subprocess.run(phone.command + ["shell", f"test -e {prefs}"]).returncode == 0
    if exists:
        current = subprocess.run(phone.command + ["shell", f"cat {prefs}"], capture_output=True, text=True).stdout
    else:
        # A freshly signed-in app may not have written its default preferences yet.
        current = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n</map>\n"
    if "</map>" not in current:
        # Never replace preferences that could not be read: that would also drop the instance and account settings.
        raise AssertionError(f"Could not read {prefs}: {current[:200]!r}")
    for key, value in values.items():
        current = re.sub(rf'\s*<boolean name="{key}" value="\w+" />', "", current)
        current = current.replace("</map>", f'    <boolean name="{key}" value="{str(value).lower()}" />\n</map>')
    subprocess.run(phone.command + ["shell", f"cat > {prefs}"], input=current, text=True, check=True)
    owner = phone.adb("shell", "stat", "-c", "%u:%g", f"/data/data/{APP}").strip()
    phone.adb("shell", "chown", owner, prefs)
    phone.adb("shell", "restorecon", prefs)


def text_bounds(phone, text):
    path = "/sdcard/continuity-thread-ui.xml"
    phone.adb("shell", "uiautomator", "dump", path)
    for node in ElementTree.fromstring(phone.adb("exec-out", "cat", path)).iter("node"):
        if node.get("text") == text:
            return tuple(map(int, re.findall(r"\d+", node.get("bounds"))))
    raise AssertionError(f"{text} is not on screen")


def swipe_right(phone, text, start=0.1, end=0.9):
    """Drags from one share of the screen's width to another, across the row that shows text."""
    _, top, _, bottom = text_bounds(phone, text)
    width = int(re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1][0])
    y = str((top + bottom) // 2)
    phone.adb("shell", "input", "swipe", str(int(width * start)), y, str(int(width * end)), y, "600")


def expect_vote(phone, fixture, expected, message):
    """Waits for the votes sent since the last check and compares them with the one expected."""
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline and not any(event[0] == "like" for event in fixture.events):
        time.sleep(0.5)
    time.sleep(2)
    sent = [event for event in fixture.events if event[0] == "like"]
    fixture.events[:] = [event for event in fixture.events if event[0] != "like"]
    if sent != [expected]:
        raise AssertionError(f"{message}: expected {expected}, sent {sent}")


def open_thread(phone):
    phone.start("ViewPostDetailActivity", "--ei", "EPI", "22")
    phone.element("Root of discussion", timeout=40)
    time.sleep(2)


def check_swipe_actions(phone, fixture):
    """A comment swiped past the threshold votes once when released and slides back; a short drag does nothing.

    Swiping right downvotes by default. The fixture's comments start out downvoted, so the first swipe removes the
    vote and the next one downvotes again.
    """
    # Opening the thread first also checks that a screen started without the home screen uses the account's instance.
    set_preferences(phone, enable_swipe_action=True)
    open_thread(phone)
    before = text_bounds(phone, "Root of discussion")

    # The touch slop in comments is five times the system's, and the threshold is 30 % of the width.
    swipe_right(phone, "Root of discussion", end=0.26)
    time.sleep(2)
    if any(event[0] == "like" for event in fixture.events):
        raise AssertionError("A short drag on a comment must not vote")
    swipe_right(phone, "Root of discussion")
    expect_vote(phone, fixture, ("like", ROOT, 0), "A full swipe right on a downvoted comment must remove the vote once")
    after = text_bounds(phone, "Root of discussion")
    if after != before:
        raise AssertionError(f"The swiped comment did not slide back: it is at {after}, was at {before}")
    print("Swipe actions: a short drag does nothing, a full swipe votes once and the comment slides back.", flush=True)

    # Without animations the comment is back in place at once, which must not turn the swipe around.
    phone.adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
    time.sleep(2)
    try:
        swipe_right(phone, "Root of discussion")
        expect_vote(phone, fixture, ("like", ROOT, -1), "With animations off, a swipe right must still downvote")
    finally:
        phone.adb("shell", "settings", "put", "global", "animator_duration_scale", "1")
    print("Swipe actions keep their direction with animations turned off.", flush=True)

    # Swiping between posts turns the thread into a pager, which must leave swipes on comments to the comments.
    set_preferences(phone, enable_swipe_action=True, swipe_between_posts=True)
    open_thread(phone)
    swipe_right(phone, "Root of discussion")
    expect_vote(phone, fixture, ("like", ROOT, 0), "With swiping between posts on, a swipe on a comment must vote")
    print("Swipe actions work together with swiping between posts.", flush=True)
    set_preferences(phone, enable_swipe_action=True, swipe_between_posts=False)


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
    phone.adb("shell", "am", "force-stop", APP)
    with serve_fixture(phone, InboxFixture(GUEST_PORT, ThreadHandler), GUEST_PORT) as fixture:
        phone.sign_in("tester", fixture.origin)
        check_swipe_actions(phone, fixture)
        phone.start("AccountSavedThingActivity", "--ei", "vote_filter", "-1")
        phone.element("Comments", tap=True)
        phone.element("Nested reply")
        # The comment list sits in a pager here, which would answer a swipe right by going back to the posts.
        time.sleep(2)
        swipe_right(phone, "Nested reply")
        expect_vote(phone, fixture, ("like", LEAF, 0), "A swipe on a listed comment must vote instead of changing tabs")
        phone.element("Nested reply")
        print("Swipe actions work in comment lists next to other tabs.", flush=True)
        phone.element("more_button_item_post_comment", tap=True)
        phone.element("Jump to parent comment", tap=True)
        phone.await_activity("ViewPostDetailActivity")
        phone.element("Immediate parent")
        if ("thread", PARENT) not in fixture.events:
            raise AssertionError("Opening the parent from vote history must request the immediate parent's ID")
        print("Parent opened from vote history.", flush=True)

        requested = fixture.events.count(("thread", PARENT))
        tap_comment_action(phone, "Nested reply", "more_button_item_post_comment")
        phone.element("Jump to parent comment", tap=True)
        phone.element("Immediate parent")
        if fixture.events.count(("thread", PARENT)) != requested:
            raise AssertionError("Jumping to a parent already in the thread unexpectedly reopened it")

        tap_comment_action(phone, "Immediate parent", "reply_button_item_post_comment")
        phone.enter("comment_comment_edit_text", "ReplyFromContinuity")
        phone.element("action_send_comment_activity", tap=True)
        phone.await_activity("CommentActivity", active=False)
        phone.element("ReplyFromContinuity")
        if ("reply", PARENT, "ReplyFromContinuity") not in fixture.events:
            raise AssertionError("The nested reply did not reach the selected parent")
        shown = visible_texts(phone).count("Nested reply")
        if shown != 1:
            raise AssertionError(f"Replying in a thread must not show its existing replies again, saw Nested reply {shown} times")
        print("In-thread parent navigation and nested reply passed.", flush=True)

        try:
            phone.element("Reply on the second page")
        except AssertionError:
            print("Comment requests:", [event[1] for event in fixture.events if event[0] == "list"], flush=True)
            raise
        print("The thread's second page of comments loaded.", flush=True)
        fixture.events[:] = [event for event in fixture.events if event[0] != "all"]
        phone.element("Click here to browse all comments", tap=True)
        phone.element("View all comments", tap=True)
        phone.element("Root of discussion")
        pages = [event[1] for event in fixture.events if event[0] == "all"]
        if pages[:1] != ["1"]:
            raise AssertionError(f"Browsing all comments from a thread must start at the first page, requested {pages}")
        print("Browsing all comments from a thread starts at the first page.", flush=True)

        tap_comment_action(phone, "Root of discussion", "more_button_item_post_comment")
        tap_after_scrolling(phone, "Add author to a comment filter")
        phone.element("fab_comment_filter_preference_activity", tap=True)
        phone.element(f"robin@127.0.0.1:{GUEST_PORT}")
        print("Adding a comment's author to a comment filter fills in Exclude users.", flush=True)


if __name__ == "__main__":
    main()
