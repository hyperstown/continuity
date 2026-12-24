#!/usr/bin/env python3
"""Check the filters for posts and comments: making, changing, renaming and deleting them, where they apply, adding to them from
the menus of posts and comments, that they work at once, and conditions that are only for one look at a feed. The steps build on
one another."""

import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19159


def add_posts(fixture):
    fan, second = fixture.fan, fixture.second
    fixture.posts = [fixture.post(31, "Green tea", fan, 2), fixture.post(32, "Black coffee", second, 3),
                     fixture.post(33, "A page", second, 3, url="https://www.example.org/page"), fixture.post(34, "White milk", second, 2)]
    fixture.discuss(31, ("201", "Too hot", fan), ("201.202", "Just right", second), ("203", "Too cold", fan))


def back(phone):
    phone.adb("shell", "input", "keyevent", "4")


def open_home(phone):
    phone.restart("MainActivity")
    phone.element("post_title")


def find(phone, name):
    """Scrolls the form until this field is there as a whole."""
    for direction in ((0.7, 0.45),) * 8 + ((0.4, 0.75),) * 10:
        node = next((node for node in phone.nodes() if node.get("resource-id") == f"{phone.app}:id/{name}"), None)
        if node is not None and bounds(node)[3] < bounds(phone.nodes()[0])[3] * 0.95:
            return node
        phone.swipe((0.5, direction[0]), (0.5, direction[1]), 500)
    raise AssertionError(f"The form has no {name}: {phone.texts()}")


def fill(phone, name, text):
    find(phone, name)
    phone.enter(name, text)


def open_filters(phone, kind="Post Filters"):
    phone.open_setting(kind)
    phone.await_activity("FiltersActivity")


def open_filter(phone, name):
    open_filters(phone)
    phone.element(name, tap=True)
    phone.await_activity("EditFilterActivity")


def save(phone):
    phone.element("Save", tap=True)
    phone.await_activity("EditFilterActivity", active=False)


def add_place(phone, *choices):
    find(phone, "add_place")
    phone.element("add_place", tap=True)
    for choice in choices:
        phone.element(choice, tap=True)


def choose(phone, title, name):
    """Chooses an entry in the menu of a post."""
    phone.tap(phone.above(title, "post_more"))
    phone.await_text("Share")
    for _ in range(5):
        if name in phone.texts():
            return phone.element(name, tap=True)
        phone.swipe((0.5, 0.8), (0.5, 0.4), 300)
    raise AssertionError(f"The menu of {title!r} has no {name!r}: {phone.texts()}")


def check_making(phone, fixture):
    open_filters(phone)
    phone.await_text("You have no filters for posts yet.")
    phone.element("Create post filter", tap=True)
    phone.await_text("Filter 1")
    phone.await_text("Everywhere")
    fill(phone, "excluded_words", "coffee")
    fill(phone, "min_score", "-")
    phone.element("Save", tap=True)
    phone.await_text("This is not a number that can be used.")
    fill(phone, "min_score", "9")
    save(phone)
    phone.await_text("Filter 1")
    phone.await_text("Everywhere")
    open_home(phone)
    phone.await_text("Green tea")
    phone.scroll_to("White milk")
    assert "Black coffee" not in phone.texts(), f"The filter did not leave out a word: {phone.texts()}"
    print("A new filter applies everywhere, and says which number is wrong.", flush=True)


def check_adding(phone, fixture):
    open_home(phone)
    phone.bring_up("A page")
    fixture.asked.clear()
    choose(phone, "A page", "Add to Post Filter")
    phone.await_text("Exclude this domain (www.example.org)")
    assert phone.element("android:id/button1").get("enabled") == "false", "Nothing can be added to a filter"
    phone.element("Exclude this domain (www.example.org)", tap=True)
    phone.element("android:id/button1", tap=True)
    phone.await_text("Choose a Filter")
    phone.element("Filter 1", tap=True)
    find(phone, "excluded_websites")
    phone.await_text("www.example.org")
    find(phone, "excluded_words")
    phone.await_text("coffee")
    save(phone)
    phone.await_activity("MainActivity")
    phone.await_text("A page", gone=True)
    phone.await_text("White milk")
    assert not fixture.asked_for("post/list"), "The feed was loaded again to leave out a post"
    print("A post can be added to a filter, which applies at once.", flush=True)


def check_places(phone, fixture):
    open_filter(phone, "Filter 1")
    phone.await_text("Everywhere")
    phone.tap_beside("Everywhere", "button_item_thing")
    phone.await_text("Everywhere", gone=True)
    add_place(phone, "Community", "Linux lovers")
    phone.await_description("Linux lovers", "button_item_thing", "Deselect")
    phone.element("Save", tap=True)
    phone.await_text("Community: linux@other.test")
    save(phone)
    phone.await_text("Community: linux@other.test")
    open_home(phone)
    phone.await_text("Black coffee")
    phone.restart("ViewSubredditDetailActivity", "--es", "ECFNK", "linux@other.test")
    phone.await_text("linux@other.test")
    time.sleep(4)
    phone.swipe((0.5, 0.7), (0.5, 0.3), 500)
    assert not {"Black coffee", "A page"} & set(phone.texts()), f"In the community, the filter does not apply: {phone.texts()}"

    # Something that includes a place takes its place.
    open_filter(phone, "Filter 1")
    add_place(phone, "All Communities")
    phone.await_text("All Communities")
    phone.await_text("Community: linux@other.test", gone=True)
    back(phone)
    phone.await_text("Discard unsaved changes?")
    phone.element("android:id/button1", tap=True)
    phone.await_text("Community: linux@other.test")
    print("A filter can be for one community.", flush=True)


