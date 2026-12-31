#!/usr/bin/env python3
"""Check writing: posts with everything they can have, posts whose type is chosen first, links and pictures that other apps share, uploads
that are given up or too large, crossposts, changes, comments with drafts and quotes, mentions, messages, and writing with another account.

With --complete-image, check what the light image cannot show instead: that the app's messages stay clear of the keyboard."""

from pathlib import Path
import re
import tempfile
import time

from android_ui import SCREENS, add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture, picture_size
from inbox_fixture import png_image

GUEST_PORT = 19158


def write(phone, field, text):
    """Types at the end of a field."""
    # The tap puts the cursor into the line that it meets. Without the keyboard, the field is so high that it is the last one.
    phone.hide_keyboard()
    phone.element(field, tap=True)
    phone.adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
    phone.adb("shell", "input", "text", "'" + text.replace(" ", "%s") + "'")
    if "mInputShown=true" in phone.adb("shell", "dumpsys", "input_method"):
        phone.adb("shell", "input", "keyevent", "KEYCODE_BACK")


def content(phone, field):
    return next(node.get("text") for node in phone.nodes() if node.get("resource-id") == f"{phone.app}:id/{field}")


def send(phone):
    phone.element("action_send", tap=True)


def expect(fixture, what, path, wanted):
    """Waits until the app sends a change to this path, and compares everything in it."""
    deadline = time.monotonic() + 20
    while not (found := [request for request in fixture.asked_for(path) if request["method"] != "GET"]):
        if time.monotonic() > deadline:
            raise AssertionError(f"{what}: nothing was sent to {path}")
        time.sleep(0.3)
    sent = {name: value for name, value in found[-1]["parameters"].items() if name != "auth"}
    assert sent == wanted, f"{what}: the app sent {sent}, not {wanted}"
    return found[-1]


def pick(phone, title):
    """Chooses the community to post in. It can be above the part of the form that is on the screen."""
    phone.hide_keyboard()
    if not any(node.get("resource-id") == f"{phone.app}:id/community" for node in phone.nodes()):
        phone.swipe((0.5, 0.35), (0.5, 0.75), 300)
    phone.element("community", tap=True)
    phone.await_activity("SubredditSelectionActivity")
    phone.element(title, tap=True)
    phone.await_activity("ComposePostActivity")


def choose(phone, name):
    """Chooses an entry of a sheet, which can be longer than the screen."""
    phone.await_text("Share")
    for _ in range(4):
        if name in phone.texts():
            return phone.element(name, tap=True)
        phone.swipe((0.5, 0.8), (0.5, 0.4), 300)
    raise AssertionError(f"The sheet has no {name!r}: {phone.texts()}")


def share(phone, kind, extra, value):
    """Does what another app does to share something: it runs as another user, and lets this app read its file."""
    phone.stop()
    # Android lets the other app read what the data names. A real app does not have to: Android moves its extra there.
    file = ["-d", value, "--grant-read-uri-permission", "--eu"] if extra == "STREAM" else ["--es"]
    phone.adb("shell", "su", "shell", "am", "start", "-a", "android.intent.action.SEND", "-t", kind,
              "-n", f"{phone.app}/{SCREENS}ShareDataResolverActivity", *file, f"android.intent.extra.{extra}", f"'{value}'")
    phone.await_activity("ComposePostActivity")
    phone.hide_keyboard(5)


def add_picture(phone, width, height):
    """Puts a picture into the device's gallery and returns its address there."""
    name = f"fixture-{width}x{height}.png"
    with tempfile.TemporaryDirectory() as folder:
        path = Path(folder) / name
        path.write_bytes(png_image(width, height))
        phone.adb("shell", "mkdir", "-p", "/sdcard/Pictures")
        phone.adb("push", str(path), f"/sdcard/Pictures/{name}")
    phone.adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", f"file:///sdcard/Pictures/{name}")
    pictures = "content://media/external/images/media"
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        rows = phone.adb("shell", "content", "query", "--uri", pictures, "--projection", "_id:_display_name")
        if found := re.search(rf"_id=(\d+), _display_name={re.escape(name)}", rows):
            return f"{pictures}/{found[1]}"
        time.sleep(0.5)
    raise AssertionError(f"The gallery does not have {name}: {rows}")


def leave(phone, answer):
    phone.element("Navigate up", tap=True)
    phone.await_text("Save a draft?")
    phone.element(answer, tap=True)


