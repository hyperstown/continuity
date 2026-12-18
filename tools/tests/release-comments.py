#!/usr/bin/env python3
"""Check parent navigation and nested replies against a disposable Lemmy instance."""

import argparse
import json
import re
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
        phone.start("AccountSavedThingActivity", "--ei", "vote_filter", "-1")
        phone.element("Comments", tap=True)
        phone.element("Nested reply")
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
