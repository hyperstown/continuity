#!/usr/bin/env python3
"""Check groups of communities, which only exist on the device: making one, its posts in one order, changing it without losing
communities, adding a community from its own screen, deleting it, and keeping the others when the user signs out."""

import re
import time

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19155
SAMPLE, LINUX, TEA, TEA_AT_HOME = 2, 3, 4, 6


def is_post(text):
    return re.fullmatch(r"Post \d+|Tea in the garden", text) is not None


def posts_of(fixture, *communities):
    """The posts of these communities, the best first. They all have the same score, so the newest is the best."""
    return [post["name"] for post in fixture.posts if post["name"].startswith("Post") and post["community_id"] in communities]


def open_groups(phone):
    phone.restart("SubscribedThingListingActivity", "--ez", "ESM", "true")


def open_group(phone, name):
    open_groups(phone)
    phone.await_text(name)
    phone.element(name, tap=True)


def search_for(phone, words, full_name):
    """Picks a community that the account does not follow."""
    phone.element("Search for other communities", tap=True)
    phone.element("search_edit_text_search_activity", tap=True)
    phone.adb("shell", "input", "text", words)
    phone.await_text(full_name)
    phone.element(full_name, tap=True)
    phone.await_text("Select Communities")


def check_making(phone, fixture):
    open_groups(phone)
    phone.await_text("No Multicommunities found")
    phone.element("fab_subscribed_thing_listing_activity", tap=True)
    phone.element("Save", tap=True)
    phone.await_text("Where is the name?")
    phone.enter("name", "Drinks")
    phone.element("add_communities", tap=True)
    phone.await_text("Linux lovers")
    phone.element("Linux lovers", tap=True)
    phone.await_description("Linux lovers", "button_item_thing", "Deselect")
    search_for(phone, "teagar", "teagarden@other.test")
    phone.await_description("teagarden@other.test", "button_item_thing", "Deselect")
    phone.await_description("Linux lovers", "button_item_thing", "Deselect")
    phone.element("Save", tap=True)
    phone.await_text("linux@other.test")
    phone.await_text("teagarden@other.test")
    phone.element("Save", tap=True)
    phone.await_text("Drinks")
    print("A group can be made of followed and of other communities.", flush=True)


def check_posts(phone, fixture):
    fixture.asked.clear()
    open_group(phone, "Drinks")
    phone.await_text("Post 1")
    for name in ("linux@other.test", "teagarden@other.test"):
        fixture.await_request("The posts of a community", "post/list", community_name=name, sort="Hot")
    shown = phone.read_list(is_post)
    assert shown == posts_of(fixture, LINUX, TEA), f"The group shows {shown}"
    print(f"A group shows all {len(shown)} posts of its communities in one order.", flush=True)


def check_changing(phone, fixture):
    """Saving without opening the list of communities once emptied the group."""
    open_group(phone, "Drinks")
    phone.menu("Edit Multicommunity")
    phone.await_text("teagarden@other.test")
    phone.enter("description", "Tea")
    phone.element("Save", tap=True)
    phone.await_activity("GroupActivity")
    phone.await_text("Post 1")
    phone.menu("Edit Multicommunity")
    phone.await_text("linux@other.test")
    phone.tap_beside("linux@other.test", "button_item_thing")
    phone.await_text("linux@other.test", gone=True)
    # Leaving asks first, as something would be lost.
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_text("Discard unsaved changes?")
    phone.element("Cancel", tap=True)
    phone.element("add_communities", tap=True)
    phone.element("Sample talk", tap=True)
    phone.element("Save", tap=True)
    phone.await_text("sample@")
    fixture.asked.clear()
    phone.element("Save", tap=True)
    phone.await_activity("GroupActivity")
    phone.await_text("Post 4")
    shown = phone.read_list(is_post, screens=3)
    expected = posts_of(fixture, SAMPLE, TEA)
    assert shown == expected[:len(shown)], f"The changed group shows {shown}"
    assert not fixture.asked_for("post/list", community_name="linux@other.test")
    print("Changing a group keeps the communities, and its posts follow the change.", flush=True)


def check_adding(phone, fixture):
    phone.start("ViewSubredditDetailActivity", "--es", "ECFNK", "linux@other.test")
    phone.await_text("linux@other.test")
    with phone.patient_messages():
        phone.menu("Add to multicommunity")
        phone.await_text("Drinks")
        phone.element("Drinks", tap=True)
        phone.await_text("linux@other.test is added to multicommunity Drinks")
    open_group(phone, "Drinks")
    phone.await_text("Post 1")
    print("A community can be added on its own screen.", flush=True)


def check_account(phone, fixture):
    """A group is only on the device, so signing out must not take it away."""
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/")
    phone.restart("MainActivity")
    for name in ("Open navigation drawer", "tester@" + fixture.host, "Log out"):
        phone.element(name, tap=True)
        time.sleep(1)
    phone.await_text("You do not follow any communities yet")
    open_groups(phone)
    phone.await_text("No Multicommunities found")
    phone.sign_in("tester", fixture.origin)
    time.sleep(3)
    open_group(phone, "Drinks")
    phone.await_text("Post 1")
    print("The groups of an account are there again when it signs in.", flush=True)


def check_deleting(phone, fixture):
    open_group(phone, "Drinks")
    phone.menu("Delete Multicommunity")
    # The question has the same title as its button.
    phone.element("Delete", tap=True, resource_id="android:id/button1")
    phone.await_text("No Multicommunities found")
    print("A group can be deleted, and its screen closes.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        fixture.add_posts(70)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            run_steps(args, (phone, fixture), check_making, check_posts, check_changing, check_adding, check_account, check_deleting)


if __name__ == "__main__":
    main()