def check_groups(phone, fixture):
    phone.restart("SubscribedThingListingActivity", "--ez", "ESM", "true")
    phone.element("fab_subscribed_thing_listing_activity", tap=True)
    phone.enter("name", "Drinks")
    phone.element("add_communities", tap=True)
    phone.element("Linux lovers", tap=True)
    phone.await_description("Linux lovers", "button_item_thing", "Deselect")
    phone.element("Save", tap=True)
    phone.await_text("linux@other.test")
    phone.element("Save", tap=True)
    phone.await_text("Drinks")
    phone.element("Drinks", tap=True)
    phone.await_text("Black coffee")

    open_filter(phone, "Filter 1")
    phone.await_text("Community: linux@other.test")
    phone.tap_beside("Community: linux@other.test", "button_item_thing")
    phone.await_text("Community: linux@other.test", gone=True)
    add_place(phone, "Multicommunity", "Drinks")
    phone.await_text("Multicommunity: Drinks")
    save(phone)
    phone.await_text("Multicommunity: Drinks")
    phone.restart("SubscribedThingListingActivity", "--ez", "ESM", "true")
    phone.element("Drinks", tap=True)
    phone.await_activity("GroupActivity")
    time.sleep(4)
    assert "Black coffee" not in phone.texts(), f"In the group, the filter does not apply: {phone.texts()}"
    phone.menu("Delete Multicommunity")
    phone.element("Delete", tap=True, resource_id="android:id/button1")
    phone.await_text("No Multicommunities found")
    open_filters(phone)
    phone.await_text("Filter 1")
    phone.await_text("Applies nowhere")
    print("A filter can be for a group, and forgets it when the group is deleted.", flush=True)


def check_temporary(phone, fixture):
    open_home(phone)
    phone.await_text("Green tea")
    phone.menu("Filter Posts")
    # The menu, which has an entry of the same name as the button, is gone as soon as the new screen is there.
    phone.await_text("Filtered Posts")
    phone.await_text("Green tea")
    phone.element("Filter Posts", tap=True)
    phone.await_activity("EditFilterActivity")
    fill(phone, "excluded_words", "tea")
    assert "Apply to" not in phone.texts(), "Conditions for one feed ask for places"
    phone.element("Use without saving", tap=True)
    phone.await_activity("FilteredPostsActivity")
    phone.await_text("Green tea", gone=True)
    phone.await_text("Black coffee")
    phone.element("Filter Posts", tap=True)
    phone.await_text("tea")
    phone.element("Save", tap=True)
    phone.await_text("Filter 2")
    phone.await_text("Home")
    phone.await_text("tea")
    save(phone)
    phone.await_text("Filtered Posts")
    assert "Green tea" not in phone.texts(), "The feed has lost the conditions that became a filter"
    open_home(phone)
    phone.await_text("Black coffee")
    assert "Green tea" not in phone.texts(), "The saved conditions do not apply"
    print("Conditions can be tried on a feed, and saved for it.", flush=True)


def check_names(phone, fixture):
    open_filter(phone, "Filter 2")
    phone.element("name", tap=True)
    phone.adb("shell", "input", "keyevent", "123")
    phone.adb("shell", "input", "keyevent", "67")
    phone.enter("name", "1")
    phone.element("Save", tap=True)
    phone.await_text("'Filter 1' Already Exists")
    phone.enter("name", "0")
    save(phone)
    phone.await_text("Filter 10")
    phone.await_text("Filter 2", gone=True)
    phone.await_text("Filter 1")
    phone.tap_beside("Filter 10", "button_item_thing")
    phone.await_text("Delete the filter Filter 10?")
    phone.element("android:id/button1", tap=True)
    phone.await_text("Filter 10", gone=True)
    open_home(phone)
    phone.await_text("Green tea")
    print("Filters can be renamed and deleted.", flush=True)


def check_comments(phone, fixture):
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", "31")
    phone.await_text("Too hot")
    phone.tap_beside("Too hot", "comment_more")
    phone.await_text("Share")
    for _ in range(4):
        if "Add author to a comment filter" in phone.texts():
            break
        phone.swipe((0.5, 0.8), (0.5, 0.4), 300)
    fixture.asked.clear()
    # There is none to choose from yet, so this leads to a new one.
    phone.element("Add author to a comment filter", tap=True)
    phone.await_activity("EditFilterActivity")
    phone.await_text("Filter 1")
    phone.await_text("teafan@other.test")
    save(phone)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Too hot", gone=True)
    phone.await_text("Too cold", gone=True)
    assert not fixture.asked_for("comment/list"), "The comments were loaded again to leave out some"
    open_filters(phone, "Comment Filters")
    phone.tap_beside("Filter 1", "button_item_thing")
    phone.await_text("Delete the filter Filter 1?")
    phone.element("android:id/button1", tap=True)
    phone.await_text("You have no filters for comments yet.")
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", "31")
    phone.await_text("Too cold")
    print("Comments disappear as soon as a filter excludes their author.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        add_posts(fixture)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            run_steps(args, (phone, fixture), check_making, check_adding, check_places, check_groups, check_temporary, check_names, check_comments)


if __name__ == "__main__":
    main()
