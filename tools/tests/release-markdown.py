#!/usr/bin/env python3
"""Check that Lemmy Markdown shows as it does on Lemmy: spoiler blocks, ^superscript^ and ~subscript~, HTML as typed,
tables with working links, feed previews that keep spoilers hidden, and a Markdown toolbar that writes Lemmy's syntax."""

import argparse
import os
import subprocess
import re
import time
from urllib.parse import parse_qs, urlsplit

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
# A post, its comment and its community's sidebar all end with a table that links to the community.
TABLE_POST = 24
TABLE = "Episode|Link\n:-:|:-:\n1|[Watch]({origin}/c/sample)"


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
        table = TABLE.format(origin=self.server.origin)
        if uri.path == "/api/v3/post" and query.get("id") == [str(TABLE_POST)]:
            view = self.server.vote_view("post", "Downvoted")
            view["post"].update(id=TABLE_POST, name="Episode list", body="All episodes\n\n" + table)
            return self.send_json(200, {"post_view": view, "moderators": [], "cross_posts": []})
        if uri.path == "/api/v3/comment/list" and query.get("post_id") == [str(TABLE_POST)]:
            view = self.server.vote_view("comment", "Downvoted")
            view["comment"].update(post_id=TABLE_POST, content="Also here\n\n" + table)
            return self.send_json(200, {"comments": [view] if query.get("page", ["1"]) == ["1"] else []})
        if uri.path == "/api/v3/community":
            community = {"id": 2, "name": "sample", "title": "Sample", "actor_id": self.server.origin + "/c/sample",
                         "description": "Sidebar table\n\n" + table, "nsfw": False, "removed": False, "deleted": False,
                         "local": True, "hidden": False, "posting_restricted_to_mods": False, "instance_id": 1,
                         "published": "2026-01-01T00:00:00Z"}
            return self.send_json(200, {"community_view": {
                "community": community, "subscribed": "NotSubscribed", "blocked": False,
                "counts": {"subscribers": 1, "users_active_month": 1, "posts": 1, "comments": 1}},
                "moderators": [], "discussion_languages": []})
        if uri.path == "/api/v3/comment/list" and query.get("post_id") == ["22"]:
            rows = [self.server.vote_view("comment", "Downvoted")] if query.get("page", ["1"]) == ["1"] else []
            return self.send_json(200, {"comments": rows})
        return super().do_GET()


def density(phone):
    return int(re.findall(r"(\d+)", phone.adb("shell", "wm", "density"))[-1]) / 160


def texts(phone):
    return [node.get("text", "") for node in phone.nodes()]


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
            for node in phone.nodes():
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
    20 dp, and these offsets stay within the first two lines and any padding, so they can't open another spoiler."""
    deadline = time.monotonic() + 10
    while True:
        node = next((n for n in phone.nodes() if n.get("text", "").startswith(title)), None)
        if node is not None or time.monotonic() > deadline:
            break
        time.sleep(0.5)
    require(node is not None, f"No text starts with {title!r}: {[t for t in texts(phone) if t]}")
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    shown = hidden in "\n".join(texts(phone))
    scale = density(phone)
    for offset in (round(dp * scale) for dp in (4, 10, 16, 22, 28, 34)):
        if top + offset >= bottom:
            break
        phone.adb("shell", "input", "tap", str(left + round(30 * scale)), str(top + offset))
        time.sleep(1.5)
        if (hidden in "\n".join(texts(phone))) != shown:
            return
    raise AssertionError(f"Tapping {title!r} did not {'close' if shown else 'open'} it: {[t for t in texts(phone) if t]}")


def tap_button(phone, name):
    # A view's click runs after the tap's events, so text typed straight away could arrive first.
    phone.element(name, tap=True)
    time.sleep(1)


SHOTS = None


