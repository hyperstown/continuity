#!/usr/bin/env python3
"""Check where links lead: to posts, comments, communities and people of the own and of other instances, to the viewers for
pictures and videos, and to a web page for everything else. Also check the browser in the app."""

import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture, ForumHandler

GUEST_PORT = 19153
WEBSITE = "http://page.test"
PAGES = {
    "/first": "<title>A test page</title><h1>Some words</h1><p><a href='mailto:tea@page.test'>Write to us</a><p><a href='/next'>Go on</a>",
    "/next": "<title>The next page</title><h1>Other words</h1>",
}


class PageHandler(ForumHandler):
    """Also has a website that is nowhere else, for those who use this server as a proxy: they ask for whole addresses."""
    def do_GET(self):
        page = PAGES.get(self.path.removeprefix(WEBSITE)) if self.path.startswith(WEBSITE) else None
        if page is None:
            return super().do_GET()
        self.send_file("text/html", f"<!DOCTYPE html><meta name=viewport content='width=device-width'>{page}".encode())


def follow(phone, link):
    phone.start("LinkResolverActivity", "-d", link)


def check_own_instance(phone, fixture):
    fixture.asked.clear()
    follow(phone, "/post/21")
    phone.await_text("Tea in the garden")
    follow(phone, f"{fixture.origin}/post/21?scrollToComments=true")
    phone.await_text("Tea in the garden")
    follow(phone, f"{fixture.origin}/post/21/105")
    fixture.await_request("The comment", "comment", id="105")
    phone.await_text("Tea comment 5")
    follow(phone, "/c/teagarden")
    phone.await_text("Tea garden at home")
    assert not fixture.asked_for("resolve_object"), "The app asked its own instance to look for its own things"


def check_other_instances(phone, fixture):
    """The ids in such a link mean something else on the own instance."""
    fixture.asked.clear()
    follow(phone, "https://other.test/post/77")
    phone.await_text("Tea in the garden")
    follow(phone, "https://other.test/post/77/88")
    phone.await_text("Tea comment 5")
    assert not fixture.asked_for("post", id="77") and not fixture.asked_for("comment", id="88"), "The app used the ids of the other instance"


def check_names(phone, fixture):
    fixture.asked.clear()
    follow(phone, "https://third.test/c/teagarden@other.test")
    phone.await_text("teagarden@other.test")
    # The account follows a community of other.test, so that is known to be an instance.
    follow(phone, "https://other.test/c/teagarden/")
    phone.await_text("teagarden@other.test")
    follow(phone, "/u/teafan@other.test")
    phone.await_text("Likes tea")
    assert not fixture.asked_for("resolve_object"), "Names need no search"
    follow(phone, "https://video.test/c/cats")
    fixture.await_request("A site that may be an instance", "resolve_object", q="https://video.test/c/cats")
    phone.await_activity("WebViewActivity")


