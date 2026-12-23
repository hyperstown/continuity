#!/usr/bin/env python3
"""Check images that the user's instance cannot load. An old error from a cache is passed by asking the same instance
again, another server is only asked once the user agrees, and a change of the setting for this works at once."""

import argparse
import re
import time
from urllib.parse import parse_qs, quote, urlsplit

import android_ui
from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture

GUEST_PORT = 19143
# The test server has two names: the instance is 127.0.0.1, and the images are from localhost.
INSTANCE, SOURCE = f"127.0.0.1:{GUEST_PORT}", f"localhost:{GUEST_PORT}"
QUESTION = "127.0.0.1 could not load this image. Tap to load it from localhost, which then sees your IP address."
ERROR = "Error loading the image. Tap to retry."
SETTING = "Images Your Instance Cannot Load"
POST = 60
RUN = int(time.time())  # The app keeps images it has loaded, so every run needs its own.


def proxied(name):
    source = quote(f"http://{SOURCE}/pictrs/image/{RUN}/{name}.png", safe="")
    return f"http://{INSTANCE}/api/v3/image_proxy?url={source}"


class ImageFixture(InboxFixture):
    def __init__(self, guest_port):
        super().__init__(guest_port, ImageHandler)
        self.image = None
        self.body = None
        self.asked = []  # Image, server and whether caches were passed, for every image request

    def servers(self, image):
        return [server for name, server, _ in self.asked if name == image]


class ImageHandler(Handler):
    def do_GET(self):
        uri = urlsplit(self.path)
        query = parse_qs(uri.query)
        proxy = uri.path == "/api/v3/image_proxy"
        if proxy or uri.path.startswith("/pictrs/image/"):
            name = urlsplit(query["url"][0] if proxy else self.path).path.rsplit("/", 1)[1].removesuffix(".png")
            again = "retry" in query
            self.server.asked.append((name, self.headers["Host"], again))
            if not proxy or name == "stale" and again:
                return self.send_png(320, 200)
            self.send_response(404)
            if name == "stale":
                self.send_header("Age", "313489")  # Only caches send this.
            self.send_header("Content-Length", "0")
            return self.end_headers()
        if uri.path in ("/api/v3/post/list", "/api/v3/post"):
            view = self.server.vote_view("post", "Upvoted")
            image = proxied(self.server.image)
            view["post"].update(id=POST, name=f"Image {self.server.image}", url=image, thumbnail_url=image, url_content_type="image/png")
            if self.server.body:
                view["post"] = {**view["post"], "url": None, "thumbnail_url": None, "url_content_type": None, "body": self.server.body}
            if uri.path == "/api/v3/post":
                return self.send_json(200, {"post_view": view, "moderators": [], "cross_posts": []})
            first = query.get("page", ["1"]) == ["1"] and "page_cursor" not in query
            return self.send_json(200, {"posts": [view] if first else []})
        return super().do_GET()


def error_text(phone, view, timeout=20):
    """Waits until the image in this kind of row has loaded or failed. Returns the text of its error, or None."""
    deadline = time.monotonic() + timeout
    while True:
        shown = {node.get("resource-id").split("/")[-1]: node.get("text") for node in phone.nodes()}
        error = shown.get(f"load_image_error_text_view_{view}")
        if f"progress_bar_{view}" not in shown and (error or f"image_view_{view}" in shown):
            return error
        if time.monotonic() > deadline:
            raise AssertionError(f"The image neither loads nor fails: {shown}")
        time.sleep(0.5)


def open_feed(phone, fixture, image):
    fixture.image = image
    phone.start("MainActivity", "--activity-clear-task")
    phone.await_text(f"Image {image}")
    return error_text(phone, "item_post_with_preview")


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def check_old_error(phone, fixture):
    error = open_feed(phone, fixture, "stale")
    require(error is None and ("stale", INSTANCE, True) in fixture.asked, f"An old error is not passed: {error!r}, {fixture.asked}")
    require(SOURCE not in fixture.servers("stale"), "An image that the instance has must not be loaded from elsewhere")
    print("An old error in a cache is passed without another server.", flush=True)


