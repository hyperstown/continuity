#!/usr/bin/env python3
"""Check videos that play in the feed and on a post's page: their box has the shape of the video, a tap opens the video in full screen and
plays it there, and a video with sound has a sound button. Uses sample videos from the Android emulator package."""

import argparse
import os
import re
import struct
import time
from pathlib import Path
from urllib.parse import parse_qs, urlsplit
from xml.etree import ElementTree

import android_ui
from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture

GUEST_PORT = 19142
SAMPLES = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk")) / "emulator/resources"
# File, width and height as shown. The square one is listed first: it has the sound track.
VIDEOS = {"square": ("default.mp4", 1080, 1080), "landscape": ("default360.mp4", 1280, 720), "portrait": ("default360.mp4", 720, 1280)}
# The card layouts, and the id their video box ends with.
LAYOUTS = {"card": ("0", "video_type_autoplay"), "card 2": ("3", "card_2_video_autoplay"),
           "card 3": ("4", "card_3_video_type_autoplay")}
MAX_SHARE_OF_WINDOW_HEIGHT = 0.8
FIRST_POST = 40  # The videos' posts are numbered from here, in the order of the feed.


def turned(video):
    """The video with the mark that it has to be turned by 90 degrees, which is how phones store upright recordings."""
    video = bytearray(video)
    for header in re.finditer(b"tkhd", bytes(video)):
        end = header.start() - 4 + int.from_bytes(video[header.start() - 4:header.start()], "big")
        width, height = struct.unpack(">II", video[end - 8:end])
        if width and height:  # Sound tracks have no size.
            video[end - 44:end - 8] = struct.pack(">9i", 0, 1 << 16, 0, -1 << 16, 0, 0, height, 0, 1 << 30)
    return bytes(video)


class VideoHandler(Handler):
    def video(self, ident):
        name = self.server.order[ident - FIRST_POST]
        view = self.server.vote_view("post", "Upvoted")
        view["post"].update(id=ident, name=f"A {name} video", url=f"{self.server.origin}/media/{name}.mp4",
                            url_content_type="video/mp4", ap_id=f"{self.server.origin}/post/{ident}")
        return view

    def do_GET(self):
        uri = urlsplit(self.path)
        query = parse_qs(uri.query)
        name = uri.path.removeprefix("/media/").removesuffix(".mp4")
        if name in VIDEOS and uri.path.startswith("/media/"):
            data = (SAMPLES / VIDEOS[name][0]).read_bytes()
            if name == "portrait":
                data = turned(data)
            first = re.match(r"bytes=(\d+)-", self.headers.get("Range", ""))
            start = int(first[1]) if first else 0
            self.send_response(206 if first else 200)
            self.send_header("Content-Type", "video/mp4")
            self.send_header("Content-Length", str(len(data) - start))
            if first:
                self.send_header("Content-Range", f"bytes {start}-{len(data) - 1}/{len(data)}")
            self.end_headers()
            try:
                self.wfile.write(data[start:])
            except ConnectionError:
                pass  # The player closes a stream it no longer needs.
            return
        if uri.path == "/api/v3/post/list":
            rows = [self.video(FIRST_POST + place) for place in range(len(self.server.order))]
            return self.send_json(200, {"posts": rows if query.get("page", ["1"]) == ["1"] and "page_cursor" not in query else []})
        if uri.path == "/api/v3/post":
            return self.send_json(200, {"post_view": self.video(int(query["id"][0])), "moderators": [], "cross_posts": []})
        return super().do_GET()


