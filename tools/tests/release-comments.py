#!/usr/bin/env python3
"""Check the comments on a post: threads that go deeper than one answer of the instance, folding, search, sorting, single
threads and what is above them, replies, votes by swiping, locked posts, failures, long discussions, comments in lists and use without an account."""

import re
import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture, now, picture_size

GUEST_PORT = 19130
TALK, LOCKED, LONG, ELSEWHERE, LINKS = 40, 41, 42, 43, 44


def add_discussions(fixture):
    fan, owner = fixture.fan, fixture.owner
    fixture.posts += [fixture.post(TALK, "A long talk", fan, 2), fixture.post(LOCKED, "A closed talk", fan, 2, locked=True),
                      fixture.post(LONG, "Everybody talks", fan, 2), fixture.post(ELSEWHERE, "Another talk", fan, 3, locked=True)]
    steps, path = [], "202"
    for n in range(1, 14):
        path += f".{300 + n}"
        steps.append((path, f"Step {n}", fan))
    fixture.discuss(TALK, ("201", "First thought", fan), ("202", "Second thought", owner), ("201.203", "An answer", owner),
                    ("201.204", "Another answer", fan), ("201.203.205", "Hidden word", fixture.second), *steps)
    fixture.discuss(LOCKED, ("401", "Before it was closed", fan))
    fixture.discuss(ELSEWHERE, ("402", "Elsewhere", fan))
    fixture.discuss(LONG, *((str(1000 + n), f"Voice {n}", fan) for n in range(1, 326)))


def open_talk(phone, *extras, post=TALK, wanted="First thought", behind=None):
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", str(post), *extras, behind=behind)
    phone.await_text(wanted, timeout=40)


def indent(phone, text):
    """How far a comment is moved in, in pixels."""
    return bounds(phone.element(text))[0]


def find(phone, name):
    """The first view with this id, or None."""
    return next((node for node in phone.nodes() if node.get("resource-id") == f"{phone.app}:id/{name}"), None)


def await_gone(phone, name):
    """Waits until no view has this id."""
    deadline = time.monotonic() + 10
    while find(phone, name) is not None:
        assert time.monotonic() < deadline, f"{name} is still there: {phone.texts()}"
        time.sleep(0.3)


def scroll_to(phone, text, by=0.25):
    """Scrolls down by such a part of the screen until the whole text is there, with the buttons below it."""
    for _ in range(25):
        found = phone.nodes()
        if any(node.get("text") == text and bounds(node)[3] < bounds(found[0])[3] * 0.85 for node in found):
            return
        phone.swipe((0.5, 0.7), (0.5, 0.7 - by), 500)
    raise AssertionError(f"{text!r} is not in the discussion: {phone.texts()}")


