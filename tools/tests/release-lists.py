#!/usr/bin/env python3
"""Check the screens around the feed: blocks, their undo and blocking by name, an instance's details and those that it knows, a
profile, picking a community for a post, the community browser, and the own comments in a list."""

import re
import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19152


def check_blocks(phone, fixture):
    phone.start("BlockedThingListingActivity")
    phone.element("Users", tap=True)
    phone.await_text("bob@remote.test")
    phone.tap_beside("bob@remote.test", "button_item_thing")
    fixture.await_request("Unblocking", "user/block", person_id=7, block=False)
    phone.element("Undo", tap=True, timeout=8)
    fixture.await_request("Undoing", "user/block", person_id=7, block=True)
    phone.await_text("bob@remote.test")
    phone.element("Instances", tap=True)
    phone.await_text("loud.test")
    phone.tap_beside("loud.test", "button_item_thing")
    fixture.await_request("Unblocking an instance", "site/block", instance_id=5, block=False)
    phone.await_text("loud.test", gone=True)
    print("Blocks can be removed and brought back.", flush=True)


def check_instance(phone, fixture):
    phone.start("InstanceInfoActivity")
    phone.await_text("About this instance")
    phone.start("InstanceInfoActivity", "--es", "instance_info_domain", "nowhere.invalid", "--ei", "instance_info_id", "9")
    phone.await_text("The instance could not be reached")
    print("An instance shows its details, or why it cannot.", flush=True)


def check_numbers(phone, fixture):
    """On a phone of the usual width, the numbers of a large community and a large instance are whole, and beside each other."""
    fixture.large = {"subscribers": 1234567, "users_active_month": 23456, "posts": 345678, "comments": 10123456, "users": 189012, "communities": 12345}
    numbers = ["23,456 Active Users", "345,678 Posts", "10,123,456 Comments"]
    with phone.width(360) as screen:
        for wanted, *page in (["1,234,567 Subscribers"] + numbers, "ViewSubredditDetailActivity", "--es", "ECFNK", "linux@other.test"), \
                (["189,012 Users", "12,345 Communities"] + numbers, "InstanceInfoActivity"):
            phone.restart(*page)
            phone.await_text(wanted[-1])
            boxes = [bounds(phone.element(text)) for text in wanted]
            assert all(0 < left < right <= screen for left, _, right, _ in boxes), f"{page[0]}: a number is cut off: {boxes}"
            assert not any(a is not b and a[0] < b[2] and b[0] < a[2] and a[1] < b[3] and b[1] < a[3] for a in boxes for b in boxes), \
                f"{page[0]}: a number covers another: {boxes}"
        phone.restart("CommunityBrowserActivity")
        phone.await_text("1,234,567 subscribers · 23,456 active this month")
    fixture.large = {}
    print("The numbers of communities and instances are whole.", flush=True)


def pick(phone, words, name):
    """Looks for something by its name, and takes a suggestion."""
    phone.element("query", tap=True)
    phone.adb("shell", "input", "text", words)
    phone.element(name, tap=True)


def search_list(phone, text):
    phone.element("action_search_thing_list_activity", tap=True)
    time.sleep(1)
    phone.adb("shell", "input", "text", text)


def check_other_instances(phone, fixture):
    """The page about the own instance leads to those that it knows."""
    phone.start("InstanceInfoActivity")
    phone.await_text("About this instance")
    phone.menu("Linked Instances")
    phone.await_text("other.test")
    found = phone.texts()
    assert "loud.test" in found and "lemmy 0.19.21" in found and "cut-off.test" not in found, f"The linked instances are {found}"
    search_list(phone, "OTH")
    phone.await_text("loud.test", gone=True)
    phone.element("other.test", tap=True)
    phone.await_activity("InstanceInfoActivity")
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_activity("LinkedInstancesActivity")
    phone.element("Blocked", tap=True)
    phone.element("Navigate up", tap=True)  # Ends the search.
    phone.await_text("cut-off.test")
    print("The instances that the own one knows and those that it blocks are listed.", flush=True)


