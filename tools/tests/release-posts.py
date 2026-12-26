#!/usr/bin/env python3
"""Check the rows for posts in every layout, the menu of a post, changes of own posts, the number of new comments, and that
the lists and the post's own screen always agree."""

import re
import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture, picture_colours, picture_size

GUEST_PORT = 19157
CARDS = {"card": "0", "card 2": "3", "card 3": "4"}
COMPACT, GALLERY = "1", "2"


def add_media_posts(fixture):
    """The first posts of the list "Active"."""
    def picture(size):
        return f"{fixture.origin}/pictrs/image/{size}.png"
    fixture.posts = [
        fixture.post(31, "A wide picture", fixture.fan, 2, url=picture("640x360"), url_content_type="image/png", alt_text="A passing train"),
        fixture.post(32, "Two pictures", fixture.fan, 2, body=f"![One]({picture('400x400a')}) ![Two]({picture('400x400b')})"),
        fixture.post(33, "A page", fixture.fan, 3, url="https://www.example.org/page"),
        fixture.post(34, "My own post", fixture.owner, 2, body="Some **bold** words"),
        fixture.post(35, "My cat", fixture.owner, 2, body=f"Look: ![A cat]({picture('300x200')})"),
        fixture.post(36, "A hidden secret", fixture.fan, 3, locked=True)] + fixture.posts


def open_home(phone):
    phone.restart("MainActivity")
    phone.element("post_title")  # Scrolling before the posts are there would skip the first ones.


def cat(fixture):
    """The name of the user's post with a picture in its text. Another step changes it."""
    return next(post["name"] for post in fixture.posts if post["id"] == 35)


def back(phone):
    phone.adb("shell", "input", "keyevent", "4")


def refresh(phone):
    for attempt in range(4):
        # The toolbar comes back when the list moves down. The first swipe can still belong to a screen that is closing.
        phone.swipe((0.5, 0.4), (0.5, 0.55), 600)
        try:
            phone.element("More options", timeout=3)
            break
        except AssertionError:
            assert attempt < 3, "The toolbar does not come back"
    phone.menu("Refresh")


