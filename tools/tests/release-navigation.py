#!/usr/bin/env python3
"""Check the ways through the app: the drawer with its sections and accounts, the tabs of the main page, the round button,
the bar at the bottom, which is a rail on wide screens, and choosing another instance without an account."""

import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19156
DRAWER = "Open navigation drawer"


def open_home(phone, restart=False):
    if restart:
        phone.stop()
    phone.start("MainActivity", "--activity-clear-top", "--activity-single-top")
    phone.await_activity("MainActivity")


def list_tabs(phone):
    """The titles of the tabs, which are just below the toolbar."""
    found = phone.nodes()
    row = next(bounds(node) for node in found if node.get("resource-id", "").endswith("/tab_layout"))
    return [node.get("text") for node in found if node.get("text") and row[1] <= bounds(node)[1] and bounds(node)[3] <= row[3]]


def check_drawer(phone, fixture):
    open_home(phone, restart=True)
    phone.await_text("Post 1")
    phone.element(DRAWER, tap=True)
    phone.await_text("Shown Name")
    names = ("tester@" + fixture.host, "Account", "Profile", "Subscriptions", "Inbox", "Multicommunities", "Saved", "Upvoted", "Downvoted", "Hidden", "Uploads")
    found = phone.texts()
    if names[-1] not in found:
        # A small screen
        phone.swipe((0.3, 0.75), (0.3, 0.4))
        found += phone.texts()
        phone.swipe((0.3, 0.4), (0.3, 0.75))
    for name in names:
        assert name in found, f"{name} is missing in the drawer: {found}"
    phone.element("Account", tap=True)
    phone.await_text("Profile", gone=True)
    # The rows below move up while the section folds.
    for name in ("Lemmy", "Instance Info", "Blocks", "Preferences", "Dark Theme", "Enable NSFW", "Settings"):
        phone.element(name)
    phone.swipe((0.3, 0.75), (0.3, 0.4))
    phone.element("Linux lovers")
    phone.element("Sample talk")
    phone.swipe((0.3, 0.4), (0.3, 0.75))
    phone.element("Account", tap=True)
    phone.await_text("Profile")
    phone.element("Profile", tap=True)
    phone.await_activity("ViewUserDetailActivity")
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_activity("MainActivity")
    assert "Shown Name" not in phone.texts(), "The drawer is still open"
    phone.element(DRAWER, tap=True)
    phone.element("Account", tap=True)
    phone.await_text("Multicommunities", gone=True)
    phone.scroll_to("Linux lovers")
    phone.element("Linux lovers", tap=True)
    phone.await_activity("ViewSubredditDetailActivity")
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_activity("MainActivity")
    # The drawer stays open for the next community.
    phone.await_text("Shown Name")
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_text("Shown Name", gone=True)
    phone.await_activity("MainActivity")
    print("The drawer has its sections, folds them and leads to the pages.", flush=True)


def check_accounts(phone, fixture):
    # This account follows nobody, so it starts with "Local".
    phone.sign_in("second", fixture.origin)
    open_home(phone)
    phone.await_text("Post 3")
    phone.element(DRAWER, tap=True)
    phone.element("second@" + fixture.host, tap=True)
    phone.await_text("Log out")
    found = phone.texts()
    assert "Add an account" in found and "Anonymous" in found and "Profile" not in found, f"The accounts: {found}"
    fixture.asked.clear()
    phone.element("tester@" + fixture.host, tap=True)
    phone.await_text("Post 1")
    assert all(request["account"] == "tester" for request in fixture.asked_for("post/list")), "The feed belongs to the wrong account"
    phone.element(DRAWER, tap=True)
    phone.await_text("Shown Name")
    print("Another account is one tap away.", flush=True)


