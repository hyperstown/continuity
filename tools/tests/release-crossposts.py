#!/usr/bin/env python3
"""Check crossposts: a link that was posted in several communities is once in a feed and leads to the others, a post's screen
names them and shows what the linked page says about itself and the post that it was made from, and who writes a post learns
that its link was posted already."""

import time

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19161
PAGE = "https://www.example.org/page"
QUESTION = "Which kind is best?"


def add_posts(fixture):
    page = {"url": PAGE, "embed_title": "An example page", "embed_description": "It says what it is about."}
    fixture.posts = [
        fixture.post(71, "News about tea", fixture.fan, 2, **page),
        fixture.post(72, "The same news", fixture.fan, 3, **page),
        fixture.post(73, "A question about tea", fixture.fan, 3, body=QUESTION),
        fixture.post(74, "Asked again", fixture.fan, 2, body=f"cross-posted from: {fixture.origin}/post/73\n\n> {QUESTION}")] + fixture.posts


def open_home(phone):
    phone.restart("MainActivity")
    phone.element("post_title")


def open_post(phone, ident, text):
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", str(ident))
    phone.await_text(text)


def crossposts(phone, title):
    """The label of a post that leads to its only crosspost, as soon as it is there."""
    label = phone.below(title, "post_crossposts")
    assert label.get("content-desc") == "1 crosspost", f"The label of {title!r} says {label.get('content-desc')!r}"
    return label


def back(phone):
    phone.adb("shell", "input", "keyevent", "KEYCODE_BACK")


def check_feed(phone, fixture):
    phone.set_preferences(merge_crossposts=True)
    open_home(phone)
    seen = phone.read_list(lambda text: True, screens=4)
    assert "News about tea" in seen and "A question about tea" in seen and "The same news" not in seen, f"The feed shows {seen}"
    open_home(phone)
    phone.tap(crossposts(phone, "News about tea"))
    phone.await_text("Cross-posted to")
    phone.element("linux@other.test · 60 comments", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("The same news")

    phone.set_preferences(merge_crossposts=False)
    open_home(phone)
    seen = phone.read_list(lambda text: True, screens=4)
    assert "News about tea" in seen and "The same news" in seen, f"Without the setting, the feed shows {seen}"
    print("A link is once in the feed, unless the user wants every post.", flush=True)


def check_screen(phone, fixture):
    phone.set_preferences(merge_crossposts=False, link_handler="2")
    open_post(phone, 72, "The same news")
    phone.await_text("60 comments")
    phone.await_text("It says what it is about.")
    phone.element("It says what it is about.", tap=True)
    phone.await_activity("WebViewActivity")
    back(phone)
    phone.await_activity("ViewPostDetailActivity")
    phone.tap(crossposts(phone, "The same news"))
    phone.element(f"sample@{fixture.host} · 60 comments", tap=True)
    phone.await_text("News about tea")

    # A post from a list knows its crossposts only once it was asked for. Who does not want read posts to be remembered must not
    # have them marked by that.
    account = f"tester@{fixture.host}"
    for is_remembered in (True, False):
        phone.set_preferences("eu.toldi.infinityforlemmy.post_history", **{f"{account}_mark_posts_as_read": is_remembered})
        fixture.read.clear()
        open_home(phone)
        fixture.asked.clear()
        phone.element("News about tea", tap=True)
        phone.await_activity("ViewPostDetailActivity")
        crossposts(phone, "News about tea")
        readers = [request["account"] for request in fixture.asked_for("post", id="71")]
        assert readers == ["tester" if is_remembered else None], f"The post was asked for by {readers}, with the setting {is_remembered}"
        assert ((fixture.owner["id"], 71) in fixture.read) == is_remembered, "The post is marked against the user's will, or not at all"
    print("A post's screen names its crossposts and tells about the linked page.", flush=True)


def check_original(phone, fixture):
    open_post(phone, 74, "Asked again")
    phone.await_text("Cross-posted from")
    phone.element("A question about tea", tap=True)
    phone.await_text(QUESTION)
    phone.await_text("Asked again", gone=True)
    phone.set_preferences("eu.toldi.infinityforlemmy.post_details", show_original_post=False)
    open_post(phone, 74, "Asked again")
    phone.await_text("Tea comment 1")
    assert "Cross-posted from" not in phone.texts(), "The original is there against the user's will"
    print("The original of a crosspost is below it.", flush=True)


def check_writing(phone, fixture):
    phone.restart("ComposePostActivity")
    phone.element(f"tester@{fixture.host}")
    phone.element("link", tap=True)
    phone.adb("shell", "input", "text", PAGE)
    phone.element("2 posts have this link already", tap=True)
    phone.await_text("Cross-posted to")
    phone.element("linux@other.test · 60 comments", tap=True)
    phone.await_text("The same news")
    back(phone)
    phone.await_activity("ComposePostActivity")
    phone.element("Remove the link", tap=True)
    phone.await_text("2 posts have this link already", gone=True)
    print("Who writes learns that a link was posted already.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, ForumFixture(GUEST_PORT), GUEST_PORT) as fixture:
            add_posts(fixture)
            phone.sign_in("tester", fixture.origin)
            time.sleep(2)
            run_steps(args, (phone, fixture), check_feed, check_screen, check_original, check_writing)


if __name__ == "__main__":
    main()
