#!/usr/bin/env python3
"""Check searching: suggestions, typed names and links, all four kinds of results, long lists, subscribing from the results,
searches that stay inside a community or a profile, and the latest searches. The names of the results lead to other instances,
so they have to stay complete."""

import re
import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19151


def enter_words(phone, words):
    phone.element("query", tap=True)
    phone.adb("shell", "input", "text", f"'{words.replace(' ', '%s')}'")


def search(phone, words):
    enter_words(phone, words)
    phone.adb("shell", "input", "keyevent", "66")
    phone.await_activity("SearchResultActivity")


def check_suggestions(phone, fixture):
    phone.start("SearchActivity", "--activity-clear-top")
    phone.element("query", tap=True)
    phone.adb("shell", "input", "text", "teagar")
    phone.await_text("teagarden@other.test")
    fixture.asked.clear()
    phone.element("teagarden@other.test", tap=True)
    fixture.await_request("A suggestion", "community", name="teagarden@other.test")
    phone.await_text("Tea garden")
    print("Suggestions open the right community.", flush=True)


def check_names(phone, fixture):
    """A name or a link can lead to its place without a search."""
    offers = (("second", "Go to user “second”", "user", {"username": f"second@{fixture.host}"}),
              ("linux@other.test", "Go to community “linux@other.test”", "community", {"name": "linux@other.test"}),
              ("teafan@other.test", "Go to user “teafan@other.test”", "user", {"username": "teafan@other.test"}))
    for typed, offer, path, values in offers:
        phone.start("SearchActivity", "--activity-clear-top")
        fixture.asked.clear()
        enter_words(phone, typed)
        phone.element(offer, tap=True)
        fixture.await_request(f"{offer!r}", path, **values)
    # With its sign it can only be the one or the other, so nothing has to be chosen.
    for typed, path, values in (("!linux@other.test", "community", {"name": "linux@other.test"}),
                                ("@teafan@other.test", "user", {"username": "teafan@other.test"})):
        phone.start("SearchActivity", "--activity-clear-top")
        fixture.asked.clear()
        enter_words(phone, typed)
        phone.adb("shell", "input", "keyevent", "66")
        fixture.await_request(f"{typed!r}", path, **values)
    phone.start("SearchActivity", "--activity-clear-top")
    enter_words(phone, fixture.origin + "/post/21")
    phone.element("Open Link", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Tea in the garden")
    assert not fixture.asked_for("search", type_="Posts"), "A name was searched for as well"
    print("Typed names and links lead to their places.", flush=True)


def search_everything(phone):
    phone.start("SearchActivity", "--activity-clear-top")
    search(phone, "tea")
    phone.await_text("Tea in the garden")


def check_titles(phone, fixture):
    """Words are looked for in the texts of posts, too, unless the user says otherwise. The app remembers that."""
    fixture.posts.append(fixture.post(24, "Cups", fixture.fan, 2, body="For tea of all kinds"))
    search_everything(phone)
    phone.await_text("Cups")
    fixture.asked.clear()
    phone.menu("Search Only in Titles")
    fixture.await_request("Only titles", "search", type_="Posts", post_title_only="true")
    phone.await_text("Cups", gone=True)
    phone.await_text("Tea in the garden")
    search_everything(phone)
    assert "Cups" not in phone.texts(), "The next search does not know that only titles count"
    phone.menu("Search Only in Titles")
    phone.await_text("Cups")
    print("A search can leave out the texts of posts.", flush=True)


def check_names_of_tabs(phone, fixture):
    """On a phone of the usual width, a quarter of it is not enough for the longest of the four names. It still has one line."""
    names = ("Posts", "Communities", "Users", "Comments")
    for width in (360, 412, 800):
        with phone.width(width) as screen:
            phone.start("SearchActivity", "--activity-clear-top")
            search(phone, "tea")
            phone.await_text("Communities")
            found = {node.get("text"): bounds(node) for node in phone.nodes() if node.get("text") in names}
        assert sorted(found) == sorted(names), f"With {width} dp, only {sorted(found)} are there"
        heights = {name: bottom - top for name, (_, top, _, bottom) in found.items()}
        assert len(set(heights.values())) == 1, f"With {width} dp, the names are not all in one line: {heights}"
        assert all(0 <= left < right <= screen for left, _, right, _ in found.values()), f"With {width} dp, a name is cut off: {found}"
        if width == 800:
            middles = [(found[name][0] + found[name][2]) / 2 for name in names]
            steps = [after - before for before, after in zip(middles, middles[1:])]
            assert max(steps) - min(steps) <= 3 and abs(sum(steps) - screen * 3 / 4) <= 3, f"The tabs do not share the width: {middles}"
    print("The names of the tabs are whole, and they share the width where they can.", flush=True)


def check_long_list(phone, fixture):
    fixture.asked.clear()
    search_everything(phone)
    phone.element("Comments", tap=True)
    phone.await_text("Tea comment 1")
    found = phone.texts()
    assert "Tea in the garden" in found and any("Tea Fan" in text or "teafan" in text for text in found), f"A found comment has no post or author: {found}"
    for _ in range(30):
        phone.swipe((0.5, 0.85), (0.5, 0.2), 150)
        if "Tea comment 60" in phone.texts():
            break
    phone.await_text("Tea comment 60")
    time.sleep(3)
    pages = [request["parameters"]["page"] for request in fixture.asked_for("search", type_="Comments")]
    assert pages == ["1", "2", "3", "4"], f"60 comments were loaded as the pages {pages}"
    print("All 60 comments are listed, and the list stops asking at the first empty page.", flush=True)


def check_communities(phone, fixture):
    search_everything(phone)
    phone.element("Communities", tap=True)
    phone.await_text("teagarden@other.test")
    phone.tap_beside("teagarden@other.test", "subscribe_image_view_item_subreddit_listing")
    fixture.await_request("Subscribing", "community/follow", community_id=4, follow=True)
    phone.await_description("teagarden@other.test", "subscribe_image_view_item_subreddit_listing", "Unsubscribe")
    print("A community can be joined from the results.", flush=True)


def check_people(phone, fixture):
    search_everything(phone)
    phone.element("Users", tap=True)
    phone.await_text("teafan@other.test")
    for order in ("New", "Old"):
        phone.element("action_sort", tap=True)
        phone.element(order, tap=True)
        fixture.await_request("Sorting people", "search", type_="Users", sort=order)
        phone.await_text("teafan@other.test")
    fixture.asked.clear()
    phone.element("teafan@other.test", tap=True)
    fixture.await_request("A found person", "user", username="teafan@other.test")
    print("People can be sorted and opened.", flush=True)


def search_inside(phone, fixture, what, start, button, shown, **limits):
    """A search that starts on a community or a profile covers its posts and its comments only."""
    phone.start(*start)
    phone.element(button, tap=True)
    phone.await_text(shown)
    fixture.asked.clear()
    search(phone, "tea")
    fixture.await_request(f"Posts of {what}", "search", type_="Posts", **limits)
    phone.element("Comments", tap=True)
    fixture.await_request(f"Comments of {what}", "search", type_="Comments", **limits)
    print(f"A search on {what} stays there.", flush=True)


def check_inside_community(phone, fixture):
    search_inside(phone, fixture, "a community", ("ViewSubredditDetailActivity", "--es", "ECFNK", "linux@other.test"),
                  "action_search", "linux@other.test", community_name="linux@other.test", creator_id=None)


def check_inside_profile(phone, fixture):
    search_inside(phone, fixture, "a profile", ("ViewUserDetailActivity", "--es", "EQUNK", "teafan@other.test"),
                  "action_search", "teafan@other.test", creator_id="8", community_name=None)


def check_recent(phone, fixture):
    """The latest searches can be repeated and forgotten, which can be undone."""
    for words in ("tea", "garden"):
        phone.start("SearchActivity", "--activity-clear-top")
        search(phone, words)

    def await_recent(*wanted):
        deadline = time.monotonic() + 20
        while (found := [text for text in phone.texts() if text in ("tea", "garden")]) != list(wanted):
            assert time.monotonic() < deadline, f"The latest searches are {found}, not {wanted}"
            time.sleep(0.5)

    phone.start("SearchActivity", "--activity-clear-top")
    phone.element("Recent searches")
    await_recent("garden", "tea")
    with phone.patient_messages():
        phone.tap_beside("garden", "button_item_thing")
        await_recent("tea")
        phone.element("Undo", tap=True)
        await_recent("garden", "tea")
        phone.element("Delete all recent searches", tap=True)
        phone.element("android:id/button1", tap=True)
        await_recent()
        phone.element("Undo", tap=True)
        await_recent("garden", "tea")
    fixture.asked.clear()
    phone.element("tea", tap=True)
    fixture.await_request("A search again", "search", type_="Posts", q="tea")
    print("The latest searches can be repeated, forgotten and brought back.", flush=True)


def check_signed_out(phone, fixture):
    """The same suggestions for someone who only looks around on the instance"""
    phone.clear_data()
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/")
    check_suggestions(phone, fixture)
    phone.start("SearchActivity", "--activity-clear-top")
    search(phone, "tea")
    phone.start("SearchActivity", "--activity-clear-top")
    phone.element("query")
    assert "Recent searches" not in phone.texts(), "Searches are kept although nobody is signed in"


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, ForumFixture(GUEST_PORT), GUEST_PORT) as fixture:
            phone.sign_in("tester", fixture.origin)
            time.sleep(3)
            run_steps(args, (phone, fixture), check_suggestions, check_names, check_titles, check_names_of_tabs, check_long_list,
                      check_communities, check_people, check_inside_community, check_inside_profile, check_recent, check_signed_out)


if __name__ == "__main__":
    main()