def shot(phone, name):
    """Saves a screenshot when --shots is given, to check window insets by eye."""
    if SHOTS:
        time.sleep(1)
        with open(os.path.join(SHOTS, name + ".png"), "wb") as out:
            out.write(subprocess.check_output(phone.command + ["exec-out", "screencap", "-p"], timeout=40))


def set_immersive_interface(phone, enabled):
    # Signing in saves the account in the background, so let it finish before the app is stopped.
    time.sleep(5)
    phone.set_preferences(immersive_interface=enabled)
    print(f"Immersive interface {enabled}", flush=True)


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def hide_keyboard(phone):
    if "mInputShown=true" in phone.adb("shell", "dumpsys", "input_method"):
        phone.adb("shell", "input", "keyevent", "4")
        time.sleep(1)


def edit_text(phone):
    node = next(n for n in phone.nodes() if n.get("resource-id") == APP + ":id/comment_comment_edit_text")
    return node.get("text", "")


def check_feed_preview(phone):
    phone.start("AccountSavedThingActivity", "--ei", "vote_filter", "-1")
    preview = find_text(phone, "Plot twist").get("text")
    shot(phone, "feed")
    require("The butler did it" not in preview, f"The feed preview shows a spoiler's content: {preview!r}")
    require("H2O" in preview and "~2~" not in preview and "**" not in preview,
            f"The feed preview should be plain text: {preview!r}")