def open_menu(phone, title):
    """Holds a post until its menu opens. Returns the names in the menu."""
    left, top, right, bottom = bounds(phone.bring_up(title))
    phone.adb("shell", "input", "swipe", *(str((left + right) // 2), str((top + bottom) // 2)) * 2, "900")
    phone.await_text("Share")
    # The menu can be longer than the screen.
    return phone.read_list(lambda text: True, screens=6)


def choose(phone, title, name):
    menu = open_menu(phone, title)
    assert name in menu, f"The menu of {title!r} has no {name!r}: {menu}"
    if name not in phone.texts():
        phone.swipe((0.5, 0.4), (0.5, 0.9), 300)
    phone.element(name, tap=True)
    phone.await_text("Share", gone=True)


def bring_up_whole(phone, title, resource_id, is_above=False):
    """Scrolls until this part of the post with the title can be seen in its full height."""
    phone.bring_up(title)
    for _ in range(8):
        found = phone.nodes()
        _, top, _, bottom = next(bounds(node) for node in found if node.get("resource-id", "").endswith("/recycler_view_post_fragment"))
        node = phone.above(title, resource_id) if is_above else phone.below(title, resource_id, waits=False)
        # What is cut off ends exactly where the list does.
        if node is not None and (bounds(node)[1] > top if is_above else bounds(node)[3] < bottom):
            return node
        phone.swipe((0.5, 0.45), (0.5, 0.6), 600) if is_above else phone.swipe((0.5, 0.6), (0.5, 0.45), 600)
    raise AssertionError(f"{resource_id} of {title!r} is at {node is not None and node.get('bounds')}")


def shape(node):
    left, top, right, bottom = bounds(node)
    return (bottom - top) / (right - left)


def check_layouts(phone, fixture):
    for name, value in CARDS.items():
        is_above = name != "card"  # The others start with the picture.
        with phone.preferences(default_post_layout=value):
            open_home(phone)
            picture = bring_up_whole(phone, "A wide picture", "post_picture", is_above)
            assert abs(shape(picture) - 360 / 640) < 0.02, f"{name}: the picture's box is {picture.get('bounds')}"
            assert picture.get("content-desc") == "A passing train", f"{name}: the picture is called {picture.get('content-desc')!r}"
            pages = bring_up_whole(phone, "Two pictures", "post_gallery_pages", is_above)
            assert abs(shape(pages) - 1) < 0.02, f"{name}: the gallery's box is {pages.get('bounds')}"
            left, top, right, bottom = bounds(pages)
            phone.await_text("1/2")
            middle = str((top + bottom) // 2)
            phone.adb("shell", "input", "swipe", str(right - 40), middle, str(left + 40), middle, "200")
            phone.await_text("2/2")
            phone.bring_up("A page")
            phone.await_text("example.org")
            phone.bring_up("My own post")
            phone.await_text("Some bold words")
            phone.bring_up("A hidden secret")
            found = phone.texts()
            assert any(text == "Linux lovers@other.test" for text in found), f"{name}: the community is not named: {found}"
            assert any(node.get("content-desc") == "Locked" for node in phone.nodes()), f"{name}: nothing shows that the post is locked"
        print(f"{name}: shows pictures, galleries, links and texts", flush=True)

    with phone.preferences(default_post_layout=COMPACT):
        open_home(phone)
        node = phone.bring_up("A wide picture")
        thumbnails = [node for node in phone.nodes() if node.get("resource-id", "").endswith("/post_picture")]
        assert thumbnails and all(abs(shape(node) - 1) < 0.05 for node in thumbnails), f"The small pictures are not square: {len(thumbnails)}"
        phone.bring_up("My cat")
        print(f"compact: {bounds(node)[3] - bounds(node)[1]} pixels for a title, {len(thumbnails)} small pictures", flush=True)
    for size in (0, 48, 104):
        with phone.preferences(default_post_layout=COMPACT, compact_thumbnail_size=str(size)):
            open_home(phone)
            phone.bring_up("A wide picture")
            boxes = [bounds(node) for node in phone.nodes() if node.get("resource-id", "").endswith("/post_media")]
            assert {right - left for left, _, right, _ in boxes} == ({int(size * phone.density())} if size else set()), \
                f"The small pictures should have {size} dp: {boxes}"

    with phone.preferences(default_post_layout=GALLERY):
        open_home(phone)
        phone.await_text("A page")
        phone.await_text("example.org")
        assert "A wide picture" not in phone.texts(), f"The gallery has {phone.texts()}"
        phone.element("A passing train", tap=True)
        phone.await_activity("ViewPostDetailActivity")
    with phone.preferences(default_post_layout=GALLERY, click_to_show_media_in_gallery_layout=True):
        open_home(phone)
        phone.element("A passing train", tap=True)
        phone.await_activity("MediaActivity")
    print("gallery: shows the pictures themselves, and a tap opens what the setting says", flush=True)


def check_buttons(phone, fixture):
    """On a phone of the usual width, the buttons below a post are whole, also between large numbers. The cards of the third layout
    are narrower, so the button that shares the post is only in the menu there."""
    fixture.large = {"upvotes": 12345, "downvotes": 5, "score": 12340, "comments": 1234}
    fixture.seen[1, 33] = 1174
    buttons = ["post_upvote", "post_score", "post_downvote", "post_comments", "post_save", "post_share"]
    with phone.width(360) as screen:
        for name, value in {**CARDS, "compact": COMPACT}.items():
            with phone.preferences(default_post_layout=value):
                open_home(phone)
                phone.bring_up("A page")
                assert phone.below("A page", "post_comments").get("text") == "1234 (+60)", f"{name}: the comments are not counted: {phone.texts()}"
                left, top, right, bottom = bounds(phone.below("A page", "post_buttons"))
                found = {node.get("resource-id").removeprefix(f"{phone.app}:id/"): bounds(node) for node in phone.nodes()
                         if node.get("clickable") == "true" and top <= bounds(node)[1] < bounds(node)[3] <= bottom}
            assert [button for button in buttons if button in found] == (buttons[:-1] if name == "card 3" else buttons), f"{name}: there are {found}"
            boxes = [found[button] for button in buttons if button in found]
            assert 0 <= left <= boxes[0][0] and boxes[-1][2] <= right <= screen and all(a[2] <= b[0] for a, b in zip(boxes, boxes[1:])), \
                f"{name}: a button is cut off or covers another: {found}"
            assert min(box[2] - box[0] for button, box in found.items() if button != "post_score") >= 40 * screen / 360 - 1, f"{name}: a button is too narrow: {found}"
    fixture.large = {}
    del fixture.seen[1, 33]
    print("The buttons below a post are whole.", flush=True)


def check_own_post(phone, fixture):
    """The menu of a post by the user themselves, and that the list shows each change."""
    open_home(phone)
    menu = open_menu(phone, "My own post")
    assert "Edit Post" in menu and "Report" not in menu and "Block User" not in menu, f"The menu of an own post: {menu}"
    back(phone)
    fixture.asked.clear()
    choose(phone, "My own post", "Mark NSFW")
    request = fixture.await_request("Marking as NSFW", "post", post_id=34, nsfw=True)[0]
    assert set(request["parameters"]) <= {"post_id", "nsfw", "auth"}, f"Other things were changed, too: {request}"
    phone.bring_up("My own post")
    assert phone.below("My own post", "post_nsfw").get("text") == "NSFW"
    choose(phone, "My own post", "Unmark NSFW")
    fixture.await_request("Taking it back", "post", post_id=34, nsfw=False)
    phone.await_text("NSFW", gone=True)

    choose(phone, "My own post", "Delete Post")
    phone.element("Are you sure?")
    assert not fixture.asked_for("post/delete"), "The post was deleted before the user agreed"
    phone.element("android:id/button1", tap=True)
    fixture.await_request("Deleting", "post/delete", post_id=34, deleted=True)
    phone.await_text("DELETED")
    choose(phone, "My own post", "Restore")
    fixture.await_request("Restoring", "post/delete", post_id=34, deleted=False)
    phone.await_text("DELETED", gone=True)

    # A picture in the text is not the post's link, which editing must not make it.
    for title, field in (("My own post", "bold"), ("My cat", "Look")):
        fixture.asked.clear()
        choose(phone, title, "Edit Post")
        phone.await_activity("ComposePostActivity")
        phone.await_text(field)
        phone.element("title", tap=True)
        phone.adb("shell", "input", "keyevent", "123")
        phone.adb("shell", "input", "text", "X")
        phone.element("action_send", tap=True)
        request = fixture.await_request("Editing", "post", name=title + "X")[0]
        assert not request["parameters"].get("url"), f"Editing gave the post a link: {request}"
        phone.await_activity("MainActivity")
        phone.bring_up(title + "X")
        phone.await_text("· edited")
    print("Own posts can be marked, deleted, restored and edited.", flush=True)


def check_other_posts(phone, fixture):
    open_home(phone)
    menu = open_menu(phone, "A page")
    assert {"Report", "Block User", "Block Community", "linux@other.test", "teafan@other.test"} <= set(menu), f"The menu: {menu}"
    assert "Edit Post" not in menu and "Delete Post" not in menu, f"The menu of another's post: {menu}"
    back(phone)
    fixture.asked.clear()
    choose(phone, "A page", "Mark as Read")
    fixture.await_request("Marking as read", "post/mark_as_read", post_ids=[33], read=True)
    choose(phone, "A page", "Mark as Unread")
    fixture.await_request("Marking as unread", "post/mark_as_read", post_ids=[33], read=False)
    choose(phone, "A page", "Report")
    phone.enter("reasonEditText", "Fixture")
    phone.element("android:id/button1", tap=True)
    fixture.await_request("Reporting", "post/report", post_id=33, reason="Fixture")

    fixture.refused["post/like"] = "fixture"
    phone.bring_up("A page")
    phone.tap(phone.below("A page", "post_upvote"))
    fixture.await_request("Voting", "post/like", post_id=33, score=1)
    time.sleep(1)
    row = phone.below("A page", "post_upvote")
    assert row.get("content-desc") == "Upvote", f"A vote that was refused still counts: {row.get('content-desc')}"
    fixture.refused.clear()

    choose(phone, "A page", "Block Community")
    phone.element("android:id/button1", tap=True)
    fixture.await_request("Blocking", "community/block", community_id=3, block=True)
    phone.await_text("A page", gone=True)
    phone.bring_up(cat(fixture))
    fixture.blocked["community"].remove(3)
    print("Posts by others can be marked, reported and blocked.", flush=True)


def check_swipes(phone, fixture):
    """A short way and a long way have their own actions."""
    def swipe(title, end):
        node = phone.bring_up(title)
        height = bounds(phone.nodes()[0])[3]
        y = (bounds(node)[1] + bounds(node)[3]) / 2 / height
        phone.swipe((0.9, y), (end, y), 600)

    with phone.preferences(enable_swipe_action=True, swipe_left_action="save", long_swipe_left_action="reply"):
        open_home(phone)
        fixture.asked.clear()
        swipe("A page", 0.5)
        fixture.await_request("A short way", "post/save", post_id=33, save=True)
        time.sleep(1)
        swipe("A page", 0.1)
        phone.await_activity("ComposeCommentActivity")
        assert len(fixture.asked_for("post/save")) == 1, "The long way also saves"
    print("Posts can be swiped a short way and a long way.", flush=True)


def check_sharing(phone, fixture):
    """The address of the post, and that of what it shows if that is one thing."""
    media = f"{fixture.origin}/pictrs/image/640x360.png"
    for title, wanted in (("Two pictures", [f"{fixture.origin}/post/32"]), ("A page", [f"{fixture.origin}/post/33", "https://www.example.org/page"]),
                          ("A wide picture", [f"{fixture.origin}/post/31", media])):
        open_home(phone)
        phone.tap(bring_up_whole(phone, title, "post_share"))
        phone.await_text("Share Post Link")
        found = [text for text in phone.texts() if re.match("https?://", text)]
        assert found == wanted, f"{title!r} can be shared as {found}, not {wanted}"
        if title == "A wide picture":
            phone.element("Copy Image Link", tap=True)
        else:
            back(phone)
        phone.await_text("Share Post Link", gone=True)
    copied = phone.copied()
    assert copied == media, f"This was copied: {copied!r}"
    open_home(phone)
    phone.tap(bring_up_whole(phone, "A wide picture", "post_share"))
    with phone.share_sheet():
        phone.element("Share Post Link", tap=True)
    print("A post's address and that of its picture can be copied and shared.", flush=True)


def check_picture(phone, fixture):
    """A post as a picture for other apps, which only has what the user wants to be in it."""
    heights = []
    for has_text in (True, False):
        open_home(phone)
        assert "Share as Image" in open_menu(phone, cat(fixture))
        phone.element("Share as Image", tap=True)
        phone.element("Text of the post", tap=not has_text)
        assert {"Community", "Usernames"} <= set(phone.texts()), f"The sheet has {phone.texts()}"
        time.sleep(3)  # The picture in the text has to be there.
        with phone.share_sheet():
            phone.element("Share", tap=True)
        png = phone.shared_file("post-35.png")
        heights.append(picture_size(png)[1])
        assert ((0x31, 0x70, 0xAB) in picture_colours(png)) == has_text, f"With the text: {has_text}. This does not fit the picture"
    assert heights[1] < heights[0], f"With and without the text, the picture is so high: {heights}"
    print("A post can be shared as a picture, with or without its text.", flush=True)


def check_screen(phone, fixture):
    """What happens on a post's own screen shows in the list, and the other way around."""
    open_home(phone)
    phone.bring_up("A hidden secret")
    phone.element("A hidden secret", tap=True)
    phone.await_text("Tea comment 1")
    fixture.asked.clear()
    phone.tap(phone.below("A hidden secret", "post_upvote"))
    fixture.await_request("Voting on the post's own screen", "post/like", post_id=36, score=1)
    phone.menu("More Options")
    phone.await_text("Share")
    phone.element("Save Post", tap=True)
    fixture.await_request("Saving from its menu", "post/save", post_id=36, save=True)
    with phone.patient_messages():
        phone.menu("More Options")
        phone.element("Hide Post", tap=True)
        fixture.await_request("Hiding on the post's own screen", "post/hide", post_ids=[36], hide=True)
        phone.element("Undo", tap=True)
        fixture.await_request("Showing it again", "post/hide", post_ids=[36], hide=False)
    assert phone.below("A hidden secret", "post_score").get("text") == "3"
    back(phone)
    phone.await_activity("MainActivity")
    assert phone.below("A hidden secret", "post_score").get("text") == "3", "The list does not show the vote"
    assert phone.below("A hidden secret", "post_save").get("content-desc") == "Unsave Post", "The list does not show that the post is saved"
    print("The list and the post's own screen agree.", flush=True)


def check_new_comments(phone, fixture):
    open_home(phone)
    phone.bring_up("A page")
    assert phone.below("A page", "post_comments").get("text") == "60", "For a post that was never opened, no comment is new"
    phone.element("A page", tap=True)
    phone.await_text("Tea comment 1")
    fixture.await_request("Counting the comments as seen", "post", id="33")
    back(phone)
    phone.await_activity("MainActivity")
    fixture.comments += [fixture.comment(400 + n, f"Late comment {n}", fixture.fan, 33) for n in range(3)]
    refresh(phone)
    phone.await_text("63")
    phone.bring_up("A page")
    assert phone.below("A page", "post_comments").get("text") == "63 (+3)", "The list does not count the new comments"
    phone.element("A page", tap=True)
    phone.await_text("Tea comment 1")
    assert phone.below("A page", "post_comments").get("text") == "63 (+3)", "The post's own screen does not count the new comments"
    back(phone)
    phone.await_activity("MainActivity")
    assert phone.below("A page", "post_comments").get("text") == "63", "The comments that were just read still count as new"
    print("New comments are counted until the post is opened.", flush=True)


def check_labels(phone, fixture):
    """A tap on a label asks for only such posts."""
    open_home(phone)
    phone.bring_up("A wide picture")
    phone.tap(phone.below("A wide picture", "post_type"))
    phone.await_activity("FilteredPostsActivity")
    phone.await_text("A wide picture")
    found = phone.read_list(lambda text: re.fullmatch(r"A wide picture|My cat.*|A page|My own post.*|Post \d+", text), screens=4)
    assert len(found) == 2 and found[1].startswith("My cat"), f"Only posts with pictures were asked for, not {found}"
    print("A label leads to the posts of the same kind.", flush=True)


def check_signed_out(phone, fixture):
    phone.clear_data()
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/")
    phone.restart("MainActivity")
    phone.element("Local", tap=True)
    phone.element("post_title")
    fixture.asked.clear()
    menu = open_menu(phone, "A wide picture")
    assert "Hide Post" in menu and not {"Upvote", "Save Post", "Report", "Mark as Read", "Crosspost"} & set(menu), f"Signed out, the menu has {menu}"
    back(phone)
    phone.tap(phone.below("A wide picture", "post_upvote"))
    time.sleep(1)
    assert not [request for request in fixture.asked if request["method"] != "GET"], f"Signed out, the app sent {fixture.asked}"
    assert phone.below("A wide picture", "post_upvote").get("content-desc") == "Upvote", "Signed out, the vote seems to count"
    choose(phone, "A wide picture", "Hide Post")
    phone.await_text("A wide picture", gone=True)
    print("Without an account, the menu only has what the device can do.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        add_media_posts(fixture)
        fixture.add_posts(30)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            run_steps(args, (phone, fixture), check_layouts, check_buttons, check_own_post, check_other_posts, check_swipes, check_sharing,
                      check_picture, check_screen, check_new_comments, check_labels, check_signed_out)


if __name__ == "__main__":
    main()
