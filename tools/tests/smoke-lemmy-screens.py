"""Open Continuity's account, community, moderation and composer screens against a local Lemmy fixture.

Run against a disposable emulator with adb root and the app installed. Screenshots of each screen are
written to --shots. The test fails if a screen does not show its expected content or the app crashes.
"""

import argparse
import base64
import json
import time
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

import android_ui
from android_ui import Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture, person

GUEST_PORT = 8547
# A 1x1 PNG for uploaded-image thumbnails.
PIXEL = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")


class ScreensHandler(Handler):
    def community(self, ident, name, title):
        fx = self.server
        return {
            "community": {"id": ident, "name": name, "title": title, "actor_id": f"{fx.origin}/c/{name}",
                          "description": "Fixture sidebar", "icon": None, "banner": None, "nsfw": False,
                          "posting_restricted_to_mods": False, "removed": False, "deleted": False, "local": True,
                          "hidden": False, "instance_id": 1, "published": "2026-01-01T00:00:00Z",
                          "visibility": "Public"},
            "counts": {"subscribers": 120, "users_active_month": 12, "posts": 3, "comments": 4},
            "subscribed": "NotSubscribed", "blocked": False,
        }

    def do_GET(self):
        fx = self.server
        uri = urlsplit(self.path)
        query = parse_qs(uri.query)
        if uri.path == "/api/v3/site":
            account = self.account() or fx.accounts.get(query.get("auth", [""])[0])
            data = {
                "version": "0.19.9", "admins": [],
                "all_languages": [{"id": 0, "code": "und", "name": "Undetermined"},
                                  {"id": 37, "code": "en", "name": "English"},
                                  {"id": 40, "code": "fi", "name": "Suomi"}],
                "site_view": {
                    "site": {"id": 1, "name": "Continuity fixture"},
                    "local_site": {"enable_nsfw": False, "enable_downvotes": True, "community_creation_admin_only": False},
                    "counts": {"users": 2, "posts": 0, "comments": 0, "communities": 2, "users_active_month": 2},
                },
            }
            if account:
                data["my_user"] = {
                    "local_user_view": {
                        "person": dict(account, display_name="Fixture Tester", bio="Hello", bot_account=False),
                        "local_user": {"id": account["id"], "admin": True, "email": "tester@example.org",
                                       "show_nsfw": False, "blur_nsfw": True, "show_bot_accounts": True,
                                       "show_read_posts": True, "show_scores": True, "show_avatars": True,
                                       "send_notifications_to_email": False, "default_sort_type": "Active",
                                       "default_listing_type": "Local", "totp_2fa_enabled": False,
                                       "email_verified": True},
                    },
                    "follows": [], "moderates": [{"community": {"id": 2}}], "person_blocks": [],
                    "community_blocks": [], "instance_blocks": [], "discussion_languages": [0, 37],
                }
            return self.send_json(200, data)
        if uri.path == "/api/v3/community/list":
            return self.send_json(200, {"communities": [self.community(2, "sample", "Sample"),
                                                        self.community(3, "gardens", "Gardens")]})
        if uri.path == "/api/v3/community":
            return self.send_json(200, {"community_view": self.community(2, "sample", "Sample"),
                                        "moderators": [{"community": {"id": 2}, "moderator": fx.owner},
                                                       {"community": {"id": 2}, "moderator": fx.second}],
                                        "discussion_languages": [37]})
        if uri.path == "/api/v3/account/list_media":
            images = [{"local_image": {"local_user_id": 1, "pictrs_alias": f"fixture{n}.png",
                                       "pictrs_delete_token": f"token{n}", "published": f"2026-12-0{n}T10:00:00Z"},
                       "person": fx.owner} for n in (1, 2)]
            return self.send_json(200, {"images": images if query.get("page") == ["1"] else []})
        if uri.path.startswith("/pictrs/image/"):
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(PIXEL)))
            self.end_headers()
            self.wfile.write(PIXEL)
            return
        if uri.path == "/api/v3/modlog":
            return self.send_json(200, {})
        return super().do_GET()


def screen(phone, shots, name, activity, expected, *extras, resource_id=None):
    phone.start(activity, *extras)
    phone.element(expected, resource_id=resource_id, timeout=30)
    time.sleep(1)
    with open(shots / f"{name}.png", "wb") as out:
        out.write(phone.adb_bytes("exec-out", "screencap", "-p"))
    print(f"{name}: shows {expected}", flush=True)
    phone.adb("shell", "input", "keyevent", "4")
    time.sleep(1)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--app", default=android_ui.APP, help="Application id, for example the .debug variant")
    parser.add_argument("--shots", required=True, type=Path)
    args = parser.parse_args()
    android_ui.APP = args.app
    android_ui.ACTIVITIES = args.app + "/eu.toldi.infinityforlemmy.activities."
    args.shots.mkdir(parents=True, exist_ok=True)

    phone = Emulator(args.serial)
    phone.check_disposable()
    phone.adb_bytes = lambda *a: __import__("subprocess").check_output(phone.command + list(a), timeout=40)
    phone.adb("logcat", "-b", "crash", "-c")
    fixture = InboxFixture(GUEST_PORT, ScreensHandler)
    with serve_fixture(phone, fixture, GUEST_PORT):
        phone.sign_in("tester", fixture.origin)
        time.sleep(3)
        screen(phone, args.shots, "account-settings", "AccountSettingsActivity", "Fixture Tester")
        # The uploads grid has no text, so wait for the thumbnails and keep a screenshot.
        phone.start("UploadedMediaActivity")
        time.sleep(4)
        with open(args.shots / "uploaded-media.png", "wb") as out:
            out.write(phone.adb_bytes("exec-out", "screencap", "-p"))
        phone.adb("shell", "input", "keyevent", "4")
        time.sleep(1)
        screen(phone, args.shots, "community-browser", "CommunityBrowserActivity", "Gardens")
        screen(phone, args.shots, "community-create", "CommunityEditorActivity", "name", resource_id=args.app + ":id/name")
        screen(phone, args.shots, "community-edit", "CommunityEditorActivity", "add_moderator", "--ei", "community", "2",
               resource_id=args.app + ":id/add_moderator")
        screen(phone, args.shots, "moderation", "ModerationActivity", "kind", resource_id=args.app + ":id/kind")
        screen(phone, args.shots, "post-text", "PostTextActivity", "Language: Automatic")
    crashes = phone.adb("logcat", "-b", "crash", "-d")
    if "FATAL EXCEPTION" in crashes:
        raise AssertionError(crashes)
    print("No crashes", flush=True)


if __name__ == "__main__":
    main()
