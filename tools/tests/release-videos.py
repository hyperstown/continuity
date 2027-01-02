#!/usr/bin/env python3
"""Check videos that play in the feed and on a post's page: their box has the shape of the video, a tap opens the video in full screen and
plays it there, and back in the feed it goes on from where it was. Only one video plays at a time. A video with sound has a sound button, and
only one that can be heard interrupts other apps. A video that cannot be loaded says so and can be tried again. If the user has set up a
proxy, no video is loaded past it. Lemmy's own videos have a still picture, and their files, which only come as a whole, are loaded once.
WebM videos start before all of the file is there. The next videos of the feed are loaded in advance. Uses sample videos from the Android
emulator package."""

import os
import re
import struct
import time
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
from inbox_fixture import Handler, InboxFixture
from webm_sample import make_webm

GUEST_PORT = 19142
SAMPLES = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk")) / "emulator/resources"
# File, width and height as shown. The square one is listed first: it has the sound track, and what is in it stands at its end.
VIDEOS = {"square": ("default.mp4", 1080, 1080), "landscape": ("default360.mp4", 1280, 720), "portrait": ("default360.mp4", 720, 1280)}
LATE = "late"  # A video that is missing at first.
LONG = "long"  # One of two minutes, as WebM.
LONG_FILE = make_webm(120, 1 << 15)
# The layouts that play videos, as the app's settings name them.
LAYOUTS = {"card": "0", "card 2": "3", "card 3": "4"}
MAX_SHARE_OF_WINDOW_HEIGHT = 0.8
FIRST_POST = 40  # The videos' posts are numbered from here, in the order of the feed.
PROXY = "eu.toldi.infinityforlemmy.proxy"  # The file with the settings for it
# Where the videos are: at a website that sends any part of them, or at an instance.
WEBSITE, INSTANCE = "/media/", "/pictrs/image/"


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
        kind = "webm" if name == LONG else "mp4"
        view["post"].update(id=ident, name=f"A {name} video", url=f"{self.server.origin}{self.server.folder}{name}.{kind}{self.server.mark}",
                            url_content_type=f"video/{kind}", ap_id=f"{self.server.origin}/post/{ident}")
        return view

    def send_whole_file(self, kind, data):
        """What instances do: they send all of it, whatever part the app asks for, and do not say how much that is."""
        self.protocol_version = "HTTP/1.1"
        self.send_response(200)
        for header in ("Content-Type", kind), ("Accept-Ranges", "bytes"), ("Transfer-Encoding", "chunked"), ("Connection", "close"):
            self.send_header(*header)
        self.end_headers()
        deadline = time.monotonic() + 90
        try:
            for start in range(0, len(data), 1 << 16):
                while start >= self.server.share * len(data) and time.monotonic() < deadline:
                    time.sleep(0.1)
                part = data[start:start + (1 << 16)]
                self.wfile.write(b"%x\r\n%b\r\n" % (len(part), part))
            self.wfile.write(b"0\r\n\r\n")
        except ConnectionError:
            pass

    def do_GET(self):
        self.server.asked.append(self.path)
        uri = urlsplit(self.path)
        query = parse_qs(uri.query)
        name, _, ending = uri.path.rpartition("/")[2].rpartition(".")
        if name in {*VIDEOS, LONG} and "thumbnail" in query:
            width, height = VIDEOS.get(name, VIDEOS["landscape"])[1:]
            return self.send_png(width // 4, height // 4)
        if name == LATE and self.server.is_late:
            return self.send_json(404, {"error": "not_found"})
        if name in {*VIDEOS, LATE, LONG} and ending in ("mp4", "webm"):
            data = LONG_FILE if name == LONG else (SAMPLES / VIDEOS["landscape" if name == LATE else name][0]).read_bytes()
            self.server.starts.append(int(re.match(r"bytes=(\d+)", self.headers.get("Range", "bytes=0"))[1]) / len(data))
            if name == "portrait":
                data = turned(data)
            return (self.send_whole_file if uri.path.startswith(INSTANCE) else self.send_file)(f"video/{ending}", data)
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
    deadline = time.monotonic() + 20
    while True:
        dump = phone.adb("shell", "dumpsys", "activity", "top")
        # A screen that is just starting does not answer in time on slow devices.
        start = dump.rfind("View Hierarchy:")
        if start >= 0:
            break
        if time.monotonic() > deadline:
            raise AssertionError(f"The screen does not tell what is on it: {dump[-500:]}")
        time.sleep(0.5)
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


def size(phone):
    """The width and height of the screen in pixels."""
    return tuple(map(int, re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1]))


