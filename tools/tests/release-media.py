#!/usr/bin/env python3
"""Check that videos, pictures and fonts can be chosen with the device's own file picker, and the theme settings."""

from email.parser import BytesParser
from email.policy import default
import json
from pathlib import Path
import struct
import tempfile
import time
from urllib.parse import urlsplit
from xml.etree import ElementTree
import zlib

from android_ui import bounds, check_parser, serve_fixture, tested_app
from inbox_fixture import Handler, InboxFixture

GUEST_PORT = 19128
IMAGE_NAME = "Continuity-attachment.png"


def png_sample():
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))

    header = struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(b"\0\x31\x70\xab")) + chunk(b"IEND", b"")


class MediaHandler(Handler):
    def do_GET(self):
        path = urlsplit(self.path).path
        if path == "/api/v3/community":
            community = {"id": 2, "name": "sample", "title": "Sample", "actor_id": self.server.origin + "/c/sample",
                         "nsfw": False, "local": True, "hidden": False, "removed": False, "deleted": False,
                         "posting_restricted_to_mods": False, "instance_id": 1, "published": "2026-01-01T10:00:00Z"}
            self.send_json(200, {"community_view": {"community": community, "blocked": False,
                                                     "subscribed": "Subscribed"}, "moderators": []})
        elif path in ("/pictrs/image/sample.webm", "/pictrs/image/attachment.png"):
            mime = "image/png" if path.endswith(".png") else "video/webm"
            asset = self.server.assets[mime]
            self.send_response(200)
            self.send_header("Content-Type", mime)
            self.send_header("Content-Length", str(len(asset)))
            self.end_headers()
            self.wfile.write(asset)
        else:
            super().do_GET()

    def do_POST(self):
        if self.path not in ("/pictrs/image", "/api/v3/post", "/api/v3/comment"):
            return super().do_POST()
        if self.account() != self.server.owner:
            return self.send_json(403, {})
        data = self.rfile.read(int(self.headers["Content-Length"]))
        if self.path == "/pictrs/image":
            header = b"Content-Type: " + self.headers["Content-Type"].encode() + b"\r\n\r\n"
            parts = list(BytesParser(policy=default).parsebytes(header + data).iter_parts())
            if len(parts) != 1 or parts[0].get_param("name", header="content-disposition") != "images[]":
                return self.send_json(422, {})
            mime = parts[0].get_content_type()
            if mime not in self.server.assets or parts[0].get_payload(decode=True) != self.server.assets[mime]:
                return self.send_json(422, {})
            filename = "sample.webm" if mime == "video/webm" else "attachment.png"
            self.server.events.append(("upload", mime))
            return self.send_json(200, {"msg": "ok", "files": [{"file": filename, "delete_token": "fixture"}]})

        form = json.loads(data)
        if self.path == "/api/v3/post":
            url = self.server.origin + "/pictrs/image/sample.webm"
            if form.get("community_id") != 2 or form.get("name") != "SampleVideo" or form.get("url") != url:
                return self.send_json(422, {})
            view = self.server.vote_view("post", "Upvoted")
            view["post"].update(name=form["name"], url=url, url_content_type="video/webm")
            self.server.events.append(("publish", "video"))
            return self.send_json(200, {"post_view": view})

        if form.get("post_id") != 21 or self.server.origin + "/pictrs/image/attachment.png" not in form.get("content", ""):
            return self.send_json(422, {})
        view = self.server.vote_view("comment", "Upvoted")
        view["comment"]["content"] = form["content"]
        self.server.events.append(("publish", "comment", form["content"]))
        self.send_json(200, {"comment_view": view})