def check_new_post(phone, fixture):
    phone.restart("ComposePostActivity")
    phone.element(f"tester@{fixture.host}")
    send(phone)
    phone.await_text("Please select a community first")
    pick(phone, "Linux lovers")
    phone.await_text("linux@other.test")
    write(phone, "title", "My")
    send(phone)
    phone.await_text("The title needs at least 3 characters")
    write(phone, "title", " own words")
    write(phone, "text", "A text")
    phone.element("NSFW", tap=True)
    phone.element("Language: Automatic", tap=True)
    phone.element("English")
    assert "Deutsch" not in phone.texts(), "A language is offered that the community does not allow"
    phone.element("English", tap=True)
    phone.await_text("Language: English")
    with phone.landscape():
        phone.element("action_send")
    phone.hide_keyboard()
    phone.element("Rules", tap=True)
    phone.await_activity("MarkdownActivity")
    phone.await_text("About linux")
    phone.adb("shell", "input", "keyevent", "KEYCODE_BACK")

    fixture.refused["post"] = "only_mods_can_post_in_community"
    send(phone)
    phone.await_text("Only moderators can post in this community")
    fixture.refused.clear()
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Posting", "post", {"community_id": 3, "name": "My own words", "body": "A text", "nsfw": True, "language_id": 37})
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("My own words")
    phone.restart("ComposePostActivity")
    phone.element(f"tester@{fixture.host}")
    assert "My own words" not in phone.texts(), "A post that was sent is offered as a draft"
    print("A post keeps what was entered until the instance has it.", flush=True)


def check_types(phone, fixture):
    """Before a new post, the app asks what it is about. The form only has what belongs to that, and another type can still be chosen."""
    phone.set_preferences(bottom_app_bar=False)
    phone.restart("MainActivity")
    phone.element("fab", tap=True)
    phone.element("Link", tap=True)
    phone.await_activity("ComposePostActivity")
    pick(phone, "Linux lovers")
    write(phone, "title", "A garden")
    send(phone)
    phone.await_text("Enter a link, or change the type of the post")
    write(phone, "link", "https://www.example.org/page")
    phone.element("Suggest Title")
    leave(phone, "Save draft")
    phone.await_activity("MainActivity")
    phone.element("fab", tap=True)
    phone.element("Continue draft: A garden", tap=True)
    phone.await_activity("ComposePostActivity")
    phone.hide_keyboard(5)
    phone.element("https://www.example.org/page", resource_id=f"{phone.app}:id/link")
    phone.menu("Change the type")
    phone.element("Text", tap=True)
    phone.await_text("https://www.example.org/page", gone=True)
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Posting a text instead of a link", "post", {"community_id": 3, "name": "A garden", "nsfw": False})
    phone.await_activity("ViewPostDetailActivity")

    phone.restart("MainActivity")
    phone.element("fab", tap=True)
    phone.element("Image or video")
    assert not [text for text in phone.texts() if "draft" in text], "A post that was sent is offered as a draft"
    phone.element("Image or video", tap=True)
    # It asks for the file at once.
    phone.element("Take a Picture")
    phone.adb("shell", "input", "keyevent", "KEYCODE_BACK")
    write(phone, "title", "A picture")
    pick(phone, "Linux lovers")
    send(phone)
    phone.await_text("Add a picture or video, or change the type of the post")
    leave(phone, "Discard")

    phone.set_preferences(choose_post_type=False)
    phone.restart("MainActivity")
    phone.element("fab", tap=True)
    phone.await_activity("ComposePostActivity")
    phone.hide_keyboard(5)
    for part in "title", "link", "attach", "text":
        phone.element(part)
    phone.set_preferences(choose_post_type=None)
    print("The type of a post can be chosen first and changed later, or one form has everything.", flush=True)