def check_post(phone):
    phone.element("Downvoted fixture post", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    find_text(phone, "Water is")
    shot(phone, "post-detail")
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
    shot(phone, "comment-open")
    require("Hidden list item" in "\n".join(texts(phone)), "Opening a spoiler should show all of its blocks")


def check_toolbar(phone):
    phone.start("ViewPostDetailActivity", "--activity-clear-task", "--ei", "EPI", "22")
    find_text(phone, "After the spoilers")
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
    bar = next(n for n in phone.nodes() if n.get("resource-id") == APP + ":id/comment_markdown_bottom_bar_recycler_view")
    left, top, right, bottom = map(int, re.findall(r"\d+", bar.get("bounds")))
    phone.adb("shell", "input", "swipe", str(right - 40), str((top + bottom) // 2), str(left + 40), str((top + bottom) // 2), "400")
    time.sleep(1)
    tap_button(phone, "Spoiler")
    phone.adb("shell", "input", "text", "secret")
    time.sleep(1)
    expected = "^2^~x~\n::: spoiler Spoiler\nsecret\n:::\n"
    require(edit_text(phone) == expected, f"The spoiler button should write a Lemmy spoiler block: {edit_text(phone)!r}")
    if SHOTS:
        # With the keyboard up, the toolbar and the text must stay above it.
        phone.element("comment_comment_edit_text", tap=True)
        time.sleep(2)
        shot(phone, "composer-keyboard")
        hide_keyboard(phone)
    tap_button(phone, "action_preview_comment_activity")
    phone.await_activity("FullMarkdownActivity")
    shown = "\n".join(texts(phone))
    require("▶ Spoiler" in shown and "secret" not in shown, f"The preview should hide the spoiler: {shown!r}")
    tap_title(phone, "▶ Spoiler", "secret")
    shot(phone, "preview")


def bounds(node):
    return list(map(int, re.findall(r"\d+", node.get("bounds"))))


def tap_drawn_table_link(phone, text):
    """Opens the link in the last row of a table at the end of a text. The rows are drawn by the text, not views of
    their own, so this taps upwards from the end of the right column until the link opens its community."""
    left, top, right, bottom = bounds(find_text(phone, text))
    step = max(4, int(8 * density(phone)))
    for y in range(bottom - step, top, -step):
        phone.adb("shell", "input", "tap", str(left + (right - left) * 3 // 4), str(y))
        try:
            phone.await_activity("ViewSubredditDetailActivity", timeout=2)
            break
        except AssertionError:
            continue
    else:
        raise AssertionError(f"No link in the table after {text!r} opened")
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_activity("ViewPostDetailActivity")


def table_cell(phone, text):
    """A table laid out as views has a node for each cell."""
    require(any(node.get("text") == text for node in phone.nodes()), f"No table cell {text!r}: {[t for t in texts(phone) if t]}")


def check_table_links(phone):
    phone.start("ViewPostDetailActivity", "--activity-clear-task", "--ei", "EPI", str(TABLE_POST))
    find_text(phone, "All episodes")
    shot(phone, "table-post")
    tap_drawn_table_link(phone, "All episodes")
    tap_drawn_table_link(phone, "Also here")
    require(any("Also here" in t for t in texts(phone)), "Opening a link in a comment's table must not collapse the comment")


def check_table_screens(phone):
    """The screens that lay tables out as views: replying, a community's sidebar and the composer's preview."""
    phone.start("ViewPostDetailActivity", "--activity-clear-task", "--ei", "EPI", str(TABLE_POST))
    find_text(phone, "All episodes")
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.await_activity("CommentActivity")
    time.sleep(2)
    table_cell(phone, "Episode")
    shot(phone, "table-reply")
    hide_keyboard(phone)
    phone.element("Watch", tap=True)
    phone.await_activity("ViewSubredditDetailActivity")
    phone.start("ViewSubredditDetailActivity", "--es", "ESN", "sample", "--es", "ECFNK",
                f"sample@127.0.0.1:{GUEST_PORT}", "--ez", "EVSB", "true")
    find_text(phone, "Sidebar table")
    table_cell(phone, "Episode")
    shot(phone, "table-sidebar")
    phone.start("PostTextActivity")
    phone.element("post_text_content_edit_text_post_text_activity", tap=True)
    for line in ("A1|B1", "-|-", "C1|D1"):
        phone.adb("shell", "input", "text", f"'{line}'")
        phone.adb("shell", "input", "keyevent", "66")
    hide_keyboard(phone)
    phone.element("action_preview_post_text_activity", tap=True)
    phone.await_activity("FullMarkdownActivity")
    table_cell(phone, "C1")
    shot(phone, "table-preview")


def check_messages(phone):
    phone.start("InboxActivity", "--ei", "inbox_tab", "2")
    row = find_text(phone, "Message spoiler", scrolls=0).get("text")
    shot(phone, "inbox")
    require("Hidden in message" not in row, f"The conversation list shows a spoiler's content: {row!r}")
    phone.element("bob@remote.test", tap=True)
    phone.await_activity("ViewPrivateMessagesActivity")
    shown = "\n".join(texts(phone))
    require("▶ Message spoiler" in shown and "Hidden in message" not in shown, f"A message should hide its spoiler: {shown!r}")
    tap_title(phone, "▶ Message spoiler", "Hidden in message")
    shot(phone, "conversation")


def main():
    global APP
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable rooted emulator with English locale")
    parser.add_argument("--app", default=APP, help="Application id, for example the .debug variant")
    parser.add_argument("--shots", help="Directory for screenshots of each checked screen")
    parser.add_argument("--no-immersive", action="store_true", help="Turn the immersive interface off first")
    parser.add_argument("--only", action="append", help="Run only this check, for example check_post. Can be repeated")
    args = parser.parse_args()
    global SHOTS
    SHOTS = args.shots
    APP = android_ui.APP = args.app
    android_ui.ACTIVITIES = args.app + "/eu.toldi.infinityforlemmy.activities."
    phone = Emulator(args.serial)
    phone.check_disposable()
    phone.adb("shell", "am", "force-stop", APP)
    failed = []
    with serve_fixture(phone, MarkdownFixture(GUEST_PORT), GUEST_PORT) as fixture:
        phone.sign_in("tester", fixture.origin)
        if args.no_immersive:
            set_immersive_interface(phone, False)
        checks = (check_feed_preview, check_post, check_comment, check_table_links, check_table_screens, check_toolbar,
                  check_messages)
        for check in [c for c in checks if not args.only or c.__name__ in args.only]:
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
