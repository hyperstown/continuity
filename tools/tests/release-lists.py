#!/usr/bin/env python3
"""Check the screens around the feed: blocks and their undo, an instance's details, a profile, picking a community for a
post, the community browser, and the own comments in a list."""

import time

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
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


def check_profile(phone, fixture):
    phone.start("ViewUserDetailActivity", "--es", "EQUNK", "teafan@other.test")
    phone.await_text("Likes tea")
    found = phone.texts()
    assert "teafan@other.test" in found and any("Bot" in text for text in found) and any("Joined" in text for text in found), f"The profile shows {found}"
    fixture.asked.clear()
    phone.menu("Block User")
    phone.element("Yes", tap=True)
    fixture.await_request("Blocking", "user/block", person_id=8, block=True)
    phone.menu("Unblock User")
    fixture.await_request("Unblocking", "user/block", person_id=8, block=False)
    phone.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    try:
        phone.adb("shell", "settings", "put", "system", "user_rotation", "1")
        time.sleep(3)
        phone.await_text("Likes tea")
    finally:
        phone.adb("shell", "settings", "put", "system", "user_rotation", "0")
    print("A profile shows its biography, blocks and turns.", flush=True)


def check_picking(phone, fixture):
    """The post has to go to the picked community, though a local one has a similar name."""
    phone.start("PostTextActivity")
    phone.element("Choose a community", tap=True)
    phone.await_text("Linux lovers")
    phone.element("Linux lovers", tap=True)
    phone.await_text("linux@other.test")
    print("A community is picked by its full name.", flush=True)


def check_browser(phone, fixture):
    phone.start("CommunityBrowserActivity")
    phone.await_text("teagarden@other.test")
    phone.tap_beside("teagarden@other.test", "subscribe_image_view_item_subreddit_listing")
    fixture.await_request("Subscribing", "community/follow", community_id=4, follow=True)
    phone.await_description("teagarden@other.test", "subscribe_image_view_item_subreddit_listing", "Unsubscribe")
    print("Communities can be browsed and joined.", flush=True)


def check_own_comment(phone, fixture):
    phone.start("ViewUserDetailActivity", "--es", "EQUNK", f"tester@{fixture.host}")
    phone.element("Comments", tap=True)
    phone.await_text("Tea comment 1")
    phone.tap_beside("Tea comment 1", "more_button_item_post_comment")
    phone.element("Delete", tap=True)
    phone.await_text("Are you sure?")
    phone.element("Delete", tap=True)
    fixture.await_request("Deleting", "comment/delete", comment_id=101, deleted=True)
    time.sleep(2)
    phone.element("more_button_item_post_comment", tap=True)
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
            run_steps(args, (phone, fixture), check_blocks, check_instance, check_profile, check_picking, check_browser,
                      check_own_comment)
    

if __name__ == "__main__":
    main()