def check_link(phone, fixture):
    """A shared link becomes a post, that one a crosspost, and the crosspost loses its link."""
    link = "https://www.example.org/page"
    share(phone, "text/plain", "TEXT", link)
    phone.element(link, resource_id=f"{phone.app}:id/link")
    phone.element("Suggest Title", tap=True)
    phone.await_text("An example page")
    phone.element("Own Thumbnail", tap=True)
    thumbnail = f"{fixture.origin}/pictrs/image/200x100.png"
    write(phone, "thumbnail", thumbnail)
    pick(phone, "Sample talk")
    fixture.asked.clear()
    send(phone)
    post = {"name": "An example page", "url": link, "nsfw": False, "custom_thumbnail": thumbnail}
    expect(fixture, "Posting a link", "post", {"community_id": 2, **post})
    phone.await_activity("ViewPostDetailActivity")
    phone.element("post_more", tap=True)
    choose(phone, "Crosspost")
    phone.await_activity("ComposePostActivity")
    phone.hide_keyboard(5)
    origin = f"cross-posted from: {fixture.posts[0]['ap_id']}"
    phone.await_text(origin)
    pick(phone, "Linux lovers")
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Crossposting", "post", {"community_id": 3, **post, "body": origin})
    phone.await_activity("ViewPostDetailActivity")
    phone.element("post_more", tap=True)
    choose(phone, "Edit Post")
    phone.await_activity("ComposePostActivity")
    phone.hide_keyboard(5)
    phone.element("Remove the link", tap=True)
    fixture.asked.clear()
    # The post has no language, which would be refused now.
    allowed, fixture.languages[3] = fixture.languages[3], [37]
    send(phone)
    expect(fixture, "Taking the link away", "post", {"post_id": fixture.posts[0]["id"], "name": "An example page", "nsfw": False,
                                                     "url": "", "body": origin, "alt_text": ""})
    phone.await_activity("ViewPostDetailActivity")
    fixture.languages[3] = allowed
    # The original below still has it.
    phone.await_text("TEXT")
    found = phone.texts()
    assert found.count("example.org") == 1 and found.index("Cross-posted from") < found.index("example.org"), f"The link is still there: {found}"
    print("Links can be shared, crossposted and taken away again.", flush=True)


def check_magnet_link(phone, fixture):
    """A link of BitTorrent names no website, but what it downloads."""
    link = "magnet:?xt=urn:btih:c9e15763f722f23e98a29decdfae341b98d53056&dn=Tea+film.mp4"
    share(phone, "text/plain", "TEXT", link)
    phone.element(link, resource_id=f"{phone.app}:id/link")
    assert "Own Thumbnail" not in phone.texts(), "A picture is offered for a link without a page"
    phone.element("Suggest Title", tap=True)
    phone.element("Tea film.mp4", resource_id=f"{phone.app}:id/title")
    leave(phone, "Discard")
    fixture.posts.insert(0, fixture.post(99, "Watch this", fixture.fan, 2, url=link))
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", "99")
    phone.await_text("Watch this")
    phone.element("Tea film.mp4", tap=True)
    # No app here can open it, so the post stays.
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Watch this")
    print("A magnet link names its download.", flush=True)


def check_pictures(phone, fixture):
    picture = add_picture(phone, 1600, 900)
    fixture.upload_seconds = 20
    share(phone, "image/png", "STREAM", picture)
    phone.await_text("Waiting for the instance")
    send(phone)
    phone.await_text("Wait until the upload is complete")
    phone.element("Cancel", tap=True)
    phone.await_text("Waiting for the instance", gone=True)
    assert content(phone, "link") == "Link (optional)", f"An upload that was given up left {content(phone, 'link')!r}"

    fixture.upload_seconds = 0
    share(phone, "image/png", "STREAM", picture)
    phone.await_text("/pictrs/image/1600x900")
    address = content(phone, "link")
    write(phone, "title", "A train")
    write(phone, "alt_text", "It passes")
    pick(phone, "Sample talk")
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Posting a picture", "post", {"community_id": 2, "name": "A train", "url": address, "alt_text": "It passes", "nsfw": False})
    phone.await_activity("ViewPostDetailActivity")
    phone.element("It passes")
    assert address.split("/")[-1] in fixture.files, "The picture of the post was deleted"

    fixture.longest_side = 1500
    share(phone, "image/png", "STREAM", picture)
    phone.await_text("The instance only took a smaller version of the picture")
    name = content(phone, "link").split("/")[-1]
    assert picture_size(fixture.files[name]["data"]) == (1200, 675), f"The smaller picture is {name}"
    leave(phone, "Discard")
    deadline = time.monotonic() + 15
    while name in fixture.files:
        assert time.monotonic() < deadline, "The picture of a post that was discarded is still on the instance"
        time.sleep(0.3)
    fixture.longest_side = 8000
    print("Pictures are uploaded, made smaller if they have to be, and deleted if nobody will see them.", flush=True)