def check_tabs(phone, fixture):
    open_home(phone, restart=True)
    phone.await_text("Post 1")
    assert [name.upper() for name in list_tabs(phone)] == ["SUBSCRIBED", "LOCAL", "ALL"], f"The tabs are {list_tabs(phone)}"
    phone.open_setting("Interface", "Customize Tabs in Main Page")
    # The second tab becomes one for a community.
    phone.scroll_to("Tab 2")
    phone.tap([node for node in phone.nodes() if node.get("text") == "Type"][1])
    phone.element("Community", tap=True)
    phone.await_text("Linux lovers")
    phone.element("Linux lovers", tap=True)
    phone.await_text("linux@other.test")
    open_home(phone)
    phone.await_text("Post 1")
    names = list_tabs(phone)
    assert [name.upper() for name in names] == ["SUBSCRIBED", "LINUX", "ALL"], f"With a community, the tabs are {names}"
    fixture.asked.clear()
    phone.element(names[1], tap=True)
    fixture.await_request("The tab of the community", "post/list", community_name="linux@other.test")
    with phone.landscape():
        phone.await_text("Post 1")
        assert "Post 4" not in phone.texts(), "Turning the screen went to another tab"
    phone.await_text("Post 1")
    phone.open_setting("Interface", "Customize Tabs in Main Page")
    phone.element("Tab Count", tap=True)
    phone.element("2", tap=True)
    phone.element("Show Tab Names", tap=True)
    open_home(phone)
    phone.await_text("Post 1")
    assert "LINUX" not in [text.upper() for text in phone.texts()], "The names of the tabs are still there"
    phone.open_setting("Interface", "Customize Tabs in Main Page", "Show Tab Names")
    open_home(phone)
    phone.await_text("Post 1")
    assert [name.upper() for name in list_tabs(phone)] == ["SUBSCRIBED", "LINUX"], f"Two tabs are left, and they are {list_tabs(phone)}"
    print("The tabs of the main page can be chosen.", flush=True)


def open_form(phone):
    """The button for a new post asks for its type first."""
    phone.element("Submit Post", tap=True)
    phone.element("Text", tap=True)
    phone.await_activity("ComposePostActivity")
    phone.element("Navigate up", tap=True)
    phone.await_activity("MainActivity")


