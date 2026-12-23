#!/usr/bin/env python3
"""Check searching: suggestions, all four kinds of results, long lists, subscribing from the results, and searches that
stay inside a community or a profile. The names of the results lead to other instances, so they have to stay complete."""

import time

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19151


def search(phone, words):
    phone.element("search_edit_text_search_activity", tap=True)
    phone.adb("shell", "input", "text", words.replace(" ", "%s"))
    phone.adb("shell", "input", "keyevent", "66")
    phone.await_activity("SearchResultActivity")


def check_suggestions(phone, fixture):
    phone.start("SearchActivity", "--activity-clear-top")
    phone.element("search_edit_text_search_activity", tap=True)
    phone.adb("shell", "input", "text", "teagar")
    phone.await_text("teagarden@other.test")
    fixture.asked.clear()
    phone.element("teagarden@other.test", tap=True)
    fixture.await_request("A suggestion", "community", name="teagarden@other.test")
    phone.await_text("Tea garden")
    print("Suggestions open the right community.", flush=True)


def search_everything(phone):
    phone.start("SearchActivity", "--activity-clear-top")
    search(phone, "tea")
    phone.await_text("Tea in the garden")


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
        phone.element("action_sort_search_result_activity", tap=True)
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
                  "action_search_view_subreddit_detail_activity", "linux@other.test", community_name="linux@other.test", creator_id=None)


def check_inside_profile(phone, fixture):
    search_inside(phone, fixture, "a profile", ("ViewUserDetailActivity", "--es", "EQUNK", "teafan@other.test"),
                  "action_search_view_user_detail_activity", "teafan@other.test", creator_id="8", community_name=None)


def check_recent(phone, fixture):
    phone.start("SearchActivity", "--activity-clear-top")
    phone.await_text("tea")
    print("Recent searches are kept.", flush=True)


def check_signed_out(phone, fixture):
    """The same suggestions for someone who only looks around on the instance"""
    phone.adb("shell", "pm", "clear", phone.app)
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/")
    check_suggestions(phone, fixture)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, ForumFixture(GUEST_PORT), GUEST_PORT) as fixture:
            phone.sign_in("tester", fixture.origin)
            time.sleep(3)
            run_steps(args, (phone, fixture), check_suggestions, check_long_list, check_communities, check_people,
                      check_inside_community, check_inside_profile, check_recent, check_signed_out)


if __name__ == "__main__":
    main()
