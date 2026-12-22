#!/usr/bin/env python3
"""Check the screens of communities and users from other software than Lemmy, whose addresses look different: their
details show up, and the app asks for them once instead of over and over. Also turn the phone with both screens open."""

import argparse
import time
from urllib.parse import urlsplit

import android_ui
from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture

GUEST_PORT = 19144
CHANNEL = "https://tube.test/video-channels/news"
MASTODON = "https://masto.test/users/ada"
# The app keeps pictures it has loaded, so every run needs its own.
CHANNEL_PICTURE, USER_PICTURE = (f"/pictrs/image/{name}-{int(time.time())}.png" for name in ("channel", "ada"))


class ProfileFixture(InboxFixture):
    def __init__(self, guest_port):
        super().__init__(guest_port, ProfileHandler)
        self.asked = []


class ProfileHandler(Handler):
    def do_GET(self):
        path = urlsplit(self.path).path
        self.server.asked.append(path)
        if path.startswith("/pictrs/image/"):
            return self.send_png()
        if path == "/api/v3/community":
            community = {"id": 5, "name": "news", "title": "A PeerTube channel", "actor_id": CHANNEL, "description": "About the channel",
                         "icon": self.server.origin + CHANNEL_PICTURE, "nsfw": False, "removed": False, "deleted": False,
                         "local": False, "hidden": False, "posting_restricted_to_mods": False, "instance_id": 3,
                         "published": "2026-01-01T00:00:00Z"}
            return self.send_json(200, {"community_view": {
                "community": community, "subscribed": "NotSubscribed", "blocked": False,
                "counts": {"subscribers": 12, "users_active_month": 3, "posts": 4, "comments": 5}},
                "moderators": [], "discussion_languages": []})
        if path == "/api/v3/user":
            person = {"id": 77, "name": "ada", "display_name": "Ada from Mastodon", "actor_id": MASTODON, "banned": False,
                      "avatar": self.server.origin + USER_PICTURE, "published": "2026-01-01T00:00:00Z", "local": False,
                      "deleted": False, "bot_account": False, "instance_id": 4}
            return self.send_json(200, {"person_view": {"person": person, "is_admin": False, "counts": {
                "person_id": 77, "post_count": 3, "comment_count": 4}}, "comments": [], "posts": [], "moderates": []})
        return super().do_GET()


def check_screen(phone, fixture, what, path, image, expected, *start):
    fixture.asked.clear()
    phone.start(*start)
    for text in expected:
        phone.await_text(text)
    time.sleep(3)
    asked = fixture.asked.count(path)
    assert 0 < asked <= 3, f"The app asked for {what} {asked} times"
    assert image in fixture.asked, f"The picture of {what} was not loaded: {fixture.asked}"
    print(f"{what} shows its details and picture after {asked} request{'s' if asked > 1 else ''}.", flush=True)


def check_rotation(phone, fixture):
    """The two screens have only the home screen behind them, which on a phone stays upright. It must not make a turned
    phone rotate back and forth, because each time recreates the screens and repeats their requests."""
    phone.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    phone.adb("logcat", "-b", "events", "-c")
    fixture.asked.clear()
    try:
        phone.adb("shell", "settings", "put", "system", "user_rotation", "1")
        time.sleep(6)
        rotations = phone.adb("logcat", "-b", "events", "-d").count("configuration_changed")
        asked = sum(fixture.asked.count(path) for path in ("/api/v3/community", "/api/v3/user"))
    finally:
        phone.adb("shell", "settings", "put", "system", "user_rotation", "0")
    assert 0 < rotations <= 2, f"Turning the phone once changed its orientation {rotations} times, with {asked} requests"
    print(f"Turning the phone rotates its screens once, with {asked} requests.", flush=True)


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
    with serve_fixture(phone, ProfileFixture(GUEST_PORT), GUEST_PORT) as fixture:
        phone.sign_in("tester", fixture.origin)
        # Stop the app, which leaves only the home screen behind the next two screens. Signing in saves the account in
        # the background, so let it finish first.
        time.sleep(5)
        phone.adb("shell", "am", "force-stop", APP)
        check_screen(phone, fixture, "A PeerTube channel", "/api/v3/community", CHANNEL_PICTURE,
                     ("A PeerTube channel", "news@tube.test", "About the channel"),
                     "ViewSubredditDetailActivity", "--es", "ESN", "news", "--es", "ECFNK", "news@tube.test", "--ez", "EVSB", "true")
        check_screen(phone, fixture, "A Mastodon user", "/api/v3/user", USER_PICTURE,
                     ("Ada from Mastodon", "ada@masto.test"),
                     "ViewUserDetailActivity", "--es", "EUNK", "ada", "--es", "EQUNK", "ada@masto.test")
        check_rotation(phone, fixture)


if __name__ == "__main__":
    main()