def check_comments(phone, fixture):
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", "21")
    phone.await_text("Tea comment 1")
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.await_activity("ComposeCommentActivity")
    phone.element("Tea in the garden")
    write(phone, "text", "A thought")
    leave(phone, "Save draft")
    phone.await_activity("ViewPostDetailActivity")
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.element("A thought")
    write(phone, "text", " about tea")
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Commenting", "comment", {"post_id": 21, "content": "A thought about tea"})
    phone.await_activity("ViewPostDetailActivity")
    phone.element("A thought about tea")
    phone.element("61", resource_id=f"{phone.app}:id/post_comments")

    phone.bring_up("Tea comment 1")
    phone.tap_beside("Tea comment 1", "comment_reply")
    phone.await_activity("ComposeCommentActivity")
    phone.element("Quote", tap=True, resource_id=f"{phone.app}:id/quote")
    write(phone, "text", "Yes")
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Replying", "comment", {"post_id": 21, "parent_id": 101, "content": "> Tea comment 1\n\nYes"})
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Yes")

    phone.bring_up("Tea comment 1")
    phone.tap_beside("Tea comment 1", "comment_more")
    choose(phone, "Edit")
    phone.await_activity("ComposeCommentActivity")
    phone.element("Tea comment 1")
    write(phone, "text", " again")
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Changing a comment", "comment", {"comment_id": 101, "content": "Tea comment 1 again"})
    phone.await_activity("ViewPostDetailActivity")
    phone.element("Tea comment 1 again")
    print("Comments are kept as drafts, quoted and changed, and the discussion shows it.", flush=True)


def check_language(phone, fixture):
    """A comment can have a language. A change only names it when the author chooses another one."""
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", "21")
    phone.await_text("Tea comment 1")
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.await_activity("ComposeCommentActivity")
    handler = fixture.RequestHandlerClass
    usual, handler.get_site = handler.get_site, lambda self, query, account: (429, {"error": "rate_limit_error"})
    phone.menu("Language: Automatic")
    phone.await_text("Could not load the instance's languages")
    handler.get_site = usual
    phone.menu("Language: Automatic")
    phone.element("Deutsch")
    assert "Français" not in phone.texts(), "A language is offered that the instance does not allow"
    phone.element("Deutsch", tap=True)
    write(phone, "text", "Ein Gedanke")
    with phone.landscape():
        phone.element("action_send")
    phone.menu("Language: Deutsch")
    phone.element("Cancel", tap=True)
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Commenting in German", "comment", {"post_id": 21, "content": "Ein Gedanke", "language_id": 32})
    phone.await_activity("ViewPostDetailActivity")
    phone.element("Ein Gedanke")
    comment = fixture.comments[-1]
    phone.tap_beside("Ein Gedanke", "comment_more")
    choose(phone, "Edit")
    phone.await_activity("ComposeCommentActivity")
    phone.menu("Language")
    phone.element("English")
    assert "Automatic" not in phone.texts(), "A comment with a language can lose it"
    phone.element("English", tap=True)
    write(phone, "text", " more")
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Another language", "comment", {"comment_id": comment["id"], "content": "Ein Gedanke more", "language_id": 37})
    phone.await_activity("ViewPostDetailActivity")
    phone.element("Ein Gedanke more")
    print("The language of a comment can be chosen.", flush=True)


def check_text(phone, fixture):
    """Names are completed, the buttons write Markdown, and the Enter key goes on with a list."""
    phone.restart("ComposePostActivity")
    phone.hide_keyboard(5)
    write(phone, "text", "Ask @tea")
    phone.element("teafan@other.test", tap=True)
    write(phone, "text", "in !lin")
    phone.element("linux@other.test", tap=True)
    wanted = "Ask [@teafan@other.test](https://other.test/u/teafan) in [!linux@other.test](https://other.test/c/linux) "
    assert content(phone, "text") == wanted, f"The completed names are {content(phone, 'text')!r}"
    phone.adb("shell", "input", "keyevent", "KEYCODE_ENTER")
    phone.adb("shell", "input", "text", "'-%sone'")
    phone.adb("shell", "input", "keyevent", "KEYCODE_ENTER")
    phone.element("Bold", tap=True)
    wanted += "\n- one\n- "
    phone.await_text(wanted + "****")
    phone.adb("shell", "input", "text", "two")
    phone.await_text(wanted + "**two**")
    phone.element("action_preview", tap=True)
    phone.await_activity("MarkdownActivity")
    phone.await_text("Ask @teafan@other.test in !linux@other.test")
    phone.adb("shell", "input", "keyevent", "KEYCODE_BACK")
    phone.await_activity("ComposePostActivity")
    leave(phone, "Discard")
    print("Names, buttons and lists write Markdown.", flush=True)


