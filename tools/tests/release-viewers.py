#!/usr/bin/env python3
"""Check the viewer for pictures and animations: what it shows, its buttons, how it turns pages and closes, what it does if a
picture does not load, and that pictures can be shared, copied and downloaded. Its videos are in release-videos.py.

With --complete-image, check what the light image cannot show instead: where pictures are drawn, and the buttons of the
notifications about downloads."""

import base64
import os
from pathlib import Path
import re
import struct
import subprocess
import time
from urllib.parse import urlsplit

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture, ForumHandler
from inbox_fixture import png_image

GUEST_PORT = 19160
FILM = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk")) / "emulator/resources/default360.mp4"
# Two frames of 48 by 32 pixels, which take turns every tenth of a second
MOVING_GIF = ("R0lGODlhMAAgAIEAAMg8KAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAMAAgAAAIQQABCBxIsKDBgwgTKlzIsKHDhxAjSpxIsaLF"
              "ixgzatzIsaPHjyBDihxJsqTJkyhTqlzJsqXLlzBjypxJs6bNmQEBACH5BAEKAAEALAAAAAAwACAAgShayAAAAAAAAAAAAAhBAAEIHEiwoMGDCBMqXMiw"
              "ocOHECNKnEixosWLGDNq3Mixo8ePIEOKHEmypMmTKFOqXMmypcuXMGPKnEmzps2ZAQEAOw==")
MOVING_WEBP = ("UklGRogAAABXRUJQVlA4WAoAAAACAAAALwAAHwAAQU5JTQYAAAAAAAAAAABBTk1GKgAAAAAAAAAAAC8AAB8AAGQAAAJWUDhMEQAAAC8vwAcAB1CeIhel/4GI"
               "6H8AAEFOTUYqAAAAAAAAAAAALwAAHwAAZAAAAFZQOEwRAAAALy/ABwAHUK2iFLn/gYjofwAA")


class FileHandler(ForumHandler):
    """Also has some files of its own."""

    def do_GET(self):
        path = urlsplit(self.path).path
        if not path.startswith("/media/"):
            return super().do_GET()
        found = self.server.media.get(path.removeprefix("/media/"))
        if found is None:
            return self.send_json(404, {"error": "not_found"})
        self.send_file(*found, seconds=self.server.file_seconds)


def add_posts(fixture):
    def picture(name):
        return f"{fixture.origin}/pictrs/image/{name}.png"

    def file(name, kind):
        return {"url": f"{fixture.origin}/media/{name}", "url_content_type": kind}
    fixture.media = {"moving.gif": ("image/gif", base64.b64decode(MOVING_GIF)), "moving.webp": ("image/webp", base64.b64decode(MOVING_WEBP))}
    fixture.file_seconds = 0
    fixture.posts = [
        fixture.post(51, "A picture", fixture.fan, 2, url=picture("640x360"), url_content_type="image/png", alt_text="A passing train"),
        fixture.post(52, "A gallery", fixture.fan, 2, body=" ".join(f"![{name}]({picture(size)})" for name, size in
                                                                   (("One", "400x400a"), ("Two", "300x400b"), ("Three", "400x300c")))),
        fixture.post(53, "A GIF", fixture.fan, 3, **file("moving.gif", "image/gif")),
        fixture.post(54, "A moving WebP", fixture.fan, 3, **file("moving.webp", "image/webp")),
        # The instance has made small pictures of these three before they were gone.
        fixture.post(55, "A late picture", fixture.fan, 2, thumbnail_url=picture("300x200"), **file("late.png", "image/png")),
        fixture.post(56, "A lost video", fixture.fan, 2, thumbnail_url=picture("300x201"), url="https://streamable.com/gone1"),
        fixture.post(57, "A film", fixture.fan, 2, thumbnail_url=picture("300x202"), **file("film.mp4", "video/mp4")),
        fixture.post(58, "A text", fixture.fan, 2, body=f"Some words\n\n![A cat]({picture('200x100')})\n\nThat was it."),
        fixture.post(59, "A film in a text", fixture.fan, 2, body=f"Look\n\n![A train]({fixture.origin}/media/film.mp4)"),
        fixture.post(60, "Small ones", fixture.fan, 2), fixture.post(61, "A tower", fixture.fan, 2),
        fixture.post(62, "A table", fixture.fan, 2)] + fixture.posts
    fixture.discuss(60, ("601", f"![A dot]({picture('40x40')})", fixture.fan), ("602", f"![Two dots]({picture('40x80')})", fixture.fan),
                    ("603", f"![An emoji]({picture('300x300')} 'emoji tea')", fixture.fan))
    fixture.discuss(61, ("611", f"![So high]({picture('40x1000')})", fixture.fan))
    fixture.discuss(62, ("621", f"Animal|Place\n:-:|:-:\n![A dog]({picture('200x101')})|Here", fixture.fan))