class View:
    def __init__(self, name, ident, visible, bounds):
        self.name, self.id, self.visible, self.bounds = name, ident, visible, bounds
        self.width, self.height = bounds[2] - bounds[0], bounds[3] - bounds[1]
        self.center = (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2


def views(phone):
    """The top screen's views, from the activity manager: UI dumps wait for the screen to rest, which a video never does."""
    dump = phone.adb("shell", "dumpsys", "activity", "top")
    start = dump.rindex("View Hierarchy:")
    found, parents = [], []
    for line in dump[start:].splitlines()[1:]:
        node = re.match(r"( +)([\w.$]+)\{\w+ (\S)\S* \S+ (-?\d+),(-?\d+)-(-?\d+),(-?\d+)(?: #\w+(?: \S*?id/(\w+))?)?", line)
        if not node:
            if found and not line.startswith("        "):
                break
            continue
        depth = len(node[1])
        while parents and parents[-1][0] >= depth:
            parents.pop()
        left, top, visible = parents[-1][1:] if parents else (0, 0, True)
        box = left + int(node[4]), top + int(node[5]), left + int(node[6]), top + int(node[7])
        visible = visible and node[3] == "V"
        found.append(View(node[2], node[8], visible, box))
        parents.append((depth, box[0], box[1], visible))
    return found


def find(phone, ident, timeout=20, accept=lambda view: True):
    deadline = time.monotonic() + timeout
    while True:
        matches = [v for v in views(phone) if v.id == ident and v.visible]
        if matches and accept(matches[0]):
            return matches[0]
        if time.monotonic() > deadline:
            raise AssertionError(f"{ident}: {[v.bounds for v in matches] or 'not on screen'}")
        time.sleep(0.5)


def tap(phone, view):
    phone.adb("shell", "input", "tap", *map(str, view.center))


def show_feed(phone, fixture, first, **preferences):
    fixture.order = [first] + [name for name in VIDEOS if name != first]
    phone.set_preferences(video_autoplay="2", mute_autoplaying_videos=True, **preferences)
    # Another check may have left a screen of the system, such as a chooser, on top of the app's.
    phone.start("MainActivity", "--activity-clear-task")


def check_box(phone, box, name, screen):
    _, width, height = VIDEOS[name]
    expected = min(box.width * height / width, MAX_SHARE_OF_WINDOW_HEIGHT * screen)
    return abs(box.height - expected) <= 3


def check_full_screen(phone, player):
    """Taps the playing video, then pauses the full-screen player to read how far it got."""
    tap(phone, player)
    phone.await_activity("ViewVideoActivity", timeout=10)
    time.sleep(4)
    pause = [v for v in views(phone) if v.id == "exo_pause" and v.visible]
    if not pause:
        width, height = map(int, re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1])
        phone.adb("shell", "input", "tap", str(width // 2), str(height // 3))
        pause = [find(phone, "exo_pause", timeout=5)]
    tap(phone, pause[0])
    time.sleep(1)
    path = "/sdcard/continuity-video-ui.xml"
    phone.adb("shell", "uiautomator", "dump", path)
    texts = {node.get("resource-id", "").split("/")[-1]: node.get("text")
             for node in ElementTree.fromstring(phone.adb("exec-out", "cat", path)).iter("node")}
    position, duration = texts.get("exo_position"), texts.get("exo_duration")
    if not duration or duration == "00:00" or not position or position == "00:00":
        raise AssertionError(f"The full-screen player does not play: {position} of {duration}")
    return f"{position} of {duration}"


def check_post(phone, fixture, screen):
    """A post's own page plays its video in the same kind of box."""
    for ident, name in enumerate(fixture.order, FIRST_POST):
        phone.start("ViewPostDetailActivity", "--activity-clear-task", "--ei", "EPI", str(ident))
        box = find(phone, "aspect_ratio_frame_layout_item_post_detail_video_autoplay",
                   accept=lambda view: check_box(phone, view, name, screen))
        print(f"post: the {name} video's box is {box.width}x{box.height}", flush=True)
    played = check_full_screen(phone, find(phone, "player_view_item_post_detail_video_autoplay"))
    print(f"post: a tap plays the video in full screen, {played}", flush=True)


def main():
    global APP
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable rooted emulator with English locale")
    parser.add_argument("--app", default=APP, help="Application id, for example the .debug variant")
    parser.add_argument("--layout", action="append", choices=LAYOUTS, help="Check only this card layout. Can be repeated")
    args = parser.parse_args()
    APP = android_ui.APP = args.app
    android_ui.ACTIVITIES = args.app + "/eu.toldi.infinityforlemmy.activities."
    phone = Emulator(args.serial)
    phone.check_disposable()
    # The device is disposable: skip the system's one-time questions and notices, which cover the feed.
    phone.adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
    phone.adb("shell", "pm", "grant", APP, "android.permission.POST_NOTIFICATIONS")
    screen = int(re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1][1])
    with serve_fixture(phone, InboxFixture(GUEST_PORT, VideoHandler), GUEST_PORT) as fixture:
        phone.sign_in("tester", fixture.origin)
        for layout in args.layout or LAYOUTS:
            value, suffix = LAYOUTS[layout]
            frame = "aspect_ratio_frame_layout_item_post_" + suffix
            # The first layout checks every shape, the others one.
            for name in VIDEOS if layout == "card" else ["landscape"]:
                show_feed(phone, fixture, name, default_post_layout=value)
                box = find(phone, frame, accept=lambda view: check_box(phone, view, name, screen))
                print(f"{layout}: the {name} video's box is {box.width}x{box.height}", flush=True)
                if name == "square":
                    find(phone, "corner_mute_button_autoplay_video", timeout=5)
                    print(f"{layout}: a video with sound has a sound button", flush=True)
            played = check_full_screen(phone, find(phone, "player_view_item_post_" + suffix))
            print(f"{layout}: a tap plays the video in full screen, {played}", flush=True)
        if not args.layout:
            check_post(phone, fixture, screen)


if __name__ == "__main__":
    main()
