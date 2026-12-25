#!/usr/bin/env python3
"""Check the lists of posts: paging without gaps, their order, voting, saving, reading and hiding, the lists of the account,
swiping from post to post, a failing instance, and the feed of someone who follows communities without an account."""

import re
import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19154
SAMPLE, LINUX, TEA, TEA_AT_HOME = 2, 3, 4, 6


def is_post(text):
    return re.fullmatch(r"Post \d+|Tea in the garden", text) is not None


def titles(fixture, *communities):
    """The posts of these communities, in the order of the instance."""
    return [post["name"] for post in fixture.posts if not post["nsfw"] and post["community_id"] in communities]


def open_home(phone):
    phone.restart("MainActivity")


def open_tab(phone, name):
    phone.element(name, tap=True)
    time.sleep(1)


def open_from_drawer(phone, name):
    phone.element("Open navigation drawer", tap=True)
    phone.element(name, tap=True)


def sort_by(phone, name):
    phone.element("action_sort", tap=True)
    phone.element(name, tap=True)


def check_paging(phone, fixture):
    fixture.asked.clear()
    open_home(phone)
    phone.await_text("Post 1")
    first = fixture.asked_for("post/list")[0]
    assert first["parameters"] == {"sort": "Active", "limit": "25", "show_nsfw": "false", "type_": "Subscribed"}, f"The first request: {first}"
    shown = phone.read_list(is_post)
    assert shown == titles(fixture, SAMPLE, LINUX), f"The subscribed feed shows {shown}"
    cursors = [request["parameters"].get("page_cursor") for request in fixture.asked_for("post/list", type_="Subscribed")]
    assert cursors[0] is None and None not in cursors[1:] and len(set(cursors)) == len(cursors), f"The pages were loaded with {cursors}"
    print(f"All {len(shown)} posts are listed in order, from {len(cursors)} requests.", flush=True)


def check_order(phone, fixture):
    """Every tab has an order of its own, which outlasts the app."""
    open_home(phone)
    fixture.asked.clear()
    open_tab(phone, "All")
    fixture.await_request("The tab with all posts", "post/list", type_="All", sort="Active")
    sort_by(phone, "New")
    fixture.await_request("The new order", "post/list", type_="All", sort="New")
    phone.await_text("Post 1")
    open_tab(phone, "Local")
    fixture.await_request("The local tab", "post/list", type_="Local", sort="Active")
    phone.await_text("Active")
    open_home(phone)
    phone.await_text("Post 1")
    fixture.asked.clear()
    open_tab(phone, "All")
    fixture.await_request("The stored order", "post/list", type_="All", sort="New")
    phone.await_text("Post 1")
    found = phone.texts()
    assert "New" in found and "Post 2" in found, f"Sorted by age, the tab shows {found}"
    sort_by(phone, "Top")
    phone.element("Month", tap=True)
    fixture.await_request("The best posts of a period", "post/list", type_="All", sort="TopMonth")


def check_buttons(phone, fixture):
    open_home(phone)
    phone.await_text("Post 1")
    fixture.asked.clear()
    phone.bring_up("Post 1")
    phone.tap(phone.below("Post 1", "post_upvote"))
    fixture.await_request("Voting", "post/like", post_id=1001, score=1)
    phone.tap(phone.below("Post 1", "post_save"))
    fixture.await_request("Saving", "post/save", post_id=1001, save=True)
    score = phone.below("Post 1", "post_score").get("text")
    assert score == "3", f"After the vote the score is {score}"
    phone.bring_up("Post 4")
    phone.tap(phone.below("Post 4", "post_downvote"))
    fixture.await_request("Voting against it", "post/like", post_id=1004, score=-1)


def check_account_lists(phone, fixture):
    for name, list_name, shown in (("Saved", "saved_only", "Post 1"), ("Upvoted", "liked_only", "Post 1"), ("Downvoted", "disliked_only", "Post 4")):
        open_home(phone)
        fixture.asked.clear()
        open_from_drawer(phone, name)
        fixture.await_request(name, "post/list", **{list_name: "true"}, show_read="true", show_hidden="true")
        phone.await_text(shown)
        found = [text for text in phone.texts() if is_post(text)]
        assert found == [shown], f"{name} shows {found}"
        open_tab(phone, "Comments")
        fixture.await_request(f"{name} comments", "comment/list", **{list_name: "true"})


def check_reading(phone, fixture):
    open_home(phone)
    phone.await_text("Tea in the garden")
    fixture.asked.clear()
    phone.element("Tea in the garden", tap=True)
    phone.await_text("Tea comment 1")
    fixture.await_request("Reading a post", "post/mark_as_read", post_ids=[21], read=True)
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_text("Tea in the garden")
    phone.menu("More Options")
    phone.element("Hide Read Posts", tap=True)
    phone.await_text("Tea in the garden", gone=True)
    phone.bring_up("Post 5")
    print("A post that was opened counts as read, and read posts can be hidden.", flush=True)