def press_long(phone, text):
    left, top, right, bottom = bounds(next(node for node in phone.nodes() if node.get("text") == text))
    x, y = str((left + right) // 2), str((top + bottom) // 2)
    phone.adb("shell", "input", "swipe", x, y, x, y, "900")


def tap_button(phone, text, name):
    """Taps a button of a comment. At the lower edge, the button that leads to the next thread can be above it."""
    scroll_to(phone, text)
    phone.tap_beside(text, name)


def open_menu(phone, text):
    tap_button(phone, text, "comment_more")
    phone.await_text("Share")


def choose(phone, name):
    """Chooses an entry of a sheet, which can be longer than the screen."""
    for _ in range(4):
        if name in phone.texts():
            return phone.element(name, tap=True)
        phone.swipe((0.5, 0.8), (0.5, 0.4), 300)
    raise AssertionError(f"The sheet has no {name!r}: {phone.texts()}")


def go_back(phone):
    phone.adb("shell", "input", "keyevent", "KEYCODE_BACK")


def check_threads(phone, fixture):
    fixture.asked.clear()
    open_talk(phone)
    asked = fixture.await_request("The discussion", "comment/list", post_id=str(TALK), max_depth="8", type_="All", sort="Hot")
    assert "page" not in asked[0]["parameters"], f"Lemmy has no pages for a tree: {asked[0]['parameters']}"
    first, answer = indent(phone, "First thought"), indent(phone, "An answer")
    assert first < answer < indent(phone, "Hidden word"), "Replies are not moved in"
    assert indent(phone, "Another answer") == answer, "Two replies to the same comment are not below each other"

    scroll_to(phone, "6 more replies")
    assert "Step 8" not in phone.texts()
    fixture.asked.clear()
    phone.element("6 more replies", tap=True)
    fixture.await_request("More replies", "comment/list", post_id=str(TALK), parent_id="307", max_depth="8", type_="All", sort="Hot")
    scroll_to(phone, "Continue thread")
    found = phone.texts()
    assert "Step 10" in found and "Step 11" not in found, f"The thread does not end after ten levels: {found}"
    assert not any("more repl" in text for text in found), f"Replies are offered that are here already: {found}"

    fixture.asked.clear()
    phone.element("Continue thread", tap=True)
    phone.await_text("Step 13")
    found = phone.texts()
    assert "Step 8" in found and "Step 7" not in found, f"The thread does not start two comments above: {found}"
    go_back(phone)
    phone.await_text("Step 13", gone=True)
    assert "Continue thread" in phone.texts(), "The discussion behind the thread has moved"
    print("Threads go on beyond the answers of the instance, and on a screen of their own.", flush=True)


def buttons_of(phone, text):
    """The places of the buttons of a comment."""
    scroll_to(phone, text)
    found = [(node.get("resource-id", "").removeprefix(f"{phone.app}:id/"), node) for node in phone.nodes()]
    end = next(bounds(node)[3] for _, node in found if node.get("text") == text)
    _, top, _, bottom = min((bounds(node) for name, node in found if name == "comment_buttons" and bounds(node)[1] >= end), key=lambda box: box[1])
    return {name: bounds(node) for name, node in found
            if name.startswith("comment_") and node.get("clickable") == "true" and top <= bounds(node)[1] < bounds(node)[3] <= bottom}


def check_buttons(phone, fixture):
    """On a phone of the usual width, the buttons on ten levels are whole. If they have no room, the menu has what is missing. "Reply"
    is the last one that is left out."""
    levels = [f"Step {n}" for n in range(1, 11)]
    with phone.width(360) as screen:
        smallest = 40 * phone.density() - 1
        for large in ({}, {"upvotes": 123456, "downvotes": 1234, "score": 122222}):
            fixture.large = large
            with phone.preferences(comment_separate_down_and_up_votes=bool(large) or None):
                open_talk(phone)
                missing = {}
                for text in levels:
                    if text == "Step 8":
                        scroll_to(phone, "6 more replies")
                        phone.element("6 more replies", tap=True)
                    found = buttons_of(phone, text)
                    cut = {name: box for name, box in found.items() if name not in ("comment_score", "comment_downvotes")
                           and box[2] - box[0] < smallest or box[2] > screen or box[0] < 0}
                    assert not cut, f"{text}: these buttons are cut off: {cut}"
                    missing[text] = {"comment_upvote", "comment_downvote", "comment_more", "comment_save", "comment_reply"} - set(found)
                assert large or not any("comment_reply" in names for names in missing.values()), f"Without large numbers, these are missing: {missing}"
                open_menu(phone, "Step 10")
                phone.element("Reply", tap=True)
                phone.await_activity("ComposeCommentActivity")
        fixture.large = {}
    print("The buttons of a comment are whole on every level.", flush=True)


def check_folding(phone, fixture):
    open_talk(phone, behind="MainActivity")
    tap_button(phone, "First thought", "comment_fold")
    phone.await_text("An answer", gone=True)
    assert {"First thought", "+3", "Second thought"} <= set(phone.texts()), f"Folded, the discussion shows {phone.texts()}"
    with phone.landscape():
        phone.await_text("First thought")
        assert "An answer" not in phone.texts(), "Turning the screen unfolds the thread"
    phone.await_text("First thought")
    tap_button(phone, "First thought", "comment_fold")
    phone.await_text("An answer")
    press_long(phone, "An answer")
    phone.await_text("Hidden word", gone=True)
    open_menu(phone, "An answer")
    choose(phone, "Collapse thread")
    phone.await_text("An answer", gone=True)
    phone.element("First thought")

    with phone.preferences(fully_collapse_comment=True):
        open_talk(phone)
        tap_button(phone, "First thought", "comment_fold")
        phone.await_text("First thought", gone=True)
        phone.element("+3", tap=True)
        phone.await_text("First thought")
        # At the end of the screen, too, what is left of a comment is where it was.
        scroll_to(phone, "Second thought", by=0.08)
        before = next(bounds(node)[1] for node in phone.nodes() if node.get("text") == "Second thought")
        tap_button(phone, "Second thought", "comment_fold")
        phone.await_text("Second thought", gone=True)
        after = next(bounds(node)[1] for node in phone.nodes() if re.fullmatch(r"\+\d+", node.get("text", "")))
        assert abs(after - before) < 60, f"Folding a comment moves it from {before} to {after}"
    with phone.preferences(show_top_level_comments_first=True):
        open_talk(phone)
        assert "An answer" not in phone.texts() and "+3" in phone.texts(), f"At first, the replies are there: {phone.texts()}"
        tap_button(phone, "First thought", "comment_fold")
        phone.await_text("An answer")
    with phone.preferences(comment_toolbar_hidden=True):
        open_talk(phone, behind="MainActivity")
        assert find(phone, "comment_upvote") is None, "The buttons are not hidden"
        phone.element("An answer", tap=True)
        phone.await_text("2")
        assert find(phone, "comment_upvote") is not None, "A tap does not bring the buttons back"
        with phone.landscape():
            phone.await_text("An answer")
            assert find(phone, "comment_upvote") is not None, "Turning the screen hides the buttons again"
    print("Comments fold with a tap, a long press and the menu, and the settings change how.", flush=True)


def look_for(phone, words, wanted):
    """Types into the search of a discussion. What it finds is not behind it."""
    phone.element("search_text")
    phone.adb("shell", "input", "text", words.replace(" ", "%s"))
    phone.adb("shell", "input", "keyevent", "KEYCODE_ENTER")
    phone.await_text(wanted)
    time.sleep(1)
    found, search = (bounds(phone.element(name)) for name in (wanted, "search_text"))
    assert 0 < found[3] <= search[1], f"{wanted!r} is at {found}, and the search at {search}"


def check_search(phone, fixture):
    open_talk(phone)
    tap_button(phone, "First thought", "comment_fold")
    phone.await_text("An answer", gone=True)
    # The field is ready for the words at once, and the key that ends a line looks for them.
    phone.element("action_search_view_post_detail_fragment", tap=True)
    look_for(phone, "hidden", "Hidden word")
    phone.element("search_text", tap=True)
    phone.adb("shell", "input", "keyevent", *(["KEYCODE_DEL"] * 6))
    look_for(phone, "step 7", "Step 7")  # Close to the end of the list, which cannot be scrolled further.
    phone.element("search_text", tap=True)
    phone.adb("shell", "input", "keyevent", *(["KEYCODE_DEL"] * 6))
    phone.adb("shell", "input", "text", "thought")
    if "mInputShown=true" in phone.adb("shell", "dumpsys", "input_method"):
        go_back(phone)
    phone.element("next_result", tap=True)
    phone.await_text("First thought")
    phone.element("next_result", tap=True)
    phone.await_text("Second thought")
    phone.element("previous_result", tap=True)
    phone.await_text("First thought")
    go_back(phone)
    await_gone(phone, "search_text")
    phone.await_activity("ViewPostDetailActivity")
    phone.swipe((0.5, 0.4), (0.5, 0.55), 600)  # brings the toolbar back
    phone.element("action_search_view_post_detail_fragment", tap=True)
    phone.element("close_search_panel", tap=True)
    await_gone(phone, "search_text")
    print("The search opens the thread that has the words.", flush=True)


def check_sorting(phone, fixture):
    open_talk(phone)
    phone.menu("Sort")
    fixture.asked.clear()
    phone.element("New", tap=True)
    fixture.await_request("The newest first", "comment/list", post_id=str(TALK), sort="New", max_depth="8")
    phone.await_text("Second thought")
    phone.await_text("First thought", gone=True)
    fixture.asked.clear()
    open_talk(phone, wanted="Second thought")
    fixture.await_request("The stored order", "comment/list", post_id=str(TALK), sort="New")
    phone.menu("Sort")
    phone.element("Hot", tap=True)
    phone.await_text("First thought")
    print("Comments are sorted by the instance, and the app remembers how.", flush=True)


def check_single_thread(phone, fixture):
    fixture.asked.clear()
    open_talk(phone, "--ei", "ESCI", "312", wanted="Step 13")
    found = phone.texts()
    assert "Step 10" in found and "Step 9" not in found, f"The thread does not start two comments above: {found}"
    phone.element("Show parent comments", tap=True)
    phone.await_text("Step 5")
    fixture.await_request("A comment above the thread", "comment", id="305")
    open_menu(phone, "Step 5")
    choose(phone, "Jump to parent comment")
    phone.await_text("Step 4")
    fixture.asked.clear()
    for _ in range(6):
        if "View all comments" in phone.texts():
            break
        phone.swipe((0.5, 0.4), (0.5, 0.8), 300)
    phone.element("View all comments", tap=True)
    phone.await_text("First thought")
    assert "Show parent comments" not in phone.texts(), "The whole discussion still says that it is a thread"
    print("A thread grows upwards and leads to the whole discussion.", flush=True)


def check_replies(phone, fixture):
    open_talk(phone)
    tap_button(phone, "Another answer", "comment_reply")
    phone.await_activity("ComposeCommentActivity")
    phone.enter("text", "Mine")
    phone.element("action_send", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Mine")
    assert indent(phone, "Mine") > indent(phone, "Another answer"), "The reply is not below what it answers"
    request = fixture.asked_for("comment")[-1]
    assert request["parameters"]["parent_id"] == 204, f"The app sent {request}"

    # A comment on the post itself is not a part of the thread, so the whole discussion comes with it.
    open_talk(phone, "--ei", "ESCI", "204", wanted="Another answer")
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.await_activity("ComposeCommentActivity")
    phone.enter("text", "Something-new")
    phone.element("action_send", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Something-new")
    phone.await_text("Show parent comments", gone=True)

    open_menu(phone, "Something-new")
    choose(phone, "Delete")
    phone.await_text("Are you sure?")
    phone.element("Delete", tap=True, resource_id="android:id/button1")
    phone.await_text("deleted by creator")
    fixture.await_request("Deleting", "comment/delete", deleted=True)
    open_menu(phone, next(text for text in phone.texts() if "deleted by creator" in text))
    choose(phone, "Restore")
    phone.await_text("Something-new")
    fixture.comments = [row for row in fixture.comments if row["content"] not in ("Mine", "Something-new")]
    print("New comments appear at their place, and deleted ones can be restored.", flush=True)


def check_locked(phone, fixture):
    open_talk(phone, post=ELSEWHERE, wanted="Elsewhere")
    tap_button(phone, "Elsewhere", "comment_reply")
    time.sleep(2)
    phone.await_activity("ViewPostDetailActivity")
    open_menu(phone, "Elsewhere")
    found = phone.texts()
    assert "Reply" not in found and "Moderation" not in found and "Report Comment" in found, f"In a locked post, the menu offers {found}"
    go_back(phone)

    # Moderators can still write there. The app learns who is one when it starts.
    fixture.moderated[1] = [2]
    phone.restart("MainActivity")
    phone.await_text("Tea in the garden")
    fixture.await_request("The account", "site")
    time.sleep(3)
    open_talk(phone, post=LOCKED, wanted="Before it was closed")
    open_menu(phone, "Before it was closed")
    choose(phone, "Moderation")
    phone.element("Remove from community")
    go_back(phone)
    phone.await_text("Remove from community", gone=True)
    tap_button(phone, "Before it was closed", "comment_reply")
    phone.await_activity("ComposeCommentActivity")
    go_back(phone)
    fixture.moderated.clear()
    print("Only moderators can write in a locked post.", flush=True)


def check_failures(phone, fixture):
    fixture.failures = 1
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", str(TALK))
    phone.await_text("Error loading comments", timeout=40)
    phone.element(next(text for text in phone.texts() if "Error loading comments" in text), tap=True)
    phone.await_text("First thought")
    scroll_to(phone, "6 more replies")
    fixture.failures = 1
    phone.element("6 more replies", tap=True)
    phone.await_text("Load failed. Tap to retry.")
    phone.element("Load failed. Tap to retry.", tap=True)
    scroll_to(phone, "Step 8")
    print("What failed to load can be tried again.", flush=True)


def check_long_discussion(phone, fixture):
    fixture.asked.clear()
    open_talk(phone, post=LONG, wanted="Voice 1")
    for _ in range(60):
        if any("Voice 325" == text for text in phone.texts()):
            break
        phone.swipe((0.5, 0.85), (0.5, 0.1), 60)
    else:
        raise AssertionError(f"The end of the discussion does not come: {phone.texts()}")
    pages = [request["parameters"]["page"] for request in fixture.asked_for("comment/list", post_id=str(LONG)) if "page" in request["parameters"]]
    assert pages == ["7"], f"Beyond the first 300 comments, the app asked for the pages {pages}"
    print("A long discussion goes on after the first 300 comments.", flush=True)


def swipe_across(phone, text, start=0.1, end=0.9):
    """Drags from one part of the screen's width to another, across the row that shows the text."""
    _, top, _, bottom = bounds(next(node for node in phone.nodes() if node.get("text") == text))
    height = int(re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1][1])
    y = (top + bottom) / 2 / height
    phone.swipe((start, y), (end, y), 600)


def expect_vote(fixture, ident, score, what):
    """Waits for the vote that a swipe casts, and makes sure that it is the only one."""
    fixture.await_request(what, "comment/like", comment_id=ident, score=score)
    time.sleep(2)
    sent = [(request["parameters"]["comment_id"], request["parameters"]["score"]) for request in fixture.asked_for("comment/like")]
    fixture.asked.clear()
    assert sent == [(ident, score)], f"{what}: the app sent the votes {sent}"


def check_swipes(phone, fixture):
    """A comment that is pulled far enough to a side gets a vote when it is let go, and slides back."""
    with phone.preferences(enable_swipe_action=True):
        open_talk(phone)
        fixture.asked.clear()
        before = bounds(next(node for node in phone.nodes() if node.get("text") == "First thought"))
        # Comments need a pull five times as long as elsewhere to move at all, and 30 % of the width for a vote.
        swipe_across(phone, "First thought", end=0.26)
        time.sleep(2)
        assert not fixture.asked_for("comment/like"), "A short pull votes"
        swipe_across(phone, "First thought")
        expect_vote(fixture, 201, -1, "A swipe to the right")
        after = bounds(next(node for node in phone.nodes() if node.get("text") == "First thought"))
        assert after == before, f"The comment did not slide back: it is at {after}, and was at {before}"
        # Without animations it is back at once, which must not turn the swipe around.
        phone.adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
        try:
            time.sleep(1)
            swipe_across(phone, "First thought")
            expect_vote(fixture, 201, 0, "A swipe without animations")
        finally:
            phone.adb("shell", "settings", "put", "global", "animator_duration_scale", "1")
    with phone.preferences(enable_swipe_action=True, swipe_between_posts=True):
        open_talk(phone)
        fixture.asked.clear()
        swipe_across(phone, "First thought")
        expect_vote(fixture, 201, -1, "A swipe on a screen that can go to the next post")
    # Comments have actions of their own, and a long way can have another one than a short way.
    with phone.preferences(enable_swipe_action=True, swipe_right_action="2", comment_swipe_right_action="save",
                           comment_long_swipe_right_action="fold_thread"):
        open_talk(phone)
        fixture.asked.clear()
        swipe_across(phone, "An answer", end=0.52)
        fixture.await_request("A short way", "comment/save", comment_id=203, save=True)
        swipe_across(phone, "An answer")
        phone.await_text("An answer", gone=True)
        assert "First thought" in phone.texts() and len(fixture.asked_for("comment/save")) == 1, "The long way also saves"
    print("Comments can be swiped, also where a swipe could turn the page, and a long way does something else.", flush=True)


def check_signs(phone, fixture):
    """A sign tells who is new here, and who joined on this day of another year."""
    year, day = phone.adb("shell", "date", "+%Y"), phone.adb("shell", "date", "+%m-%d").strip()
    fixture.second["published"] = f"{int(year) - 2}-{day}T10:00:00Z"
    fixture.fan["published"] = now(days=3)
    try:
        open_talk(phone)
        scroll_to(phone, "Hidden word")
        phone.await_text(" 👶 3 d")
        found = phone.texts()
        assert any(text.startswith("second@") and text.endswith(" 🍰") for text in found), f"Nothing says that somebody has their day: {found}"
        with phone.preferences(mark_new_accounts=False):
            open_talk(phone)
            scroll_to(phone, "Hidden word")
            phone.await_text("🍰")
            assert not any("👶" in text for text in phone.texts()), "New accounts have a sign although it is turned off"
    finally:
        del fixture.second["published"], fixture.fan["published"]
    print("Names have a sign for new accounts and for their day.", flush=True)


def check_links(phone, fixture):
    """The links of a comment are once more below it, if the user wants that, but not those that a spoiler hides."""
    def labels():
        return [node.get("text") for node in phone.nodes() if node.get("resource-id", "").endswith("/comment_link_label")]

    fixture.posts.append(fixture.post(LINKS, "Full of links", fixture.fan, 2))
    fixture.discuss(LINKS, ("501", "See [the page](https://www.example.org/page), !linux@other.test and https://www.example.org/page or\n"
                            "www.example.org/more\n\n::: spoiler A secret\n[Hidden](https://www.example.org/secret)\n:::", fixture.fan),
                    ("502", "No link", fixture.fan))
    open_talk(phone, post=LINKS, wanted="No link")
    assert not labels(), f"The links are repeated without being asked for: {labels()}"
    with phone.preferences(repeat_comment_links=True):
        open_talk(phone, post=LINKS, wanted="No link")
        assert labels() == ["the page", "!linux@other.test", "www.example.org/more"], f"The links below the comment are {labels()}"
        found = phone.texts()
        assert "www.example.org/page" in found and f"{fixture.host}/c/linux@other.test" in found, f"Their addresses are missing: {found}"
        press_long(phone, "the page")
        phone.await_text("Copy Link")
        phone.element("https://www.example.org/page")
        go_back(phone)
        phone.await_text("Copy Link", gone=True)
        phone.element("!linux@other.test", tap=True)
        phone.await_activity("ViewSubredditDetailActivity")
        phone.await_text("Linux lovers")
    print("The links of a comment can be repeated below it.", flush=True)


def check_lists(phone, fixture):
    fixture.comment_votes = {(1, 305): -1}
    with phone.preferences(enable_swipe_action=True):
        phone.restart("AccountListActivity", "--es", "list", "downvoted")
        phone.element("Comments", tap=True)
        phone.await_text("Step 5")
        assert {"A long talk", "First thought"} & set(phone.texts()) == {"A long talk"}, f"The list shows {phone.texts()}"
        fixture.asked.clear()
        swipe_across(phone, "Step 5")
        expect_vote(fixture, 305, 0, "A swipe in a list with tabs")
        open_menu(phone, "Step 5")
        choose(phone, "Jump to parent comment")
        phone.await_activity("ViewPostDetailActivity")
        phone.await_text("Step 4")
        phone.await_text("Step 2")
        go_back(phone)
        phone.await_activity("AccountListActivity")
        phone.element("Step 5", tap=True)
        phone.await_activity("ViewPostDetailActivity")
        phone.await_text("Step 3")
        assert "Step 2" not in phone.texts(), f"The thread does not start two comments above: {phone.texts()}"
    print("Comments in lists lead to their threads.", flush=True)


def check_picture(phone, fixture):
    """A comment as a picture for other apps, alone or below what it answers."""
    heights = []
    for others in ((), ("One more comment above", "One more comment above", "Post")):
        open_talk(phone)
        open_menu(phone, "Hidden word")
        choose(phone, "Share as Image")
        phone.await_text("In the image")
        for name in others:
            choose(phone, name)
        found = phone.texts()
        assert ("One more comment above" in found) != bool(others) and ("Community" in found) == bool(others), f"The sheet has {found}"
        with phone.share_sheet():
            choose(phone, "Share")
        heights.append(picture_size(phone.shared_file("comment-205.png"))[1])
    assert heights[1] > heights[0] * 3, f"Alone and with the others, the picture is so high: {heights}"
    print("A comment can be shared as a picture, with what it answers.", flush=True)


def check_signed_out(phone, fixture):
    phone.clear_data()
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/")
    open_talk(phone)
    fixture.asked.clear()
    open_menu(phone, "First thought")
    found = phone.texts()
    assert found == ["Share", "Share as Image", "Copy Link", "Copy", "Collapse thread", "teafan@other.test", "Add author to a comment filter"], \
        f"Signed out, the menu has {found}"
    go_back(phone)
    for name in ("comment_upvote", "comment_save", "comment_reply"):
        tap_button(phone, "First thought", name)
        time.sleep(1)
        phone.await_activity("ViewPostDetailActivity")
    assert not [request for request in fixture.asked if request["method"] != "GET"], f"Signed out, the app sent {fixture.asked}"
    print("Without an account, comments can only be read and shared.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        add_discussions(fixture)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            run_steps(args, (phone, fixture), check_threads, check_buttons, check_folding, check_search, check_sorting, check_single_thread, check_replies,
                      check_locked, check_failures, check_long_discussion, check_swipes, check_signs, check_links, check_lists, check_picture,
                      check_signed_out)


if __name__ == "__main__":
    main()