def window_height(phone):
    """The height that the system leaves to the app."""
    return int(re.search(r"\bapp=\d+x(\d+)", phone.adb("shell", "dumpsys", "window", "displays"))[1])


def show_feed(phone, fixture, first, **preferences):
    fixture.order = [first] + [name for name in VIDEOS if name != first]
    phone.set_preferences(**preferences)
    # Another check may have left a screen of the system, such as a chooser, on top of the app's.
    phone.start("MainActivity", "--activity-clear-task")


def check_box(phone, box, name, screen):
    _, width, height = VIDEOS[name]
    expected = min(box.width * height / width, MAX_SHARE_OF_WINDOW_HEIGHT * screen)
    return abs(box.height - expected) <= 3


def open_full_screen(phone):
    left, top, right, bottom = find(phone, "post_video_player").bounds
    # Its middle may be above or below the screen.
    phone.adb("shell", "input", "tap", str((left + right) // 2), str((max(top, 0) + min(bottom, size(phone)[1])) // 2))
    phone.await_activity("MediaActivity", timeout=10)
    # The bars are there from the start. Until then, the screen has not been drawn.
    find(phone, "media_bars")


def pause_full_screen(phone):
    """Waits until the bars leave the video alone, which they do a while after it has started, and pauses it. Returns how far it got."""
    deadline = time.monotonic() + 30
    while any(view.id == "media_bars" and view.visible for view in views(phone)):
        if time.monotonic() > deadline:
            raise AssertionError("The bars still cover the video")
        time.sleep(0.5)
    width, height = size(phone)
    phone.adb("shell", "input", "tap", str(width // 2), str(height // 3))
    for _ in range(2):
        tap(phone, find(phone, "exo_pause", timeout=5))
        time.sleep(1)
        texts = {node.get("resource-id", "").split("/")[-1]: node.get("text") for node in phone.nodes()}
        position, duration = texts.get("exo_position"), texts.get("exo_duration")
        if duration and duration != "00:00" and position and position != "00:00":
            return f"{position} of {duration}"
        # It may just have begun again.
        tap(phone, find(phone, "exo_play", timeout=5))
        time.sleep(2)
    raise AssertionError(f"The full-screen player does not play: {position} of {duration}")


def check_layouts(phone, fixture, screen):
    for layout, value in LAYOUTS.items():
        # The first layout checks every shape, the others one.
        for name in VIDEOS if layout == "card" else ["landscape"]:
            show_feed(phone, fixture, name, default_post_layout=value)
            box = find(phone, "post_video_frame", accept=lambda view: check_box(phone, view, name, screen))
            print(f"{layout}: the {name} video's box is {box.width}x{box.height}", flush=True)
            if name == "square":
                find(phone, "post_video_sound", timeout=5)
                print(f"{layout}: a video with sound has a sound button", flush=True)
        open_full_screen(phone)
        print(f"{layout}: a tap plays the video in full screen, {pause_full_screen(phone)}", flush=True)


def requests(fixture, name):
    """How often a video's file has been asked for."""
    return sum(f"/{name}." in path and "thumbnail=" not in path for path in fixture.asked)


def await_video(fixture, name, timeout):
    """Waits until a video is asked for, which is when it starts for the first time. Returns how many seconds that took."""
    start = time.monotonic()
    while not requests(fixture, name):
        if time.monotonic() > start + timeout:
            raise AssertionError(f"The {name} video is not loaded, only {fixture.asked}")
        time.sleep(0.2)
    return time.monotonic() - start


def check_turns(phone, fixture, screen):
    """One after the other: the first that can be seen well enough, the next one after its end, and another one after scrolling."""
    width = size(phone)[0]
    height = width * 5 // 2
    before = re.search(r"Override size: (\S+)", phone.adb("shell", "wm", "size"))
    # Not videos that the app has kept, so that each is asked for as soon as it plays.
    fixture.mark = f"?{time.time()}"
    try:
        # High enough for two of them.
        phone.adb("shell", "wm", "size", f"{width}x{height}")
        fixture.asked.clear()
        show_feed(phone, fixture, "landscape", default_post_layout=LAYOUTS["card"], loop_video=False, preload_videos="0")
        await_video(fixture, "landscape", timeout=20)
        seconds = await_video(fixture, "square", timeout=25)
        if seconds < 5:
            raise AssertionError(f"The second video starts after {seconds:.1f} seconds, while the first one still plays")
        print(f"The second video starts after the first one, {seconds:.1f} seconds later", flush=True)
        for _ in range(5):
            phone.adb("shell", "input", "swipe", *map(str, (width // 2, height * 3 // 4, width // 2, height // 4, 400)))
            time.sleep(1)
            if requests(fixture, "portrait"):
                break
        await_video(fixture, "portrait", timeout=5)
        print("Another one plays after scrolling", flush=True)
    finally:
        phone.adb("shell", "wm", "size", before[1] if before else "reset")
        phone.set_preferences(loop_video=True, preload_videos=None)


def is_heard(phone):
    """Whether the app has asked other apps to be quiet."""
    dump = phone.adb("shell", "dumpsys", "audio")
    stack = dump[dump.index("Audio Focus stack entries"):]
    return phone.app in stack[:stack.index("\n\n")]


def check_sound(phone, fixture, screen):
    # The round button lies over the lower right corner of the video, where its sound button is.
    show_feed(phone, fixture, "square", default_post_layout=LAYOUTS["card"], mute_autoplaying_videos=True, hide_fab_in_post_feed=True)
    button = find(phone, "post_video_sound")
    if is_heard(phone):
        raise AssertionError("A muted video interrupts other apps")
    tap(phone, button)
    deadline = time.monotonic() + 5
    while not is_heard(phone):
        if time.monotonic() > deadline:
            raise AssertionError("A video with sound does not interrupt other apps")
        time.sleep(0.2)
    print("Only a video that can be heard interrupts other apps", flush=True)


def pause_at_once(phone):
    """Pauses the video in full screen, whose controls are there at first. Returns how many seconds of it have been played."""
    for is_last in False, True:
        tap(phone, find(phone, "exo_pause"))
        try:
            find(phone, "exo_play", timeout=2)
            break
        except AssertionError:
            # The controls can go away just before the tap, which only brings them back then.
            if is_last:
                raise
    minutes, seconds = phone.element("exo_position").get("text").split(":")
    return int(minutes) * 60 + int(seconds)


def check_place(phone, fixture, screen):
    """The video goes on from the same place in full screen, and back in the feed as well."""
    show_feed(phone, fixture, "landscape", default_post_layout=LAYOUTS["card"])
    find(phone, "post_video_frame", accept=lambda view: check_box(phone, view, "landscape", screen))
    time.sleep(5)
    open_full_screen(phone)
    before = pause_at_once(phone)
    if before < 3:
        raise AssertionError(f"After about 5 seconds in the feed, the video starts at {before} seconds in full screen")
    bar = find(phone, "exo_progress")
    phone.adb("shell", "input", "tap", str(bar.bounds[0] + bar.width // 10), str(bar.center[1]))
    time.sleep(1)
    phone.adb("shell", "input", "keyevent", "BACK")
    phone.await_activity("MainActivity")
    open_full_screen(phone)
    after = pause_at_once(phone)
    if after >= before:
        raise AssertionError(f"The feed goes on from its own place: {before} seconds, then {after}")
    print(f"The video goes on from {before} seconds in full screen and after moving it to the start from {after} seconds", flush=True)


def open_post(phone, ident):
    phone.start("ViewPostDetailActivity", "--activity-clear-task", "--ei", "EPI", str(ident))


def check_post(phone, fixture, screen):
    """A post's own page plays its video in the same kind of box."""
    fixture.order = list(VIDEOS)
    for ident, name in enumerate(fixture.order, FIRST_POST):
        open_post(phone, ident)
        box = find(phone, "post_video_frame", accept=lambda view: check_box(phone, view, name, screen))
        print(f"post: the {name} video's box is {box.width}x{box.height}", flush=True)
    open_full_screen(phone)
    print(f"post: a tap plays the video in full screen, {pause_full_screen(phone)}", flush=True)


def check_failure(phone, fixture, screen):
    fixture.order = [LATE]
    fixture.is_late = True
    open_post(phone, FIRST_POST)
    open_full_screen(phone)
    phone.await_text("The video could not be loaded")
    fixture.is_late = False
    phone.element("video_failure", tap=True)
    print(f"A video that could not be loaded plays after a tap, {pause_full_screen(phone)}", flush=True)


def check_proxy(phone, fixture, screen):
    """The proxy is the test server itself. Who asks a proxy names the whole address, not only the path."""
    # Not one of the videos that the app has kept.
    fixture.mark = f"?{time.time()}"
    phone.set_preferences(PROXY, proxy_enabled=True, proxy_type="HTTP", proxy_hostname="127.0.0.1", proxy_port=str(GUEST_PORT))
    try:
        fixture.asked.clear()
        show_feed(phone, fixture, "landscape")
        open_full_screen(phone)
        print(f"With a proxy: {pause_full_screen(phone)}", flush=True)
        before = len(fixture.asked)
        if phone.api_level < 29:
            # The user has to agree once.
            phone.adb("shell", "pm", "grant", phone.app, "android.permission.WRITE_EXTERNAL_STORAGE")
        tap(phone, find(phone, "action_download"))
        deadline = time.monotonic() + 30
        while not any(fixture.mark in path for path in fixture.asked[before:]):
            if time.monotonic() > deadline:
                raise AssertionError(f"The video is not downloaded: {fixture.asked[before:]}")
            time.sleep(0.5)
    finally:
        phone.set_preferences(PROXY, proxy_enabled=False)
    direct = [path for path in fixture.asked if not path.startswith("http://")]
    if direct:
        raise AssertionError(f"These were loaded past the proxy: {direct}")
    print(f"All of {len(fixture.asked)} requests went to the proxy.", flush=True)


def check_whole_files(phone, fixture, screen):
    """The players jump to the end of the square video and back, but its file is loaded once: for the feed, for the full screen, and for
    the next time that the app is started. Until it is there, its still picture is."""
    fixture.folder, fixture.mark = INSTANCE, f"?{time.time()}"
    fixture.asked.clear()
    fixture.share = 0
    try:
        show_feed(phone, fixture, "square", default_post_layout=LAYOUTS["card"], preload_videos="0")
        find(phone, "post_video_frame", accept=lambda view: check_box(phone, view, "square", screen))
        await_video(fixture, "square", timeout=10)
        print("Before the video is there, its box has the shape of its still picture", flush=True)
        fixture.share = 1
        open_full_screen(phone)
        print(f"It plays in full screen, {pause_full_screen(phone)}", flush=True)
        phone.adb("shell", "input", "keyevent", "BACK")
        phone.await_activity("MainActivity")
        # It is stored for the next time once nobody has read it for a few seconds.
        time.sleep(8)
        show_feed(phone, fixture, "square")
        open_full_screen(phone)
        print(f"And after a restart, {pause_full_screen(phone)}", flush=True)
        if requests(fixture, "square") != 1:
            raise AssertionError(f"Its file is loaded more than once: {fixture.asked}")
        print("Its file has been loaded once", flush=True)
    finally:
        fixture.share = 1
        fixture.folder = WEBSITE
        phone.set_preferences(preload_videos=None)


def go_to(phone, share):
    """Moves the video in full screen, which is paused, to another place and lets it play from there."""
    bar = find(phone, "exo_progress")
    phone.adb("shell", "input", "tap", str(bar.bounds[0] + int(bar.width * share)), str(bar.center[1]))
    tap(phone, find(phone, "exo_play"))


def check_early_start(phone, fixture, screen):
    """In a WebM video, what is where stands at the end of the file. The video plays before that is there, also in full screen, and goes to
    every place that has arrived. From a website that sends any part of a file, it does so without loading what lies between."""
    def play(what, start, end):
        place = pause_full_screen(phone)
        minutes, seconds = place.split(" of ")[0].split(":")
        if not start <= int(minutes) * 60 + int(seconds) <= end:
            raise AssertionError(f"{what}: it is at {place}, not between {start} and {end} seconds")
        print(f"{fixture.folder} {what}: it plays, {place}", flush=True)

    try:
        for fixture.folder in INSTANCE, WEBSITE:
            fixture.mark = f"?{time.time()}"
            fixture.asked.clear()
            fixture.starts.clear()
            fixture.share = 0.5
            show_feed(phone, fixture, LONG, default_post_layout=LAYOUTS["card"], preload_videos="0")
            await_video(fixture, LONG, timeout=20)
            time.sleep(3)
            open_full_screen(phone)
            play("After the feed, with half of the file", 3, 60)
            go_to(phone, 0.7)
            time.sleep(1)
            fixture.share = 0.9
            play("Later in the video, still without the end of the file", 80, 108)
            go_to(phone, 0.1)
            play("Back at its beginning", 8, 40)
            fixture.share = 1
            go_to(phone, 0.8)
            play("Near its end", 92, 120)
            if fixture.folder == INSTANCE and requests(fixture, LONG) != 1:
                raise AssertionError(f"Its file is loaded more than once: {fixture.asked}")
            if fixture.folder == WEBSITE and not any(0.6 < start < 0.8 for start in fixture.starts):
                raise AssertionError(f"To go to a place, everything before it is loaded: {fixture.starts}")
    finally:
        fixture.share = 1
        fixture.folder = WEBSITE
        phone.set_preferences(preload_videos=None)


def check_preloading(phone, fixture, screen):
    """The next two videos are loaded while the first one plays, if the user wants that. They start without another request then."""
    try:
        for fixture.folder in WEBSITE, INSTANCE:
            fixture.mark = f"?{time.time()}"
            fixture.asked.clear()
            show_feed(phone, fixture, "landscape", default_post_layout=LAYOUTS["card"], preload_videos="0")
            await_video(fixture, "landscape", timeout=20)
            time.sleep(5)
            if requests(fixture, "square") or requests(fixture, "portrait"):
                raise AssertionError(f"Videos are loaded in advance although that is switched off: {fixture.asked}")
            show_feed(phone, fixture, "landscape", preload_videos="2")
            await_video(fixture, "square", timeout=20)
            await_video(fixture, "portrait", timeout=20)
            # Until they are there as a whole
            time.sleep(3)
            before = len(fixture.asked)
            find(phone, "post_video_frame", accept=lambda view: check_box(phone, view, "landscape", screen))
            # Slowly, so that the feed hardly glides on.
            for _ in range(2):
                phone.adb("shell", "input", "swipe", *map(str, (100, screen * 3 // 4, 100, screen // 4, 1500)))
            time.sleep(3)
            later = [path for path in fixture.asked[before:] if ".mp4" in path and "thumbnail=" not in path]
            if later:
                raise AssertionError(f"The next videos are loaded again: {later}")
            open_full_screen(phone)
            print(f"From {fixture.folder}, the next videos are loaded in advance and play, {pause_full_screen(phone)}", flush=True)
    finally:
        fixture.folder = WEBSITE
        phone.set_preferences(preload_videos=None)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        # The device is disposable: skip the system's one-time questions and notices, which cover the feed.
        phone.adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
        screen = window_height(phone)
        with serve_fixture(phone, InboxFixture(GUEST_PORT, VideoHandler), GUEST_PORT) as fixture:
            # How much of the files that come as a whole is sent. The rest follows when this grows.
            fixture.share = 1
            fixture.folder, fixture.mark, fixture.asked = WEBSITE, "", []
            fixture.starts = []  # Where in the files the requests for them begin, from 0 to 1.
            phone.sign_in("tester", fixture.origin)
            phone.set_preferences(video_autoplay="2", mute_autoplaying_videos=True)
            run_steps(args, (phone, fixture, screen), check_layouts, check_turns, check_sound, check_place, check_post, check_failure,
                      check_proxy, check_whole_files, check_early_start, check_preloading)


if __name__ == "__main__":
    main()