def check_message(phone, fixture):
    phone.restart("ComposeMessageActivity")
    write(phone, "recipient", "tea")
    phone.element("teafan@other.test", tap=True)
    write(phone, "text", "Hello")
    fixture.asked.clear()
    send(phone)
    expect(fixture, "Sending a message", "private_message", {"recipient_id": 8, "content": "Hello"})
    phone.await_activity("ComposeMessageActivity", active=False)
    print("A message goes to the person who was suggested.", flush=True)


def check_other_account(phone, fixture):
    """What another account writes shows at once to the one that is signed in."""
    phone.sign_in("second", fixture.origin)
    time.sleep(4)
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", "21")
    phone.await_text("Tea comment 1")
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.element(f"second@{fixture.host}", tap=True, resource_id=f"{phone.app}:id/author_name")
    phone.element(f"tester@{fixture.host}", tap=True, resource_id=f"{phone.app}:id/name_text_view_item_thing")
    phone.element(f"tester@{fixture.host}", resource_id=f"{phone.app}:id/author_name")
    write(phone, "text", "By the other one")
    fixture.asked.clear()
    send(phone)
    request = expect(fixture, "Commenting with another account", "comment", {"post_id": 21, "content": "By the other one"})
    assert request["account"] == "tester", f"The comment was sent by {request['account']}"
    phone.await_activity("ViewPostDetailActivity")
    phone.element("By the other one")
    print("A comment can be written with another account.", flush=True)


def expect_above(phone, bar, text):
    """Waits for the keyboard, and for a message of the app, which has to be right above the bar at the bottom of the page."""
    deadline = time.monotonic() + 20
    while "mInputShown=true" not in phone.adb("shell", "dumpsys", "input_method"):
        assert time.monotonic() < deadline, "No keyboard opens"
        time.sleep(0.2)
    while True:
        # Both at once: before Android 10, a message cannot be made to stay.
        found = phone.nodes()
        edges = [bounds(node)[1] for node in found if node.get("resource-id") == f"{phone.app}:id/{bar}"]
        ends = [bounds(node)[3] for node in found if node.get("text") == text]
        if edges and ends:
            break
        assert time.monotonic() < deadline, f"{text!r} is not on the screen"
    distance = (edges[0] - ends[0]) / phone.density()
    assert 0 <= distance < 24, f"{text!r} is {distance:.0f} dp above the bar, not right above it"


def check_places(phone, fixture):
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", "21")
    phone.await_text("Tea comment 1")
    phone.element("action_comment_view_post_detail_fragment", tap=True)
    phone.await_activity("ComposeCommentActivity")
    write(phone, "text", "A thought")
    leave(phone, "Save draft")
    phone.await_activity("ViewPostDetailActivity")
    with phone.patient_messages():
        phone.element("action_comment_view_post_detail_fragment", tap=True)
        phone.await_activity("ComposeCommentActivity")
        expect_above(phone, "bars", "Draft restored")
        phone.element("Discard", tap=True)
        phone.await_text("A thought", gone=True)

        fixture.refused["private_message"] = "person_is_blocked"
        phone.restart("ConversationActivity", "--es", "name", "teafan@other.test")
        phone.element("text", tap=True)
        phone.adb("shell", "input", "text", "Hello")
        phone.element("send", tap=True)
        expect_above(phone, "composer", "This person has blocked you")
        fixture.refused.clear()
    print("Messages of the app are right above the bar at the bottom, and the keyboard does not move them away.", flush=True)


def main():
    parser = add_only(check_parser(__doc__))
    parser.add_argument("--complete-image", action="store_true", help="check what the light image cannot show instead")
    args = parser.parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            steps = (check_places,) if args.complete_image else (
                check_new_post, check_types, check_link, check_magnet_link, check_pictures, check_comments, check_language, check_text,
                check_message, check_other_account)
            run_steps(args, (phone, fixture), *steps)


if __name__ == "__main__":
    main()