def agree(phone, fixture, image, where, error, result):
    require(error == QUESTION, f"{where} should ask about the other server, but shows {error!r}")
    require(SOURCE not in fixture.servers(image), f"{where} asked the other server before the user agreed")
    phone.element(QUESTION, tap=True)
    error = result()
    require(error is None and SOURCE in fixture.servers(image), f"{where} does not load the image after a tap: {error!r}, {fixture.asked}")
    print(f"{where} asks first, and a tap loads the image from its own server.", flush=True)


def check_question(phone, fixture):
    row = "item_post_with_preview"
    agree(phone, fixture, "feed", "The feed", open_feed(phone, fixture, "feed"), lambda: error_text(phone, row))

    fixture.image = "detail"
    row = "item_post_detail_image_and_gif_autoplay"
    phone.start("ViewPostDetailActivity", "--ei", "EPI", str(POST))
    phone.await_text("Image detail")
    agree(phone, fixture, "detail", "A post", error_text(phone, row), lambda: error_text(phone, row))

    # An image in a text, without a description: its label has to lead to the image viewer.
    fixture.image, fixture.body = "inline", f"![]({proxied('inline')})"
    phone.start("ViewPostDetailActivity", "--ei", "EPI", str(POST))
    phone.await_text("Image inline")
    label = next((node for node in phone.nodes() if "🖼" in node.get("text")), None)
    require(label is not None, f"An image in a text that did not load leaves nothing to tap: {phone.texts()}")
    left, top, right, bottom = map(int, re.findall(r"\d+", label.get("bounds")))
    phone.adb("shell", "input", "tap", str(left + 60), str((top + bottom) // 2))
    phone.await_activity("ViewImageOrGifActivity", timeout=10)
    phone.await_text("could not load this image")

    def viewer_result():
        time.sleep(2)
        return next((text for text in phone.texts() if text in (QUESTION, ERROR)), None)
    agree(phone, fixture, "inline", "The image viewer", viewer_result(), viewer_result)
    fixture.body = None


def choose(phone, option):
    phone.open_setting("Miscellaneous")
    phone.scroll_to(SETTING)
    phone.element(SETTING, tap=True)
    phone.element(option, tap=True)
    phone.await_text(option + ".")


def check_setting(phone, fixture):
    choose(phone, "Never load them from another server")
    for attempt in ("at first", "after a tap"):
        error = open_feed(phone, fixture, "never") if attempt == "at first" else error_text(phone, "item_post_with_preview")
        require(error == ERROR, f"With the setting on never, the feed shows {error!r} {attempt}")
        phone.element(ERROR, tap=True)
        time.sleep(1)
    require(SOURCE not in fixture.servers("never"), "The setting on never does not keep images from other servers away")
    print("Never: an image the instance cannot load stays an error.", flush=True)

    choose(phone, "Always load them from another server")
    error = open_feed(phone, fixture, "always")
    require(error is None and SOURCE in fixture.servers("always"), f"With the setting on always, the feed shows {error!r}: {fixture.asked}")
    print("Always: the image loads from its own server without a question.", flush=True)


def main():
    global APP
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable rooted emulator with English locale")
    parser.add_argument("--app", default=APP, help="Application id, for example the .debug variant")
    args = parser.parse_args()
    APP = android_ui.APP = args.app
    android_ui.ACTIVITIES = args.app + "/eu.toldi.infinityforlemmy.activities."
    phone = Emulator(args.serial)
    phone.check_disposable()
    phone.adb("shell", "pm", "grant", APP, "android.permission.POST_NOTIFICATIONS")
    with serve_fixture(phone, ImageFixture(GUEST_PORT), GUEST_PORT) as fixture:
        phone.sign_in("tester", fixture.origin)
        phone.set_preferences(default_post_layout="0", image_proxy_fallback="ask")
        check_old_error(phone, fixture)
        check_question(phone, fixture)
        check_setting(phone, fixture)


if __name__ == "__main__":
    main()