def check_round_button(phone, fixture):
    open_home(phone, restart=True)
    phone.await_text("Post 1")
    open_form(phone)
    left, top, right, bottom = bounds(next(node for node in phone.nodes() if node.get("content-desc") == "Submit Post"))
    phone.adb("shell", "input", "swipe", *(str((left + right) // 2), str((top + bottom) // 2)) * 2, "900")
    phone.await_text("Go to User")
    found = phone.texts()
    for name in ("Refresh", "Change Sort Type", "Change Post Layout", "Search", "Random", "Hide Read Posts", "Filter Posts", "Go To Top"):
        assert name in found, f"{name} is missing in the menu of the button: {found}"
    phone.element("Change Sort Type", tap=True)
    phone.await_text("Controversial")
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_text("Controversial", gone=True)
    phone.swipe((0.5, 0.8), (0.5, 0.3), 300)
    assert not any(node.get("content-desc") == "Submit Post" for node in phone.nodes()), "The button does not make room for the posts"
    phone.swipe((0.5, 0.4), (0.5, 0.6), 300)
    phone.element("Submit Post")
    print("The round button does what it says, and has a menu with more.", flush=True)


def check_bar(phone, fixture):
    with phone.preferences(bottom_app_bar=True):
        open_home(phone)
        phone.await_text("Post 1")
        names = ["Subscriptions", "Multicommunities", "Inbox", "Profile"]

        def buttons(wanted):
            return [node.get("content-desc") for node in phone.nodes() if node.get("content-desc") in wanted]
        assert buttons(names) == names, f"The bar has {buttons(names)}"
        phone.element("Inbox", tap=True)
        phone.await_activity("InboxActivity")
        phone.adb("shell", "input", "keyevent", "4")
        # Another page has other buttons, and the first one leads back.
        phone.start("ViewSubredditDetailActivity", "--es", "ECFNK", "linux@other.test")
        phone.await_text("linux@other.test")
        others = ["Home", "Subscriptions", "Inbox", "Profile"]
        assert buttons(others) == others, f"On another page the bar has {buttons(others)}"
        phone.element("Home", tap=True)
        phone.await_activity("MainActivity")
        phone.open_setting("Interface", "Customize Bottom Navigation Bar")
        phone.element("Option 1", tap=True)
        phone.scroll_to("Search")
        phone.element("Search", tap=True)
        phone.await_text("Option 2")
        assert "Search" in phone.texts(), f"The settings show {phone.texts()}"
        open_home(phone)
        phone.await_text("Post 1")
        found = buttons(["Search"] + names)
        assert found[-4:] == ["Search"] + names[1:], f"The changed bar has {found}"
        with phone.landscape():
            phone.await_text("Post 1")
            found = phone.nodes()
            rail = next(node for node in found if node.get("resource-id", "").endswith("/navigation_rail"))
            assert bounds(rail)[2] < 400, f"The rail is at {rail.get('bounds')}"
            check_small_rail(phone, ["Search"] + names[1:])
            phone.element("Profile", tap=True)
            phone.await_activity("ViewUserDetailActivity")
            phone.adb("shell", "input", "keyevent", "4")
    print("The bar has the chosen buttons, and is a rail on a wide screen.", flush=True)


def check_small_rail(phone, names):
    """A small phone on its side shows all buttons as well: 320 dp with the system's bars, or 274 dp without.
    With 213 instead, a height of 4 dp is not a whole number of pixels, so of two such views one can be above the other."""
    # The light images have no bars.
    has_bars = " StatusBar}" in phone.adb("shell", "dumpsys", "window", "windows")
    for density in ("240" if has_bars else "280", "213"):
        phone.adb("shell", "wm", "density", density)
        try:
            phone.await_text("Post 1")
            found = phone.nodes()
            right = bounds(next(node for node in found if node.get("resource-id", "").endswith("/navigation_rail")))[2]
            heights = {node.get("content-desc"): bounds(node)[3] - bounds(node)[1] for node in found
                       if node.get("content-desc") in names and bounds(node)[2] <= right}
            assert sorted(heights) == sorted(names) and max(heights.values()) - min(heights.values()) < 3, f"The rail shows {heights}"
            # The toolbar would get this tap if it covered the rail.
            open_form(phone)
        finally:
            phone.adb("shell", "wm", "density", "reset")
        phone.await_text("Post 1")


def check_about_page(phone, fixture):
    """It tells the languages of the community. The buttons for posts also work there."""
    for name, languages in (f"sample@{fixture.host}", "All languages"), ("linux@other.test", "English, Undetermined"):
        phone.restart("ViewSubredditDetailActivity", "--es", "ECFNK", name)
        phone.element("post_title")
        phone.element("ABOUT" if "ABOUT" in phone.texts() else "About", tap=True)
        phone.await_text(languages)
    if "About linux" not in phone.texts():
        # A small screen
        phone.swipe((0.5, 0.75), (0.5, 0.4))
    phone.await_text("About linux")
    fixture.asked.clear()
    phone.element("action_sort", tap=True)
    phone.element("Old", tap=True)
    fixture.await_request("Sorting from the About page", "post/list", community_name="linux@other.test", sort="Old")
    phone.await_text("Post 1")
    print("Posts can be sorted from the page about the community.", flush=True)


def check_signed_out(phone, fixture):
    phone.clear_data()
    phone.set_preferences(anonymous_account_instance="https://unreachable.invalid/")
    open_home(phone)
    phone.element(DRAWER, tap=True)
    phone.await_text("Press here to login")
    found = phone.texts()
    assert "Subscriptions" in found and "Multicommunities" in found and "Profile" not in found, f"Signed out, the drawer has {found}"
    phone.element("Anonymous Account Instance", tap=True)
    phone.element("text_input_edit_text_go_to_thing_edit_text", tap=True)
    # The field holds the current address: go to its end and delete it.
    phone.adb("shell", "input", "keyevent", "123", *["67"] * 40)
    phone.adb("shell", "input", "text", fixture.origin)
    phone.element("OK", tap=True)
    time.sleep(3)
    names = list_tabs(phone)
    fixture.asked.clear()
    phone.element(names[2], tap=True)
    fixture.await_request("The feed of the chosen instance", "post/list", type_="All")
    phone.await_text("Post 1")
    phone.element(DRAWER, tap=True)
    phone.element("Hidden", tap=True)
    phone.await_text("Hidden posts")
    phone.await_text("No posts found")
    print("Without an account, another instance can be chosen.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        fixture.add_posts(70)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            run_steps(args, (phone, fixture), check_drawer, check_accounts, check_tabs, check_round_button, check_bar,
                      check_about_page, check_signed_out)


if __name__ == "__main__":
    main()