def check_blocking_by_name(phone, fixture):
    """Whatever the user wants to block can be found from the list of what they have blocked already."""
    phone.restart("BlockedThingListingActivity")
    phone.element("Block Community", tap=True)
    pick(phone, "teagar", "teagarden@other.test")
    phone.element("Yes", tap=True)
    fixture.await_request("Blocking a community", "community/block", community_id=4, block=True)
    phone.await_text("Tea garden")
    phone.element("Users", tap=True)
    phone.element("Block User", tap=True)
    pick(phone, "teaf", "teafan@other.test")
    phone.element("Yes", tap=True)
    fixture.await_request("Blocking a person", "user/block", person_id=8, block=True)
    phone.await_text("teafan@other.test")
    phone.element("Instances", tap=True)
    phone.element("Block Instance", tap=True)
    phone.await_activity("LinkedInstancesActivity")
    assert "Blocked" not in phone.texts(), "Instances that are cut off are offered, too"
    phone.element("other.test", tap=True)
    phone.await_text("You will not see posts in its communities.")
    phone.element("Yes", tap=True)
    fixture.await_request("Blocking an instance", "site/block", instance_id=11, block=True)
    phone.await_text("other.test")
    print("Communities, people and instances can be blocked by their names.", flush=True)


def check_profile(phone, fixture):
    fixture.fan["matrix_user_id"] = "@teafan:other.test"
    fixture.moderated[8] = [4]
    phone.restart("ViewUserDetailActivity", "--es", "EQUNK", "teafan@other.test", behind="MainActivity")
    phone.await_text("Likes tea")
    found = phone.texts()
    assert "teafan@other.test" in found and any("Bot" in text for text in found) and any("Joined" in text for text in found), f"The profile shows {found}"
    phone.menu("Moderated Communities")
    phone.await_text("teagarden@other.test")
    phone.adb("shell", "input", "keyevent", "4")
    phone.element("More options", tap=True)
    phone.await_text("Send Secure Message on Matrix")
    phone.adb("shell", "input", "keyevent", "4")
    fixture.asked.clear()
    phone.menu("Block User")
    phone.element("Yes", tap=True)
    fixture.await_request("Blocking", "user/block", person_id=8, block=True)
    phone.menu("Unblock User")
    fixture.await_request("Unblocking", "user/block", person_id=8, block=False)
    with phone.landscape():
        phone.await_text("teafan@other.test")
        if "Likes tea" not in phone.texts():
            # Beside the system's bars, it is below the edge.
            phone.swipe((0.5, 0.8), (0.5, 0.4))
        phone.await_text("Likes tea")
    print("A profile shows its biography and what the person moderates, blocks and turns.", flush=True)


def check_picking(phone, fixture):
    """The post has to go to the picked community, though a local one has a similar name."""
    phone.start("ComposePostActivity")
    phone.element("Choose a community", tap=True)
    phone.await_text("Linux lovers")
    phone.element("Linux lovers", tap=True)
    phone.await_text("linux@other.test")
    print("A community is picked by its full name.", flush=True)


def check_browser(phone, fixture):
    # The one in which a community was picked may still be closing.
    phone.restart("CommunityBrowserActivity")
    phone.await_text("teagarden@other.test")
    phone.tap_beside("teagarden@other.test", "subscribe_image_view_item_subreddit_listing")
    fixture.await_request("Subscribing", "community/follow", community_id=4, follow=True)
    phone.await_description("teagarden@other.test", "subscribe_image_view_item_subreddit_listing", "Unsubscribe")
    print("Communities can be browsed and joined.", flush=True)


def check_own_comment(phone, fixture):
    phone.start("ViewUserDetailActivity", "--es", "EQUNK", f"tester@{fixture.host}")
    phone.element("Comments", tap=True)
    phone.await_text("Tea comment 1")
    phone.tap_beside("Tea comment 1", "comment_more")
    phone.element("Delete", tap=True)
    phone.await_text("Are you sure?")
    phone.element("Delete", tap=True)
    fixture.await_request("Deleting", "comment/delete", comment_id=101, deleted=True)
    time.sleep(2)
    phone.element("comment_more", tap=True)
    phone.element("Restore", tap=True)
    fixture.await_request("Restoring", "comment/delete", comment_id=101, deleted=False)
    phone.await_text("Tea comment 1")
    print("An own comment can be deleted and restored in a list.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, ForumFixture(GUEST_PORT), GUEST_PORT) as fixture:
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            run_steps(args, (phone, fixture), check_blocks, check_instance, check_numbers, check_other_instances, check_profile, check_picking,
                      check_browser, check_own_comment, check_blocking_by_name)


if __name__ == "__main__":
    main()
