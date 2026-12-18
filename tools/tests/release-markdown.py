#!/usr/bin/env python3
"""Check that Lemmy Markdown shows as it does on Lemmy: spoiler blocks, ^superscript^ and ~subscript~, HTML as typed,
feed previews that keep spoilers hidden, and a Markdown toolbar that writes Lemmy's syntax."""

import argparse
import re
import time
from urllib.parse import parse_qs, urlsplit
from xml.etree import ElementTree

import android_ui
from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture, message

GUEST_PORT = 19131
SCRIPTS = "Water is H~2~O and E = mc^2^."
LITERAL = "It takes ~5 minutes, maybe ~10. Code: https://git.sr.ht/~sircmpwn/hare~x"
HTML = "Run ssh <user>@host"
# The spoilers that the test opens come first in their text views, so their titles are on the first line.
POST_BODY = f"""::: spoiler Plot twist
The butler did it
:::

::: spoiler Two parts
First hidden

- Second hidden
:::

{SCRIPTS}

{LITERAL}

{HTML}

After the spoilers"""
COMMENT_BODY = "::: spoiler Comment spoiler\nHidden in comment\n\n- Hidden list item\n:::\nAfter the comment spoiler"
MESSAGE_BODY = "::: spoiler Message spoiler\nHidden in message\n:::"


class MarkdownFixture(InboxFixture):
    def __init__(self, guest_port):
        super().__init__(guest_port, MarkdownHandler)
        self.messages.insert(0, message(5, self.peer, self.owner, MESSAGE_BODY, read=True))

    def vote_view(self, kind, direction):
        view = super().vote_view(kind, direction)
        view["post"]["body"] = POST_BODY
        if kind == "comment":
            view["comment"]["content"] = COMMENT_BODY
        return view


class MarkdownHandler(Handler):
    def do_GET(self):
        uri = urlsplit(self.path)
        query = parse_qs(uri.query)
        if uri.path == "/api/v3/comment/list" and query.get("post_id") == ["22"]:
            rows = [self.server.vote_view("comment", "Downvoted")] if query.get("page", ["1"]) == ["1"] else []
            return self.send_json(200, {"comments": rows})
        return super().do_GET()


def nodes(phone):
    path = "/sdcard/continuity-markdown-ui.xml"
    phone.adb("shell", "uiautomator", "dump", path)
    return list(ElementTree.fromstring(phone.adb("exec-out", "cat", path)).iter("node"))


def texts(phone):
    return [node.get("text", "") for node in nodes(phone)]