def check_theme(phone):
    phone.start("SettingsActivity")
    phone.await_activity("SettingsActivity")
    phone.element("Theme", tap=True, resource_id="android:id/title")
    phone.element("Amoled Dark")

    def selection():
        xml = phone.adb("shell", "cat", f"/data/data/{phone.app}/shared_prefs/{phone.app}_preferences.xml")
        entry = ElementTree.fromstring(xml).find("./string[@name='theme']")
        return entry.text if entry is not None else "2"

    start = selection()
    # Android has a dark theme of its own since version 10.
    has_dark_theme = phone.api_level >= 29
    labels = {"0": "Light Theme", "1": "Dark Theme", "2": "Device Default" if has_dark_theme else "Set by Battery Saver"}
    for mode in ("1", "0", start):
        phone.element("Theme", tap=True, resource_id="android:id/title")
        phone.element(labels[mode], tap=True)
        phone.element("Amoled Dark")
        if selection() != mode:
            raise AssertionError(f"Theme setting failed to persist {labels[mode]}")
    phone.start("MainActivity")
    phone.element("toolbar")
    print("Light and dark theme changes passed.", flush=True)


def add_file(phone, path, name):
    """Puts a file onto the device, as its newest one."""
    phone.adb("push", str(path), f"/sdcard/Download/{name}")
    phone.adb("shell", "touch", f"/sdcard/Download/{name}")
    phone.adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", f"file:///sdcard/Download/{name}")


def pick_file(phone, name, kind):
    """Chooses the newest file of a kind, "Photo" or "Video", with whatever this version of Android opens for that."""
    deadline = time.monotonic() + 60
    while True:
        found = phone.nodes()
        packages = {node.get("package") for node in found}
        # Newer versions have a picker for photos and videos, the others show all documents.
        if photos := [node for node in found if node.get("content-desc", "").startswith(kind + " taken")]:
            phone.tap(photos[0])
            if kind == "Photo":
                phone.element("Add (1)", tap=True)
            return
        if "com.android.documentsui" in packages or "com.google.android.documentsui" in packages:
            break
        # With a single provider Android can briefly show the chooser, then open Documents itself.
        if documents := [node for node in found if node.get("text") == "Documents"]:
            phone.tap(documents[0])
        if time.monotonic() > deadline:
            raise AssertionError(f"No file picker opened: {packages} {phone.texts()}")
        time.sleep(1)
    # Android 6 omits image filenames from the accessibility tree in grid mode.
    phone.element("More options", tap=True)
    try:
        phone.element("List view", tap=True, timeout=6)
    except AssertionError:
        # It is a list already, or the switch is not in this menu. Without an open menu, the key would close the picker.
        if not any(node.get("content-desc") == "More options" for node in phone.nodes()):
            phone.adb("shell", "input", "keyevent", "4")
    phone.element(name, tap=True)


def check_fonts(phone, folder):
    """A font from a file, whose letters are wider than those of the app's, and a file that has none."""
    phone.adb("pull", "/system/fonts/DroidSansMono.ttf", str(folder / "Own-font.ttf"))
    (folder / "No-font.txt").write_text("Words")

    def width():
        left, _, right, _ = bounds(phone.element("Title Font Family"))
        return right - left

    def await_width(is_right, what):
        deadline = time.monotonic() + 15
        while not is_right(found := width()):
            assert time.monotonic() < deadline, f"{what}: the label is {found} pixels wide, and was {usual} at first"
            time.sleep(0.5)

    def choose_family(name):
        phone.element("Font Family", tap=True, resource_id="android:id/title")
        phone.element("Cancel")
        # The list opens at the present choice. "Default" is its first entry and the own font its last one.
        start, end = (0.35, 0.65) if name == "Default" else (0.65, 0.35)
        for _ in range(8):
            if name in phone.texts():
                break
            phone.swipe((0.5, start), (0.5, end), 300)
        phone.element(name, tap=True, resource_id="android:id/text1")

    def choose_file(name):
        add_file(phone, folder / name, name)
        # The row above has the same words as its value.
        phone.element("Custom Font Family", tap=True, resource_id="android:id/title")
        pick_file(phone, name, "File")

    phone.open_setting("Interface", "Font")
    usual = width()
    choose_family("Custom Font Family")
    phone.element("Font Size")
    await_width(lambda found: found == usual, "Without a file")
    choose_file("Own-font.ttf")
    await_width(lambda found: found > usual, "With an own font")
    phone.element("Own-font.ttf")
    choose_file("No-font.txt")
    phone.element("Title Font Family")
    time.sleep(3)
    assert width() > usual, "A file without a font has taken the place of the one with a font"
    phone.element("Own-font.ttf")
    choose_family("Default")
    await_width(lambda found: found == usual, "Back to the app's font")
    choose_family("Custom Font Family")
    await_width(lambda found: found > usual, "Back to the own font")
    phone.open_setting("Interface", "Font")
    assert width() > usual, "The own font is gone after a new start"
    choose_family("Default")
    await_width(lambda found: found == usual, "At the end")
    print("An own font shows at once, and a file without a font does no harm.", flush=True)


