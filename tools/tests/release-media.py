#!/usr/bin/env python3
"""Exercise the Android media composer, Markdown attachment picker and theme settings."""

import argparse
from email.parser import BytesParser
from email.policy import default
import json
from pathlib import Path
import struct
import tempfile
from urllib.parse import urlsplit
from xml.etree import ElementTree
import zlib

from android_ui import APP, Emulator, serve_fixture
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
        xml = phone.adb("shell", "cat", f"/data/data/{APP}/shared_prefs/{APP}_preferences.xml")
        entry = ElementTree.fromstring(xml).find("./string[@name='theme']")
        return entry.text if entry is not None else "2"

    start = selection()
    labels = {"0": "Light Theme", "1": "Dark Theme", "2": "Set by Battery Saver"}
    for mode in ("1", "0", start):
        phone.element("Theme", tap=True, resource_id="android:id/title")
        phone.element(labels[mode], tap=True)
        phone.element("Amoled Dark")
        if selection() != mode:
            raise AssertionError(f"Theme setting failed to persist {labels[mode]}")
    phone.start("MainActivity")
    phone.element("toolbar")
    print("Light and dark theme changes passed.", flush=True)


def check_composers(phone, fixture, video, image):
    folder = f"Android/data/{APP}/files/continuity-test"
    phone.adb("shell", "mkdir", "-p", "/sdcard/" + folder)
    phone.adb("push", str(video), f"/sdcard/{folder}/sample.webm")
    uri = f"content://{APP}.provider/external_app_storage/{folder}/sample.webm"
    phone.start("PostImageActivity", "-d", uri, "--es", "ESN", "sample")
    phone.element("sample")
    phone.enter("post_title_edit_text_post_image_activity", "SampleVideo")
    phone.element("action_send_post_image_activity", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.element("SampleVideo")
    if ("upload", "video/webm") not in fixture.events or ("publish", "video") not in fixture.events:
        raise AssertionError("The uploaded bytes and created video post must both match")
    print("Video upload and publication passed.", flush=True)

    device_path = "/sdcard/Download/" + IMAGE_NAME
    phone.adb("push", str(image), device_path)
    phone.adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file://" + device_path)
    phone.start("CommentActivity", "--ei", "EPIK", "21")
    phone.element("Upload an image", tap=True)
    phone.element("upload_button_uploaded_images_bottom_sheet_fragment", tap=True)
    # The system chooser can offer the Documents provider alongside Gallery.
    foreground = phone.adb("shell", "dumpsys", "activity", "activities")
    if any("ChooserActivity" in line for line in foreground.splitlines() if "mResumedActivity:" in line):
        phone.element("Documents", tap=True)
    phone.await_activity("DocumentsActivity")
    # Android 6 omits image filenames from the accessibility tree in grid mode.
    phone.element("More options", tap=True)
    try:
        phone.element("List view", tap=True, timeout=6)
    except AssertionError:
        phone.element("Grid view")
        phone.adb("shell", "input", "keyevent", "4")
    phone.element(IMAGE_NAME, tap=True)
    markdown = f"![{Path(IMAGE_NAME).stem}](<{fixture.origin}/pictrs/image/attachment.png>)"
    phone.element(markdown)
    phone.element("action_send_comment_activity", tap=True)
    phone.await_activity("CommentActivity", active=False)
    if ("upload", "image/png") not in fixture.events or ("publish", "comment", markdown) not in fixture.events:
        raise AssertionError("The selected image and its Markdown comment must both reach the instance")
    print("Comment image attachment and submission passed.", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable rooted Android 6 emulator with English locale")
    parser.add_argument("--video", required=True, type=Path, help="Small local WebM clip for the test instance")
    args = parser.parse_args()
    phone = Emulator(args.serial)
    phone.check_disposable()
    # Close unfinished external pickers before a retry on the same disposable AVD.
    phone.adb("shell", "am", "force-stop", APP)
    phone.adb("shell", "input", "keyevent", "3")
    with tempfile.TemporaryDirectory() as temp_dir:
        image = Path(temp_dir) / IMAGE_NAME
        image.write_bytes(png_sample())
        with serve_fixture(phone, InboxFixture(GUEST_PORT, MediaHandler), GUEST_PORT) as fixture:
            fixture.assets = {"video/webm": args.video.read_bytes(), "image/png": image.read_bytes()}
            phone.sign_in("tester", fixture.origin)
            check_theme(phone)
            check_composers(phone, fixture, args.video, image)


if __name__ == "__main__":
    main()