def back(phone):
    phone.adb("shell", "input", "keyevent", "4")


def open_home(phone):
    phone.restart("MainActivity")
    phone.element("post_title")


def view(phone, ident):
    """The part of the screen with this id, or None."""
    return next((node for node in phone.nodes() if node.get("resource-id", "").endswith("/" + ident)), None)


def open_picture(phone, title, resource_id="post_picture"):
    phone.bring_up(title)
    phone.tap(phone.below(title, resource_id))
    phone.await_activity("MediaActivity")
    phone.element("media_toolbar")
    phone.await_text(title)


def await_bars(phone, are_shown):
    deadline = time.monotonic() + 10
    while (view(phone, "media_toolbar") is not None) != are_shown:
        assert time.monotonic() < deadline, f"The bars should {'' if are_shown else 'not '}be there"
        time.sleep(0.3)


def tap_middle(phone, times=1):
    _, _, width, height = bounds(phone.nodes()[0])
    # Android does not take two taps for a double tap if there is no time at all between them. On Android 6 the command alone
    # takes too much of it, so it does not wait for the first one.
    phone.adb("shell", " & sleep 0.1; ".join([f"input tap {width // 2} {height // 2}"] * times) + "; wait")


def check_picture(phone, fixture):
    """The buttons of the post work in the viewer, too, and the screen below shows what they did."""
    open_home(phone)
    open_picture(phone, "A picture")
    assert view(phone, "media_caption").get("text") == "A passing train", f"The caption is missing: {phone.texts()}"
    assert "1/1" not in phone.texts(), "One picture needs no number"
    tap_middle(phone)
    await_bars(phone, False)
    tap_middle(phone)
    await_bars(phone, True)

    fixture.asked.clear()
    phone.element("post_upvote", tap=True)
    fixture.await_request("Voting", "post/like", post_id=51, score=1)
    phone.element("post_save", tap=True)
    fixture.await_request("Saving", "post/save", post_id=51, save=True)
    phone.element("Undo Upvote")
    back(phone)
    phone.await_activity("MediaActivity", active=False)
    phone.bring_up("A picture")
    phone.element("Undo Upvote")

    open_picture(phone, "A picture")
    phone.element("post_comments", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Tea comment")
    phone.element("A passing train", tap=True)
    phone.await_activity("MediaActivity")
    phone.element("post_comments", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("Tea comment")
    back(phone)
    phone.await_activity("MainActivity")
    print("A post's buttons work in the viewer, and its comments are only opened once.", flush=True)


def check_closing(phone, fixture):
    open_home(phone)
    open_picture(phone, "A picture")
    phone.swipe((0.5, 0.5), (0.5, 0.55), 400)
    time.sleep(1)
    phone.await_activity("MediaActivity")
    phone.element("media_toolbar")
    # What is enlarged moves with the finger instead.
    tap_middle(phone, times=2)
    time.sleep(1)
    phone.swipe((0.5, 0.4), (0.5, 0.75), 300)
    time.sleep(1)
    phone.await_activity("MediaActivity")
    tap_middle(phone, times=2)
    time.sleep(1)
    for start, end in ((0.4, 0.75), (0.6, 0.25)):
        phone.swipe((0.5, start), (0.5, end), 300)
        phone.await_activity("MediaActivity", active=False)
        phone.element("A passing train", tap=True)
        phone.await_activity("MediaActivity")
    with phone.preferences(swipe_vertically_to_go_back_from_media=False):
        open_home(phone)
        open_picture(phone, "A picture")
        phone.swipe((0.5, 0.4), (0.5, 0.75), 300)
        time.sleep(1)
        phone.await_activity("MediaActivity")
        phone.element("Navigate up", tap=True)
        phone.await_activity("MainActivity")
    print("Swiping up or down closes the viewer, but not while the picture is enlarged or if the setting is off.", flush=True)


def check_gallery(phone, fixture):
    open_home(phone)
    phone.bring_up("A gallery")
    left, top, right, bottom = bounds(phone.below("A gallery", "post_gallery_pages"))
    middle = str((top + bottom) // 2)
    phone.adb("shell", "input", "swipe", str(right - 40), middle, str(left + 40), middle, "200")
    phone.await_text("2/3")
    phone.adb("shell", "input", "tap", str((left + right) // 2), middle)
    phone.await_activity("MediaActivity")

    def turn(is_forward, page, caption):
        phone.swipe(*((0.85, 0.5), (0.15, 0.5))[::1 if is_forward else -1], 200)
        phone.await_text(page)
        phone.await_text(caption)
    phone.await_text("2/3")
    phone.await_text("Two")
    turn(True, "3/3", "Three")
    turn(True, "3/3", "Three")
    with phone.landscape():
        phone.await_text("3/3")
        top, bottom = bounds(view(phone, "media_top"))[3], bounds(view(phone, "media_bottom"))[1]
        height = bounds(phone.nodes()[0])[3]
        assert bottom - top > 0.4 * height, f"The bars leave {bottom - top} of {height} pixels for the picture"
    turn(False, "2/3", "Two")
    turn(False, "1/3", "One")
    print("A gallery opens on the page that was tapped, and stays on its page when the screen turns.", flush=True)


def count_frames(phone):
    """How many frames the app has drawn so far. The light image draws nothing."""
    return int(re.search(r"Total frames rendered: (\d+)", phone.adb("shell", "dumpsys", "gfxinfo", phone.app))[1])


def check_moving(phone, fixture):
    for title, moves in (("A picture", False), ("A GIF", True), ("A moving WebP", True)):
        if phone.api_level < 28 and title == "A moving WebP":
            continue  # Android cannot read them before version 9.
        open_home(phone)
        phone.bring_up(title)
        phone.tap(phone.below(title, "post_picture"))
        phone.await_activity("MediaActivity")
        time.sleep(3)
        shown = [part for part in ("picture_simple", "picture_whole", "picture_failure", "picture_progress") if view(phone, part) is not None]
        assert shown == ["picture_simple" if moves else "picture_whole"], f"{title!r} is shown by {shown}"
        before = count_frames(phone)
        if before == 0:
            continue
        time.sleep(3)
        frames = count_frames(phone) - before
        # The pictures change ten times a second.
        assert frames > 10 if moves else frames < 5, f"{title!r} had {frames} frames in three seconds"
        print(f"{title}: {frames} frames in three seconds", flush=True)
    print("What moves is known by its content, not by its name.", flush=True)


def check_failures(phone, fixture):
    open_home(phone)
    open_picture(phone, "A late picture")
    phone.await_text("Error loading the image. Tap to retry.")
    fixture.media["late.png"] = "image/png", png_image(120, 80)
    phone.element("picture_failure", tap=True)
    phone.await_text("Error loading the image", gone=True)
    del fixture.media["late.png"]
    back(phone)
    # The light image has no network, so nobody is asked about this video.
    phone.bring_up("A lost video")
    phone.tap(phone.below("A lost video", "post_picture"))
    phone.await_activity("MediaActivity")
    phone.await_text("Tap to retry.", timeout=40)
    phone.element("media_failure", tap=True)
    phone.await_text("Tap to retry.", timeout=40)
    print("What could not be loaded says so, and a tap tries again.", flush=True)


def check_settings(phone, fixture):
    with phone.preferences(show_media_bars_at_first=False, hide_media_captions=True, use_bottom_toolbar_in_media_viewer=True):
        open_home(phone)
        phone.bring_up("A picture")
        phone.tap(phone.below("A picture", "post_picture"))
        phone.await_activity("MediaActivity")
        time.sleep(1)
        await_bars(phone, False)
        tap_middle(phone)
        await_bars(phone, True)
        height = bounds(phone.nodes()[0])[3]
        assert bounds(view(phone, "media_toolbar"))[1] > height / 2, "The toolbar is not at the bottom"
        assert "A passing train" not in phone.texts(), "The caption is there although it is switched off"
    print("The viewer follows its settings.", flush=True)


def saved(phone, collection):
    """Folder, name and type of each file that the app has saved."""
    rows = phone.adb("shell", "content", "query", "--uri", f"content://media/external/{collection}/media", "--projection",
                     "_display_name:mime_type:_data")
    found = (re.search(r"_display_name=(.*), mime_type=(.*), _data=.*?/((?:Pictures|Movies)/Continuity\S*)/", row) for row in rows.splitlines())
    return {file.groups() for file in found if file}


def forget_saved(phone):
    for collection in ("images", "video"):
        phone.adb("shell", "content", "delete", "--uri", f"content://media/external/{collection}/media", "--where", "\"_data LIKE '%/Continuity/%'\"")


def await_saved(phone, collection, *wanted):
    deadline = time.monotonic() + 30
    while (found := saved(phone, collection)) != set(wanted):
        assert time.monotonic() < deadline, f"The {collection} are {found}, not {wanted}: {notices(phone)}"
        time.sleep(0.5)


def notices(phone):
    """Title and text of the notifications."""
    log = phone.adb("shell", "dumpsys", "notification", "--noredact")
    records = [record for record in log.split("NotificationRecord(")[1:] if f"pkg={phone.app} " in record]
    return {tuple((re.search(rf"android\.{name}=\w+ \((.*)\)", record) or [None, ""])[1] for name in ("title", "text")) for record in records}


def await_notice(phone, title, text, timeout=30):
    deadline = time.monotonic() + timeout
    while not any(notice[0] == title and text in notice[1] for notice in notices(phone)):
        assert time.monotonic() < deadline, f"No notification has {title!r} and {text!r}: {notices(phone)}"
        time.sleep(0.5)


def download(phone):
    phone.element("Download", tap=True)
    # Before Android 10, the user has to agree once.
    if phone.api_level < 29 and "WRITE_EXTERNAL_STORAGE: granted=true" not in phone.adb("shell", "dumpsys", "package", phone.app):
        phone.element("com.android.packageinstaller:id/permission_allow_button", tap=True)


def check_downloads(phone, fixture):
    forget_saved(phone)
    open_home(phone)
    open_picture(phone, "A picture")
    download(phone)
    # The post calls it a JPEG, but it is not.
    await_saved(phone, "images", ("sample-51.png", "image/png", "Pictures/Continuity"))
    await_notice(phone, "sample-51.png", "Downloaded")
    download(phone)
    await_saved(phone, "images", *((name, "image/png", "Pictures/Continuity") for name in ("sample-51.png", "sample-51 (1).png")))

    forget_saved(phone)
    with phone.preferences(separate_folder_for_each_subreddit=True):
        open_home(phone)
        phone.bring_up("A GIF")
        phone.tap(phone.below("A GIF", "post_picture"))
        download(phone)
        await_saved(phone, "images", ("linux-53.gif", "image/gif", "Pictures/Continuity/linux"))

    # Some servers send a page instead of the file. That is not a video.
    open_home(phone)
    fixture.media["film.mp4"] = "text/html", b"<html>Please sign in</html>"
    download_film(phone)
    await_notice(phone, "sample-57.mp4", "Download failed")
    fixture.media["film.mp4"] = "video/mp4", FILM.read_bytes()
    fixture.file_seconds = 6
    download(phone)
    await_notice(phone, "sample-57.mp4", " / ")
    print(f"While it goes on: {notices(phone)}", flush=True)
    await_saved(phone, "video", ("sample-57.mp4", "video/mp4", "Movies/Continuity"))
    await_notice(phone, "sample-57.mp4", "Downloaded")
    forget_saved(phone)
    print("Files are saved under their own type, each in its place, and a page is not taken for a file.", flush=True)


def download_film(phone):
    """The video does not play yet, so the screen can be read."""
    phone.bring_up("A film")
    phone.tap(phone.below("A film", "post_picture"))
    phone.await_activity("MediaActivity")
    phone.await_text("could not be loaded")
    download(phone)


def shared_files(phone):
    folder = f"/data/data/{phone.app}/cache/shared"
    return set(phone.adb("shell", f"ls {folder} 2>/dev/null || true").split())


def check_sharing(phone, fixture):
    folder = f"/data/data/{phone.app}/cache/shared"

    def await_copy():
        deadline = time.monotonic() + 20
        while shared_files(phone) != {"sample-51.png"}:
            assert time.monotonic() < deadline, f"The copies are {shared_files(phone)}"
            time.sleep(0.5)
    phone.adb("shell", f"rm -rf {folder}")
    open_home(phone)
    open_picture(phone, "A picture")
    phone.menu("Copy Picture")
    await_copy()
    # It gets the date of a part of Android.
    phone.adb("shell", f"cd {folder} && mv sample-51.png old.png && touch -r /system/build.prop old.png")
    with phone.share_sheet():
        phone.menu("Share Picture")
        await_copy()
    print("Pictures can be copied and shared, and older copies are cleaned up.", flush=True)


def open_post(phone, ident, text):
    phone.start("ViewPostDetailActivity", "--activity-clear-task", "--ei", "EPI", str(ident))
    phone.await_text(text)


def await_caption(phone, caption):
    """Waits for a picture or a video that a text shows."""
    phone.await_activity("MediaActivity")
    phone.element("media_caption")
    assert view(phone, "media_caption").get("text") == caption, f"The caption is not {caption!r}: {phone.texts()}"
    assert view(phone, "post_upvote") is None, "What a text shows has no buttons for votes"


def check_text(phone, fixture):
    """What a text shows opens with its description."""
    open_post(phone, 58, "Some words")
    text = next(node for node in phone.nodes() if "Some words" in node.get("text", ""))
    left, top, right, bottom = bounds(text)
    phone.adb("shell", "input", "tap", str(left + 60), str((top + bottom) // 2))
    await_caption(phone, "A cat")

    # The video is not there, so its description is.
    open_post(phone, 59, "Look")
    text = next(node for node in phone.nodes() if "A train" in node.get("text", ""))
    left, top, right, bottom = bounds(text)
    phone.adb("shell", "input", "tap", str(left + 40), str(bottom - 10))
    await_caption(phone, "A train")
    phone.element("video_failure")
    open_home(phone)
    phone.bring_up("A film in a text")
    phone.tap(phone.below("A film in a text", "post_media"))
    phone.await_activity("MediaActivity")
    phone.element("video_failure")

    # The text draws its tables itself.
    open_post(phone, 62, "A table")
    text = phone.element("comment_text")
    assert text.get("content-desc") == "Animal Place\nA dog Here", f"A screen reader says {text.get('content-desc')!r}"
    left, top, right, bottom = bounds(text)
    place = str(left + (right - left) // 4), str(bottom - 40)
    phone.adb("shell", "input", "swipe", *place, *place, "900")
    phone.element(f"{fixture.origin}/pictrs/image/200x101.png")
    back(phone)
    phone.await_text("Copy Link", gone=True)
    phone.adb("shell", "input", "tap", *place)
    await_caption(phone, "A dog")
    print("Pictures and videos in a text open with their descriptions.", flush=True)


def check_sizes(phone, fixture):
    """Pictures in comments are as large as on Lemmy's website: two fifths of the screen high at most, and an emoji of the instance no
    wider than four letters are high."""
    def height(text):
        _, top, _, bottom = bounds(phone.element(text))
        return bottom - top

    def await_height(text, wanted):
        deadline = time.monotonic() + 15
        while abs((found := height(text)) - wanted) > 3:
            assert time.monotonic() < deadline, f"{text!r} is {found} pixels high, not {wanted}"
            time.sleep(0.5)
    unit = phone.density()
    screen = bounds(phone.nodes()[0])[3]
    open_post(phone, 60, "Small ones")
    phone.element("Two dots")
    time.sleep(2)
    space = height("A dot") - 40 * unit
    assert 0 <= space < 20 * unit, f"'A dot' has {space} pixels around it"
    await_height("Two dots", space + 80 * unit)
    # A small screen only has the top of it until then.
    phone.swipe((0.5, 0.7), (0.5, 0.4))
    emoji = height("An emoji") - space
    assert 40 * unit < emoji < 80 * unit, f"The emoji is {emoji} pixels high"
    open_post(phone, 61, "A tower")
    await_height("So high", space + 0.4 * screen)
    print(f"Pictures in comments have the right size; an emoji is {emoji:.0f} pixels high.", flush=True)


def drawn(phone):
    """The edges of what is not black on the screen: left, top, right and bottom."""
    data = subprocess.check_output(phone.command + ["exec-out", "screencap"])
    width, height = struct.unpack("<II", data[:8])
    pixels = data[len(data) - 4 * width * height:]
    # The amount of blue in each point, of which the fixture's pictures have some everywhere
    rows = [pixels[4 * width * row + 2:4 * width * (row + 1):4] for row in range(height)]
    filled = [row for row in range(height) if rows[row].strip(b"\0")]
    assert filled, "The screen is black"
    return (min(width - len(rows[row].lstrip(b"\0")) for row in filled), filled[0],
            max(len(rows[row].rstrip(b"\0")) for row in filled), filled[-1] + 1)


def await_drawn(phone, width, height):
    """Waits until a picture of this size is drawn in the middle of the screen, as large as fits."""
    _, _, right, bottom = bounds(phone.nodes()[0])
    scale = min(right / width, bottom / height)
    wanted = [(whole + sign * size * scale) / 2 for sign in (-1, 1) for whole, size in ((right, width), (bottom, height))]
    deadline = time.monotonic() + 15
    while True:
        found = drawn(phone)
        if all(abs(edge - place) <= 2 for edge, place in zip(found, wanted)):
            return
        assert time.monotonic() < deadline, f"The picture is drawn at {found}, not at {wanted}"
        time.sleep(0.5)


def check_drawing(phone, fixture):
    open_home(phone)
    for title, width, height in (("A picture", 640, 360), ("A gallery", 400, 400)):
        open_picture(phone, title)
        tap_middle(phone)
        await_bars(phone, False)
        await_drawn(phone, width, height)
        with phone.landscape():
            await_bars(phone, False)
            await_drawn(phone, width, height)
        back(phone)
        phone.await_activity("MainActivity")
    print("Pictures fill the screen and are in its middle, also after it is turned.", flush=True)


def check_shade(phone, fixture):
    """Uses the buttons of the notifications."""
    def press(label):
        phone.show_notifications()
        try:
            phone.element(label, tap=True, timeout=10)
        except AssertionError:
            # It shows its buttons when it is pulled down, too.
            left, top, right, bottom = bounds(phone.element("sample-57.mp4"))
            phone.adb("shell", "input", "swipe", str(left), str(bottom), str(left), str(bottom + 400), "600")
            phone.element(label, tap=True)
    forget_saved(phone)
    open_home(phone)
    download_film(phone)
    await_notice(phone, "sample-57.mp4", "Download failed")
    fixture.media["film.mp4"] = "video/mp4", FILM.read_bytes()
    press("Retry")
    await_saved(phone, "video", ("sample-57.mp4", "video/mp4", "Movies/Continuity"))
    await_notice(phone, "sample-57.mp4", "Downloaded")
    press("Delete")
    await_saved(phone, "video")
    phone.show_notifications(False)
    fixture.file_seconds = 40
    download(phone)
    await_notice(phone, "sample-57.mp4", " / ")
    press("Cancel")
    deadline = time.monotonic() + 15
    while notices(phone):
        assert time.monotonic() < deadline, f"There are still notifications: {notices(phone)}"
        time.sleep(0.5)
    phone.show_notifications(False)
    await_saved(phone, "video")
    print("A download can be repeated, deleted and cancelled from its notification.", flush=True)


def main():
    parser = add_only(check_parser(__doc__))
    parser.add_argument("--complete-image", action="store_true", help="check what the light image cannot show instead")
    args = parser.parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT, FileHandler)
        add_posts(fixture)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            steps = (check_drawing, check_shade) if args.complete_image else (
                check_picture, check_closing, check_gallery, check_moving, check_failures, check_settings, check_text, check_sizes,
                check_sharing, check_downloads)
            run_steps(args, (phone, fixture), *steps)


if __name__ == "__main__":
    main()
