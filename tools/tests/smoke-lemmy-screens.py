"""Open Continuity's account, community, moderation and composer screens against a local Lemmy fixture.

Run against a disposable emulator with adb root and the app installed. Screenshots of each screen are
written to --shots. The test fails if a screen does not show its expected content or the app crashes.
"""

import argparse
import base64
import json
import re
import time
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

import android_ui
from android_ui import Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture, person

GUEST_PORT = 8547
# A 1x1 PNG for uploaded-image thumbnails.
# A post marked NSFW, for the sensitive content warning.
NSFW_POST = 23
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
        if uri.path == "/api/v3/search" and query.get("type_") == ["Communities"]:
            # Community suggestions in Search and the go-to dialogs come from Lemmy's search.
            wanted = query.get("q", [""])[0].lower()
            found = [c for c in (self.community(2, "sample", "Sample"), self.community(3, "gardens", "Gardens"))
                     if wanted in c["community"]["name"]]
            return self.send_json(200, {"type_": "Communities", "comments": [], "posts": [],
                                        "communities": found, "users": []})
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
        if uri.path == "/api/v3/post" and query.get("id") == [str(NSFW_POST)]:
            # An NSFW post, opened directly while the account hides sensitive content.
            view = fx.vote_view("post", "Upvoted")
            view["post"] = dict(view["post"], id=NSFW_POST, name="Sensitive fixture post", nsfw=True,
                                ap_id=f"{fx.origin}/post/{NSFW_POST}")
            return self.send_json(200, {"post_view": view, "moderators": [], "cross_posts": []})
        return super().do_GET()


def dismiss_not_responding(phone):
    """Taps Wait on an "isn't responding" dialog, which slow software rendering can raise, and names the app."""
    xml = phone.adb("exec-out", "uiautomator", "dump", "/dev/tty")
    title = re.search(r'text="([^"]*isn.t responding)"', xml)
    if not title:
        return
    print(f"Dismissed: {title.group(1)}", flush=True)
    try:
        phone.element("Wait", tap=True, timeout=5)
    except AssertionError:
        pass
    time.sleep(2)


