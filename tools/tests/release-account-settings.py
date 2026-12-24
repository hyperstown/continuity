#!/usr/bin/env python3
"""Check what belongs to an account whose shown name differs from its name: settings, own comments, subscriptions,
favorites and home tabs. Also count the requests that the app sends when it starts."""

import collections
import time

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19150
WARNING = "This post contains sensitive content."


def check_start(phone, fixture):
    """One request brings the profile, the subscriptions and the blocks. The rest of a start is the feed and the inbox."""
    phone.adb("shell", "am", "force-stop", phone.app)
    fixture.asked.clear()
    phone.start("MainActivity")
    phone.await_text("Tea in the garden")
    time.sleep(6)
    # With a network, the background work may look for news now. It only asks for what is unread.
    asked = collections.Counter(request["path"].removeprefix("/api/v3/") for request in fixture.asked
                                if request["parameters"].get("unread_only") != "true")
    extra = {path: count for path, count in asked.items() if path not in ("post/list", "site", "user/unread_count")}
    assert not extra and asked["site"] <= 1 and asked["user/unread_count"] <= 1 and asked["post/list"] <= 2, f"Requests at the start: {dict(asked)}"
    print(f"A start sends {sum(asked.values())} requests: {dict(asked)}", flush=True)


def check_sensitive_content(phone, fixture):
    """The setting is stored for the account, and every screen has to look for it under the same name."""
    phone.start("ViewPostDetailActivity", "--ei", "EPI", "23")
    phone.await_text(WARNING)
    phone.open_setting("NSFW", "Enable NSFW")
    phone.start("ViewPostDetailActivity", "--ei", "EPI", "23")
    phone.await_text("Sensitive tea")
    assert WARNING not in phone.texts(), "The app hides sensitive content though the account wants to see it"
    print("Sensitive content is shown once the account wants to see it.", flush=True)


def check_own_comment(phone, fixture):
    phone.start("ViewPostDetailActivity", "--ei", "EPI", "21")
    phone.scroll_to("Tea comment 1")
    phone.tap_beside("Tea comment 1", "comment_more")
    phone.await_text("Share")
    found = phone.texts()
    assert "Edit" in found and "Delete" in found, f"The own comment cannot be changed: {found}"
    phone.adb("shell", "input", "keyevent", "4")
    phone.tap_beside("Tea comment 2", "comment_more")
    phone.await_text("Share")
    found = phone.texts()
    assert "Edit" not in found and "Report Comment" in found, f"The menu of someone else's comment: {found}"
    phone.adb("shell", "input", "keyevent", "4")
    print("Only the own comment can be edited and deleted.", flush=True)


def check_subscriptions(phone, fixture):
    phone.start("SubscribedThingListingActivity")
    phone.await_text("Linux lovers")
    phone.tap_beside("Linux lovers", "button_item_thing")
    phone.await_description("Linux lovers", "button_item_thing", "Remove from favorites")
    # Signing in again to the same account must not lose what only this device knows.
    phone.sign_in("tester", fixture.origin)
    time.sleep(4)
    phone.start("SubscribedThingListingActivity")
    phone.await_text("Linux lovers")
    phone.await_description("Linux lovers", "button_item_thing", "Remove from favorites")
    phone.await_description("Sample talk", "button_item_thing", "Add to favorites")
    # A community that was joined elsewhere arrives with a refresh.
    fixture.followed[1].append(4)
    phone.swipe((0.5, 0.4), (0.5, 0.8))
    phone.await_text("Tea garden")
    print("Subscriptions follow the instance, and favorites outlast signing in again.", flush=True)


def check_home_tabs(phone, fixture):
    phone.open_setting("Interface", "Customize Tabs in Main Page", "Show Subscribed Communities")
    phone.adb("shell", "am", "force-stop", phone.app)
    phone.start("MainActivity")
    phone.await_text("Tea in the garden")
    for _ in range(5):
        if "LINUX LOVERS" in (text.upper() for text in phone.texts()):
            break
        phone.swipe((0.9, 0.12), (0.2, 0.12))
    fixture.asked.clear()
    label = next(text for text in phone.texts() if text.upper() == "LINUX LOVERS")
    phone.element(label, tap=True)
    fixture.await_request("The tab of a subscribed community", "post/list", community_name="linux@other.test")
    print("The home tab of a community asks for it by its full name.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, ForumFixture(GUEST_PORT), GUEST_PORT) as fixture:
            phone.sign_in("tester", fixture.origin)
            time.sleep(5)
            run_steps(args, (phone, fixture), check_start, check_sensitive_content, check_own_comment, check_subscriptions,
                      check_home_tabs)
    

if __name__ == "__main__":
    main()