def check_composers(phone, fixture, video, image):
    add_file(phone, video, "Continuity-clip.webm")
    form = json.dumps({"community": f"sample@127.0.0.1:{GUEST_PORT}"})
    phone.start("ComposePostActivity", "--es", "form", f"'{form}'")
    phone.element("Add a picture or video", tap=True)
    phone.element("Choose a Picture or Video", tap=True)
    pick_file(phone, "Continuity-clip.webm", "Video")
    phone.element(fixture.origin + "/pictrs/image/sample.webm")
    phone.enter("title", "SampleVideo")
    phone.element("action_send", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.element("SampleVideo")
    if ("upload", "video/webm") not in fixture.events or ("publish", "video") not in fixture.events:
        raise AssertionError("The uploaded bytes and created video post must both match")
    print("Video upload and publication passed.", flush=True)

    add_file(phone, image, IMAGE_NAME)
    phone.start("ComposeCommentActivity", "--ei", "post", "21", "--es", "permalink", f"{fixture.origin}/post/21")
    phone.element("Picture", tap=True)
    phone.element("Choose Pictures", tap=True)
    pick_file(phone, IMAGE_NAME, "Photo")
    markdown = f"![]({fixture.origin}/pictrs/image/attachment.png)"
    phone.element(markdown)
    # The same picture again does not need another upload.
    phone.element("Picture", tap=True)
    phone.element("Uploaded Picture 1", tap=True)
    phone.element(f"{markdown}\n{markdown}")
    phone.element("action_send", tap=True)
    phone.await_activity("ComposeCommentActivity", active=False)
    if fixture.events.count(("upload", "image/png")) != 1 or ("publish", "comment", f"{markdown}\n{markdown}") not in fixture.events:
        raise AssertionError(f"The selected image and its Markdown comment must both reach the instance: {fixture.events}")
    print("Comment image attachment and submission passed.", flush=True)


def main():
    parser = check_parser(__doc__)
    parser.add_argument("--video", required=True, type=Path, help="Small local WebM clip for the test instance")
    args = parser.parse_args()
    with tested_app(args) as phone:
        # Close unfinished external pickers before a retry on the same disposable AVD.
        phone.adb("shell", "input", "keyevent", "3")
        # The file picker begins in the folder where it was the last time.
        for package in phone.adb("shell", "pm", "list", "packages", "documentsui").split():
            phone.adb("shell", "pm", "clear", package.removeprefix("package:"))
        with tempfile.TemporaryDirectory() as temp_dir:
            image = Path(temp_dir) / IMAGE_NAME
            image.write_bytes(png_sample())
            with serve_fixture(phone, InboxFixture(GUEST_PORT, MediaHandler), GUEST_PORT) as fixture:
                fixture.assets = {"video/webm": args.video.read_bytes(), "image/png": image.read_bytes()}
                phone.clear_data()
                phone.sign_in("tester", fixture.origin)
                check_theme(phone)
                check_fonts(phone, Path(temp_dir))
                check_composers(phone, fixture, args.video, image)


if __name__ == "__main__":
    main()