def scroll_down(phone):
    size = re.findall(r"(\d+)x(\d+)", phone.adb("shell", "wm", "size"))[-1]
    width, height = int(size[0]), int(size[1])
    phone.adb("shell", "input", "swipe", str(width // 2), str(height * 4 // 5), str(width // 2), str(height // 4), "400")
    time.sleep(1)


def shot(phone, shots, name):
    with open(shots / f"{name}.png", "wb") as out:
        out.write(phone.adb_bytes("exec-out", "screencap", "-p"))


def community_suggestion(phone):
    """Typing in Search must suggest the fixture's Gardens community."""
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        xml = phone.adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if "gardens" in xml.lower():
            print("search: suggests gardens", flush=True)
            return
        time.sleep(1)
    raise AssertionError("Search did not suggest the Gardens community")


def check_download(phone, shots, origin):
    """A download is saved under the type the server sent: this pict-rs URL ends in .webp and the post names it .jpg,
    but the fixture sends a PNG."""
    images = "content://media/external/images/media"
    where = "_display_name LIKE 'sample-7%'"
    phone.adb("shell", "content", "delete", "--uri", images, "--where", f"\"{where}\"")
    phone.start("ViewImageOrGifActivity", "--es", "EIUK", f"'{origin}/pictrs/image/download7.webp?format=png'",
                "--es", "EFNK", "sample-7.jpg", "--es", "EPTK", "'Viewer fixture'")
    # By id: the action's label, Download, could also be a title.
    phone.element("action_download_view_image_or_gif_activity", tap=True, timeout=25)
    deadline = time.monotonic() + 30
    rows = ""
    while time.monotonic() < deadline:
        rows = phone.adb("shell", "content", "query", "--uri", images, "--projection",
                         "_display_name:mime_type:relative_path", "--where", f"\"{where}\"")
        if "_display_name=" in rows:
            break
        time.sleep(1)
    shot(phone, shots, "download")
    if "_display_name=sample-7.png, mime_type=image/png" not in rows:
        notifications = [line.strip() for line in phone.adb("shell", "dumpsys", "notification", "--noredact").splitlines()
                         if "android.title=" in line or "android.text=" in line]
        print("Notifications:", notifications[-6:], flush=True)
        print("Pictures:", phone.adb("shell", "ls", "-R", "/sdcard/Pictures").strip(), flush=True)
        print(phone.adb("logcat", "-d", "-t", "300", "*:W").strip()[-3000:], flush=True)
        raise AssertionError(f"The download was not saved as sample-7.png (image/png): {rows.strip()}")
    print("download: saved as sample-7.png, image/png", flush=True)
    phone.adb("shell", "input", "keyevent", "4")
    time.sleep(1)


def screen(phone, shots, name, activity, expected, *extras, resource_id=None):
    dismiss_not_responding(phone)
    phone.start(activity, *extras)
    try:
        phone.element(expected, resource_id=resource_id, timeout=25)
    except AssertionError:
        # A system dialog may cover the app, or the element may sit below the fold on a small screen.
        dismiss_not_responding(phone)
        scroll_down(phone)
        phone.element(expected, resource_id=resource_id, timeout=20)
    time.sleep(1)
    shot(phone, shots, name)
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
    try:
        with serve_fixture(phone, fixture, GUEST_PORT):
            # The sign-in form and its instance suggestions, before signing in.
            dismiss_not_responding(phone)
            phone.start("LoginActivity")
            phone.element("user_login_button", resource_id=args.app + ":id/user_login_button", timeout=30)
            time.sleep(1)
            shot(phone, args.shots, "login")
            phone.element("instance_url_input", tap=True, resource_id=args.app + ":id/instance_url_input")
            # The suggestions open in a popup window that UI dumps do not include, so keep a screenshot.
            time.sleep(2)
            shot(phone, args.shots, "login-instances")
            phone.adb("shell", "am", "force-stop", args.app)
            time.sleep(1)
            phone.sign_in("tester", fixture.origin)
            phone.start("MainActivity")
            time.sleep(5)
            shot(phone, args.shots, "home")
            screen(phone, args.shots, "account-settings", "AccountSettingsActivity", "Fixture Tester")
            # The uploads grid has no text, so wait for the thumbnails and keep a screenshot.
            phone.start("UploadedMediaActivity")
            time.sleep(4)
            shot(phone, args.shots, "uploaded-media")
            phone.adb("shell", "input", "keyevent", "4")
            time.sleep(1)
            screen(phone, args.shots, "community-browser", "CommunityBrowserActivity", "Gardens")
            screen(phone, args.shots, "community-create", "CommunityEditorActivity", "name", resource_id=args.app + ":id/name")
            screen(phone, args.shots, "community-edit", "CommunityEditorActivity",
                   f"tester@127.0.0.1:{GUEST_PORT} (top moderator)", "--ei", "community", "2")
            screen(phone, args.shots, "moderation", "ModerationActivity", "kind", resource_id=args.app + ":id/kind")
            screen(phone, args.shots, "post-text", "PostTextActivity", "Language: Automatic")
            screen(phone, args.shots, "settings", "SettingsActivity", "Interface")
            phone.start("SearchActivity")
            phone.element("search_edit_text_search_activity", tap=True)
            phone.adb("shell", "input", "text", "gar")
            community_suggestion(phone)
            shot(phone, args.shots, "search-suggestions")
            # Clearing the text goes back to recent searches; the suggestions must not stay.
            phone.element("clear_search_edit_view_search_activity", tap=True)
            deadline = time.monotonic() + 15
            while "gardens" in phone.adb("exec-out", "uiautomator", "dump", "/dev/tty").lower():
                if time.monotonic() > deadline:
                    raise AssertionError("Clearing the search text left the community suggestions")
                time.sleep(1)
            print("search: clearing the text hides suggestions", flush=True)
            # With sensitive content hidden, an NSFW post opened directly shows only a warning, and Leave closes it.
            phone.adb("shell", "input", "keyevent", "4")
            phone.start("ViewPostDetailActivity", "--ei", "EPI", str(NSFW_POST))
            phone.element("This post contains sensitive content.", timeout=25)
            shot(phone, args.shots, "sensitive-warning")
            if "Sensitive fixture post" in phone.adb("exec-out", "uiautomator", "dump", "/dev/tty"):
                raise AssertionError("The sensitive post was shown behind its warning")
            phone.element("Leave", tap=True)
            phone.await_activity("ViewPostDetailActivity", active=False)
            print("sensitive-warning: shows the warning and Leave closes the post", flush=True)
            check_download(phone, args.shots, fixture.origin)
    finally:
        crashes = phone.adb("logcat", "-b", "crash", "-d")
        if "FATAL EXCEPTION" in crashes:
            print(crashes, flush=True)
            raise AssertionError("The app crashed")
    print("No crashes", flush=True)


if __name__ == "__main__":
    main()