def check_texts(phone, fixture):
    """The name of a community or a person in a text is a link, as on Lemmy's website, although nobody has made one of it."""
    fixture.posts.insert(0, fixture.post(60, "Names", fixture.fan, 2, body="!linux@other.test has the best kernels"))
    fixture.discuss(60, ("601", "@teafan@other.test knows more", fixture.fan))

    def touch(ident, millis=50):
        phone.start("ViewPostDetailActivity", "--activity-clear-task", "--ei", "EPI", "60")
        phone.await_text("knows more")
        text = next(node for node in phone.nodes() if node.get("resource-id", "").endswith("/" + ident))
        left, top, _, bottom = bounds(text)
        place = str(left + 60), str((top + bottom) // 2)
        phone.adb("shell", "input", "swipe", *place, *place, str(millis))
    touch("post_body")
    phone.await_text("Linux lovers")
    touch("comment_text")
    phone.await_text("Likes tea")
    touch("comment_text", 900)
    phone.element(f"{fixture.origin}/u/teafan@other.test")
    phone.element("Open Link", tap=True)
    phone.await_text("Likes tea")


def check_copy(phone, fixture):
    """The own instance only knows the original address of a post, and the link leads to the copy on a third one."""
    fixture.asked.clear()
    link = fixture.origin.replace("127.0.0.1", "localhost") + "/post/900"
    follow(phone, link)
    fixture.await_request("The link itself", "resolve_object", q=link)
    fixture.await_request("The copy", "post", id="900")
    fixture.await_request("The original", "resolve_object", q="https://third.test/post/5")
    phone.await_text("Tea in the garden")


def check_dialog(phone, fixture):
    follow(phone, "https://slow.test/post/1")
    phone.await_text("Opening link")
    phone.element("Cancel", tap=True)
    phone.await_activity("LinkResolverActivity", active=False)
    follow(phone, "https://slow.test/post/2")
    phone.element("Open in browser", tap=True)
    phone.await_activity("WebViewActivity")
    time.sleep(7)
    phone.await_activity("WebViewActivity")


def check_viewers(phone, fixture):
    follow(phone, f"{fixture.origin}/clip.webm?download=1")
    phone.await_activity("MediaActivity")
    # Neither file is there, but the text tells what the app has taken it for.
    phone.element("video_failure")
    follow(phone, f"{fixture.origin}/api/v3/image_proxy?url=https%3A%2F%2Fother.test%2Fpicture.avif")
    phone.element("picture_failure")


def check_other_pages(phone, fixture):
    """The app opens the links of lemmy.world itself, so asking Android for an app would lead back to it for ever."""
    phone.set_preferences(link_handler="0")
    phone.adb("logcat", "-c")
    follow(phone, "https://lemmy.world/modlog")
    phone.await_activity("LinkResolverActivity", active=False)
    time.sleep(3)
    log = phone.adb("logcat", "-d", "-s", "ActivityTaskManager:I", "ActivityManager:I").splitlines()
    starts = [line for line in log if "START u0" in line and "LinkResolverActivity" in line]
    assert len(starts) == 1, "The link went around:\n" + "\n".join(starts)
    follow(phone, "file:///data/local/tmp/x.html")
    phone.await_activity("LinkResolverActivity", active=False)


def check_browser(phone, fixture):
    """The proxy is the test server itself."""
    proxy = "eu.toldi.infinityforlemmy.proxy"
    phone.set_preferences(proxy, proxy_enabled=True, proxy_type="HTTP", proxy_hostname="127.0.0.1", proxy_port=str(GUEST_PORT))
    try:
        follow(phone, WEBSITE + "/first")
        if phone.api_level < 24:
            # The web view of the image is from 2015 and cannot use a proxy. Then the app does not show the page without it.
            phone.await_activity("LinkResolverActivity", active=False)
            phone.await_activity("WebViewActivity", active=False)
            return
        phone.await_text("A test page")
        phone.await_text("page.test")
        # There is no app for mail on this device. The page has to stay.
        phone.element("Write to us", tap=True)
        time.sleep(2)
        phone.await_activity("WebViewActivity")
        phone.await_text("Some words")
        phone.element("Go on", tap=True)
        phone.await_text("The next page")
        phone.await_text("Other words")
        phone.adb("shell", "input", "keyevent", "4")
        phone.await_text("A test page")
        phone.adb("shell", "input", "keyevent", "4")
        phone.await_activity("WebViewActivity", active=False)
    finally:
        phone.set_preferences(proxy, proxy_enabled=False)


def check_shared_text(phone, fixture):
    phone.start("LinkResolverActivity", "-a", "android.intent.action.SEND", "-t", "text/plain", "--es", "android.intent.extra.TEXT",
                f"'Look at this: {fixture.origin}/post/21'")
    phone.await_text("Tea in the garden")


def check_signed_out(phone, fixture):
    """Following a link must not move someone without an account to another instance."""
    phone.clear_data()
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/", link_handler="2")
    fixture.asked.clear()
    follow(phone, "https://other.test/post/77")
    phone.await_text("Tea in the garden")
    follow(phone, "https://nowhere.invalid/post/3")
    phone.await_activity("WebViewActivity")
    follow(phone, "/post/21")
    phone.await_text("Tea in the garden")
    assert all(request["account"] is None for request in fixture.asked)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, ForumFixture(GUEST_PORT, PageHandler), GUEST_PORT) as fixture:
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            phone.set_preferences(link_handler="2")
            run_steps(args, (phone, fixture), check_own_instance, check_other_instances, check_names, check_texts, check_copy,
                      check_dialog, check_viewers, check_shared_text, check_browser, check_other_pages, check_signed_out)


if __name__ == "__main__":
    main()