def swipe(phone, up=True):
    width, height = map(int, re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1])
    low, high = str(height * 3 // 4), str(height // 3)
    phone.adb("shell", "input", "swipe", str(width // 2), low if up else high, str(width // 2), high if up else low, "450")
    time.sleep(1)


def find_text(phone, part, scrolls=4, wait=10):
    """The first node whose text contains part. Waits for it to load, then scrolls down to it."""
    deadline = time.monotonic() + wait
    for attempt in range(scrolls + 1):
        while True:
            for node in nodes(phone):
                if part in node.get("text", ""):
                    return node
            if attempt > 0 or time.monotonic() > deadline:
                break
            time.sleep(0.5)
        if attempt < scrolls:
            swipe(phone)
    raise AssertionError(f"No text contains {part!r}. Visible: {[t for t in texts(phone) if t]}")


def tap_title(phone, title, hidden):
    """Taps the first line of the text that starts with title until hidden appears or disappears. A line is about
    20 px on the test device, and these offsets stay within the first two lines, so they can't open another spoiler."""
    deadline = time.monotonic() + 10
    while True:
        node = next((n for n in nodes(phone) if n.get("text", "").startswith(title)), None)
        if node is not None or time.monotonic() > deadline:
            break
        time.sleep(0.5)
    require(node is not None, f"No text starts with {title!r}: {[t for t in texts(phone) if t]}")
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    shown = hidden in "\n".join(texts(phone))
    for offset in (6, 12, 20, 28):
        if top + offset >= bottom:
            break
        phone.adb("shell", "input", "tap", str(left + 30), str(top + offset))
        time.sleep(1.5)
        if (hidden in "\n".join(texts(phone))) != shown:
            return
    raise AssertionError(f"Tapping {title!r} did not {'close' if shown else 'open'} it: {[t for t in texts(phone) if t]}")


def tap_button(phone, name):
    # A view's click runs after the tap's events, so text typed straight away could arrive first.
    phone.element(name, tap=True)
    time.sleep(1)


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def hide_keyboard(phone):
    if "mInputShown=true" in phone.adb("shell", "dumpsys", "input_method"):
        phone.adb("shell", "input", "keyevent", "4")
        time.sleep(1)


def edit_text(phone):
    node = next(n for n in nodes(phone) if n.get("resource-id") == APP + ":id/comment_comment_edit_text")
    return node.get("text", "")


def check_feed_preview(phone):
    phone.start("AccountSavedThingActivity", "--ei", "vote_filter", "-1")
    preview = find_text(phone, "Plot twist").get("text")
    require("The butler did it" not in preview, f"The feed preview shows a spoiler's content: {preview!r}")
    require("H2O" in preview and "~2~" not in preview and "**" not in preview,
            f"The feed preview should be plain text: {preview!r}")


def check_post(phone):
    phone.element("Downvoted fixture post", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    find_text(phone, "Water is")
    shown = "\n".join(texts(phone))
    for part in ("Water is H2O and E = mc2.", LITERAL, HTML, "▶ Plot twist", "▶ Two parts"):
        require(part in shown, f"The post body should show {part!r}: {shown!r}")
    for part in ("The butler did it", "First hidden", "Second hidden", ":::", "^", "<sub>", "<sup>"):
        require(part not in shown.replace(LITERAL, ""), f"The post body should not show {part!r}: {shown!r}")
    tap_title(phone, "▶ Plot twist", "The butler did it")
    require("First hidden" not in "\n".join(texts(phone)), "Opening one spoiler should leave the other closed")
    tap_title(phone, "▶ Plot twist", "The butler did it")


def check_comment(phone):
    comment = find_text(phone, "Comment spoiler").get("text")
    require("Hidden in comment" not in comment and "After the comment spoiler" in comment,
            f"A comment should hide its spoiler and show the text after it: {comment!r}")
    tap_title(phone, "▶ Comment spoiler", "Hidden in comment")
    require("Hidden list item" in "\n".join(texts(phone)), "Opening a spoiler should show all of its blocks")


def check_toolbar(phone):
    for attempt in range(3):
        swipe(phone, up=False)
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.await_activity("CommentActivity")
    tap_button(phone, "comment_comment_edit_text")
    hide_keyboard(phone)
    tap_button(phone, "Superscript")
    phone.adb("shell", "input", "text", "2")
    phone.adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
    time.sleep(1)
    tap_button(phone, "Subscript")
    phone.adb("shell", "input", "text", "x")
    phone.adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
    time.sleep(1)
    require(edit_text(phone) == "^2^~x~", f"Superscript and subscript should use Lemmy's markers: {edit_text(phone)!r}")
    bar = next(n for n in nodes(phone) if n.get("resource-id") == APP + ":id/comment_markdown_bottom_bar_recycler_view")
    left, top, right, bottom = map(int, re.findall(r"\d+", bar.get("bounds")))
    phone.adb("shell", "input", "swipe", str(right - 40), str((top + bottom) // 2), str(left + 40), str((top + bottom) // 2), "400")
    time.sleep(1)
    tap_button(phone, "Spoiler")
    phone.adb("shell", "input", "text", "secret")
    time.sleep(1)
    expected = "^2^~x~\n::: spoiler Spoiler\nsecret\n:::\n"
    require(edit_text(phone) == expected, f"The spoiler button should write a Lemmy spoiler block: {edit_text(phone)!r}")
    tap_button(phone, "action_preview_comment_activity")
    phone.await_activity("FullMarkdownActivity")
    shown = "\n".join(texts(phone))
    require("▶ Spoiler" in shown and "secret" not in shown, f"The preview should hide the spoiler: {shown!r}")
    tap_title(phone, "▶ Spoiler", "secret")


def check_messages(phone):
    phone.start("InboxActivity", "--ei", "inbox_tab", "2")
    row = find_text(phone, "Message spoiler", scrolls=0).get("text")
    require("Hidden in message" not in row, f"The conversation list shows a spoiler's content: {row!r}")
    phone.element("bob@remote.test", tap=True)
    phone.await_activity("ViewPrivateMessagesActivity")
    shown = "\n".join(texts(phone))
    require("▶ Message spoiler" in shown and "Hidden in message" not in shown, f"A message should hide its spoiler: {shown!r}")
    tap_title(phone, "▶ Message spoiler", "Hidden in message")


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
    failed = []
    with serve_fixture(phone, MarkdownFixture(GUEST_PORT), GUEST_PORT) as fixture:
        phone.sign_in("tester", fixture.origin)
        for check in (check_feed_preview, check_post, check_comment, check_toolbar, check_messages):
            try:
                check(phone)
                print(f"PASS {check.__name__}", flush=True)
            except Exception as error:
                print(f"FAIL {check.__name__}: {error}", flush=True)
                failed.append(check.__name__)
    if failed:
        raise SystemExit(f"Failed: {', '.join(failed)}")


if __name__ == "__main__":
    main()