def check_hiding(phone, fixture):
    def swipe_away(title):
        left, top, right, bottom = bounds(phone.bring_up(title))
        phone.adb("shell", "input", "swipe", str(right * 9 // 10), str((top + bottom) // 2), "20", str((top + bottom) // 2), "300")
    with phone.preferences(enable_swipe_action=True, swipe_left_action="2"), phone.patient_messages():
        open_home(phone)
        fixture.asked.clear()
        swipe_away("Post 5")
        fixture.await_request("Hiding", "post/hide", post_ids=[1005], hide=True)
        phone.element("Undo", tap=True)
        fixture.await_request("Showing it again", "post/hide", post_ids=[1005], hide=False)
        phone.await_text("Post 5")
        swipe_away("Post 5")
        phone.await_text("Post 5", gone=True)
        phone.swipe((0.5, 0.4), (0.5, 0.7))
        open_from_drawer(phone, "Hidden")
        phone.element("Post 5", tap=True)
        phone.await_text("Tea comment 1")
        phone.menu("More Options")
        phone.element("Unhide Post", tap=True)
        fixture.await_request("Showing it again on its own screen", "post/hide", post_ids=[1005], hide=False)
        phone.await_text("Post unhidden")
        phone.adb("shell", "input", "keyevent", "4")
        phone.await_text("Hidden posts")
        phone.await_text("Post 5", gone=True)
        phone.adb("shell", "input", "keyevent", "4")
        phone.bring_up("Post 5")
    print("Posts can be hidden, and they come back to where they were.", flush=True)


def check_position(phone, fixture):
    """The list stays where it is when it looks different."""
    open_home(phone)
    phone.await_text("Post 1")
    for _ in range(3):
        phone.swipe((0.5, 0.8), (0.5, 0.3), 300)
    # A short move back brings the toolbar with its menu.
    phone.swipe((0.5, 0.4), (0.5, 0.55), 600)
    before = [text for text in phone.texts() if is_post(text)]
    fixture.asked.clear()
    for layout in ("Compact Layout", "Card Layout"):
        phone.menu("Change Post Layout")
        phone.element(layout, tap=True)
        found = [text for text in phone.texts() if is_post(text)]
        assert set(before[:2]) & set(found), f"{layout} shows {found} instead of {before}"
    with phone.landscape():
        found = [text for text in phone.texts() if is_post(text)]
        assert set(before) & set(found), f"Turned, the list shows {found} instead of {before}"
    found = [text for text in phone.texts() if is_post(text)]
    assert set(before) & set(found), f"Turned back, the list shows {found} instead of {before}"
    assert not fixture.asked_for("post/list", page_cursor=None), "The list was loaded again"


def check_swiping_on(phone, fixture):
    """The post screen goes on beyond the posts that the list has loaded."""
    open_home(phone)
    phone.await_text("Post 1")
    open_tab(phone, "All")
    sort_by(phone, "New")
    phone.await_text("Post 2")
    phone.element("Post 2", tap=True)
    phone.await_text("Tea comment 1")

    def shown_post():
        return next(int(text[5:]) for text in phone.texts() if re.fullmatch(r"Post \d+", text))

    def await_post(number):
        deadline = time.monotonic() + 10
        while (shown := shown_post()) != number:
            assert time.monotonic() < deadline, f"The screen shows post {shown} instead of {number}"
            time.sleep(0.5)
    phone.swipe((0.9, 0.5), (0.1, 0.5), 150)
    await_post(3)
    phone.swipe((0.1, 0.5), (0.9, 0.5), 150)
    await_post(2)
    fixture.asked.clear()
    width, height = map(int, re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1])
    swipe = f"input swipe {width * 9 // 10} {height // 2} {width // 10} {height // 2} 120"
    for _ in range(4):
        phone.adb("shell", f"for i in 1 2 3 4 5 6 7 8 9 10; do {swipe}; sleep 0.6; done")
    before = shown_post()
    assert before > 30, f"40 swipes led to post {before}"
    fixture.await_request("More posts", "post/list", type_="All", sort="New")
    phone.swipe((0.9, 0.5), (0.1, 0.5), 150)
    await_post(before + 1)
    print(f"Swiping goes from post to post, here up to {before + 1}.", flush=True)


def check_failure(phone, fixture):
    fixture.failures = 1
    open_home(phone)
    phone.await_text("Tap to retry")
    phone.element("fetch_post_info_linear_layout_post_fragment", tap=True)
    phone.await_text("Post 1")
    fixture.failures = 1
    with phone.patient_messages():
        phone.menu("Refresh")
        phone.await_text("Retry")
        assert "Post 1" in phone.texts(), "The posts that were there are gone after a failure"
        fixture.asked.clear()
        phone.element("Retry", tap=True)
        fixture.await_request("Trying again", "post/list", type_="Subscribed")
    print("After a failure the list can be loaded again.", flush=True)


def check_marks(phone, fixture):
    """Where there are posts of all communities, a heart can show which of them the user follows."""
    with phone.preferences(mark_followed_communities=True):
        open_home(phone)
        phone.element("post_title")
        assert not any("♥" in text for text in phone.texts()), "The hearts are in the feed of the followed communities, too"
        open_tab(phone, "All")
        phone.await_text("♥")
        places = phone.read_list(lambda text: "@" in text and "♥" in text or text.startswith("Tea garden"), screens=4)
        assert places and all("♥" not in text for text in places if text.startswith("Tea garden")), f"The marked communities are {places}"
        assert any(text.startswith("Linux lovers@") for text in places), f"The marked communities are {places}"
    print("Followed communities have a mark among all others.", flush=True)


def check_account_order(phone, fixture):
    """The feeds start in the order that the account has chosen, until the user chooses another one here."""
    fixture.choices[1]["default_sort_type"] = "New"
    try:
        phone.clear_data()
        phone.sign_in("tester", fixture.origin)
        time.sleep(4)
        fixture.asked.clear()
        open_home(phone)
        fixture.await_request("The account's order", "post/list", type_="Subscribed", sort="New")
        sort_by(phone, "Hot")
        fixture.await_request("The user's order", "post/list", type_="Subscribed", sort="Hot")
        fixture.asked.clear()
        open_home(phone)
        fixture.await_request("The user's order again", "post/list", type_="Subscribed", sort="Hot")
        open_tab(phone, "All")
        fixture.await_request("The other feeds", "post/list", type_="All", sort="New")
    finally:
        fixture.choices[1].clear()
    print("Feeds start in the order of the account.", flush=True)


def check_no_subscriptions(phone, fixture):
    """The app starts where there is something to see."""
    followed, fixture.followed[1] = fixture.followed[1], []
    try:
        phone.clear_data()
        phone.sign_in("tester", fixture.origin)
        time.sleep(4)
        fixture.asked.clear()
        phone.restart("MainActivity")
        phone.await_text("Tea in the garden")
        fixture.await_request("The local posts", "post/list", type_="Local")
        open_tab(phone, "Subscribed")
        phone.element("You do not follow any communities yet. Tap to find some whose posts you want to see here.", tap=True)
        phone.await_activity("CommunityBrowserActivity")
        phone.await_text("linux@other.test")
        phone.tap_beside("linux@other.test", "subscribe_image_view_item_subreddit_listing")
        fixture.await_request("Following", "community/follow", community_id=3, follow=True)
        phone.await_description("linux@other.test", "subscribe_image_view_item_subreddit_listing", "Unsubscribe")
        fixture.asked.clear()
        phone.adb("shell", "input", "keyevent", "4")
        fixture.await_request("The followed posts", "post/list", type_="Subscribed")
        phone.await_text("You do not follow any communities yet", gone=True)
        phone.await_text("Linux lovers@other.test")
    finally:
        fixture.followed[1] = followed
    print("Without subscriptions, the app starts with the local posts and helps to find communities.", flush=True)


def check_signed_out(phone, fixture):
    """Without an account the app puts the feed of the followed communities together by itself."""
    phone.clear_data()
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/")
    open_home(phone)
    open_tab(phone, "Subscribed")
    phone.await_text("You do not follow any communities yet")
    for name in ("linux@other.test", "teagarden@other.test"):
        phone.start("ViewSubredditDetailActivity", "--es", "ECFNK", name)
        phone.await_text(name)
        phone.element("Subscribe", tap=True)
        phone.await_text("Unsubscribe")
    open_home(phone)
    phone.menu("Refresh")
    phone.await_text("Post 2")
    shown = phone.read_list(is_post)
    assert shown == titles(fixture, LINUX, TEA), f"The feed of two communities shows {shown}"
    assert all(request["account"] is None for request in fixture.asked_for("post/list")[-5:])
    print(f"The feed of two communities has all {len(shown)} posts in order.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        fixture.add_posts(70)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            with phone.preferences(swipe_between_posts=True):
                run_steps(args, (phone, fixture), check_paging, check_order, check_buttons, check_account_lists, check_reading,
                          check_hiding, check_position, check_swiping_on, check_failure, check_marks, check_account_order,
                          check_no_subscriptions, check_signed_out)


if __name__ == "__main__":
    main()
