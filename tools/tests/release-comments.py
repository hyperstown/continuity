#!/usr/bin/env python3
"""Check parent navigation and nested replies against a disposable Lemmy instance."""

import argparse
import json
import re
from urllib.parse import parse_qs, urlsplit
from xml.etree import ElementTree

from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture

GUEST_PORT = 19130
ROOT, PARENT, LEAF = 740, 741, 742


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
        parent = self.comment([ROOT, PARENT], "Immediate parent", 1)
        leaf = self.comment([ROOT, PARENT, LEAF], "Nested reply")
        if query.get("disliked_only") == ["true"]:
            rows = [leaf]
        elif query.get("parent_id") == [str(PARENT)]:
            self.server.events.append(("thread", PARENT))
            rows = [parent, leaf]
        elif query.get("post_id") == ["22"]:
            rows = [root, parent, leaf]
        else:
            rows = []
        self.send_json(200, {"comments": rows if query.get("page", ["1"]) == ["1"] else []})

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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable rooted emulator with English locale")
    phone = Emulator(parser.parse_args().serial)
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
        print("In-thread parent navigation and nested reply passed.", flush=True)


if __name__ == "__main__":
    main()
