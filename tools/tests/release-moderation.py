#!/usr/bin/env python3
"""Check what moderators and administrators can do: actions from the menu of a post or a comment, the lists of reports and
applications with their counts, banning with an end, who voted, and the log, which everybody can read."""

import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture, ForumHandler, now

GUEST_PORT = 19162
DRAWER = "Open navigation drawer"
TALK = 70
# What the log calls the things that the steps do: the list, the entry and the key that says whether it was done.
LOG = {"post/remove": ("removed_posts", "mod_remove_post", "removed"), "post/lock": ("locked_posts", "mod_lock_post", "locked"),
       "post/feature": ("featured_posts", "mod_feature_post", "featured"), "comment/remove": ("removed_comments", "mod_remove_comment", "removed"),
       "community/ban_user": ("banned_from_community", "mod_ban_from_community", "banned"), "user/ban": ("banned", "mod_ban", "banned"),
       "community/mod": ("added_to_community", "mod_add_community", "removed"), "admin/purge/post": ("admin_purged_posts", "admin_purge_post", None)}


class ModerationFixture(ForumFixture):
    """The account moderates "Sample talk", and is an administrator once is_admin is set."""

    def __init__(self, port):
        super().__init__(port, ModerationHandler)
        self.is_admin = False
        self.moderated = {1: [2]}
        self.posts.append(self.post(TALK, "A heated talk", self.fan, 2))
        self.discuss(TALK, ("701", "Mild words", self.fan), ("702", "Harsh words", self.fan), ("703", "My own words", self.owner))
        self.log = []                                  # what was done, the newest first: the path, the entry and what belongs to it
        self.banned = {}                               # from the instance: the id of the person and when it ends
        self.outcasts, self.helpers = set(), {8}       # the ids of who is banned from the community, and who moderates it
        self.reports = []
        self.applications = []

    def report(self, kind, ident, thing, author, reason, community=2):
        """@param thing the post, the comment or the text of a private message"""
        text = {"post": ("original_post_name", "name"), "comment": ("original_comment_text", "content")}.get(kind)
        row = {"kind": kind, "community": community,
               f"{kind}_report": {"id": ident, "reason": reason, "resolved": False, "published": now(hours=ident),
                                  **({text[0]: thing[text[1]]} if text else {"original_pm_text": thing})},
               f"{kind}_creator": author, "creator": self.second}
        if text:
            post = thing if kind == "post" else next(post for post in self.posts if post["id"] == thing["post_id"])
            row.update(post={"id": post["id"]}, community_view=self.communities[community], **({"comment": {"id": thing["id"]}} if kind == "comment" else {}))
        self.reports.append(row)

    def apply(self, ident, name, answer):
        self.applications.append({"id": ident, "name": name, "answer": answer, "published": now(hours=ident), "admin": None,
                                  "accepted": False, "deny_reason": None})

    def note(self, path, data, account, isnt_undone, **more):
        """Writes into the log."""
        _, entry, flag = LOG[path]
        row = {"id": len(self.log) + 1, "when_": now(), "reason": data.get("reason"), "expires": None}
        if "expires" in data:
            row["expires"] = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(data["expires"]))
        if flag:
            # Lemmy writes "removed" for a moderator who is one no longer.
            row[flag] = not isnt_undone if path == "community/mod" else isnt_undone
        self.log.insert(0, (path, {entry: row, "admin" if path.startswith("admin") else "moderator": account, **more}))


class ModerationHandler(ForumHandler):
    def get_site(self, query, account):
        status, site = super().get_site(query, account)
        if "my_user" in site:
            site["my_user"]["local_user_view"]["local_user"]["admin"] = self.server.is_admin
        return status, site

    # What is done to posts, comments and people

    def find(self, kind, ident):
        fx = self.server
        return next(row for row in (fx.posts if kind == "post" else fx.comments) if row["id"] == ident)

    def show(self, kind, thing, account):
        """The thing with what is known about its author."""
        fx = self.server
        view = (fx.post_view if kind == "post" else fx.comment_view)(thing, account)
        author = thing["creator_id"]
        view.update(creator_banned_from_community=author in fx.outcasts, creator_is_moderator=author in fx.helpers,
                    creator={**view["creator"], "banned": author in fx.banned})
        return 200, {f"{kind}_view": view}

    def act(self, path, data, account, **values):
        kind = path.split("/")[0]
        thing = self.find(kind, data[f"{kind}_id"])
        thing.update(values)
        post = thing if kind == "post" else self.find("post", thing["post_id"])
        about = {"post": {"id": post["id"], "name": post["name"]}, "community": self.server.communities[post["community_id"]]}
        if kind == "comment":
            about.update(comment={"id": thing["id"], "content": thing["content"]}, commenter=thing["creator"])
        self.server.note(path, data, account, next(iter(values.values())), **about)
        return self.show(kind, thing, account)

    def post_post_remove(self, data, account):
        return self.act("post/remove", data, account, removed=data["removed"])

    def post_post_lock(self, data, account):
        return self.act("post/lock", data, account, locked=data["locked"])

    def post_post_feature(self, data, account):
        key = {"Community": "featured_community", "Local": "featured_local"}[data["feature_type"]]
        return self.act("post/feature", data, account, **{key: data["featured"]})

    def post_comment_remove(self, data, account):
        return self.act("comment/remove", data, account, removed=data["removed"])

    def post_comment_distinguish(self, data, account):
        comment = self.find("comment", data["comment_id"])
        # Lemmy's log says nothing about this.
        comment["distinguished"] = data["distinguished"]
        return self.show("comment", comment, account)

    def person(self, ident):
        return next(who for who in self.server.people if who["id"] == ident)

    def post_community_ban_user(self, data, account):
        fx = self.server
        (fx.outcasts.add if data["ban"] else fx.outcasts.discard)(data["person_id"])
        fx.note("community/ban_user", data, account, data["ban"], banned_person=self.person(data["person_id"]),
                community=fx.communities[data["community_id"]])
        return 200, {"person_view": fx.person_view(self.person(data["person_id"])), "banned": data["ban"]}

    def post_user_ban(self, data, account):
        fx = self.server
        if data["ban"]:
            fx.banned[data["person_id"]] = data.get("expires")
        else:
            fx.banned.pop(data["person_id"], None)
        fx.note("user/ban", data, account, data["ban"], banned_person=self.person(data["person_id"]))
        return 200, {"person_view": fx.person_view(self.person(data["person_id"])), "banned": data["ban"]}

    def post_community_mod(self, data, account):
        fx = self.server
        (fx.helpers.add if data["added"] else fx.helpers.discard)(data["person_id"])
        fx.note("community/mod", data, account, data["added"], modded_person=self.person(data["person_id"]),
                community=fx.communities[data["community_id"]])
        return 200, {"moderators": []}

    def post_admin_purge_post(self, data, account):
        fx = self.server
        fx.posts = [post for post in fx.posts if post["id"] != data["post_id"]]
        fx.note("admin/purge/post", data, account, True)
        return 200, {"success": True}

    # The lists

    def get_user_report_count(self, query, account):
        fx = self.server
        if not account or not fx.is_admin and not fx.moderated.get(account["id"]):
            return 400, {"error": "not_a_mod_or_admin"}
        count = {kind: sum(row["kind"] == kind and not row[f"{kind}_report"]["resolved"] for row in fx.reports)
                 for kind in ("post", "comment", "private_message")}
        return 200, {"community_id": None, "post_reports": count["post"], "comment_reports": count["comment"],
                     "private_message_reports": count["private_message"] if fx.is_admin else None}

    def list_reports(self, kind, query):
        fx = self.server
        rows = [self.show_report(row) for row in fx.reports if row["kind"] == kind
                and not (row[f"{kind}_report"]["resolved"] and query.get("unresolved_only") == "true")
                and query.get("community_id") in (None, str(row["community"]))]
        return 200, {f"{kind}_reports": self.page(rows, query)}

    @staticmethod
    def show_report(row):
        view = {name: value for name, value in row.items() if name not in ("kind", "community", "community_view")}
        return {**view, **({"community": row["community_view"]} if "community_view" in row else {})}

    def resolve(self, kind, data, account):
        row = next(row for row in self.server.reports if row["kind"] == kind and row[f"{kind}_report"]["id"] == data["report_id"])
        row[f"{kind}_report"]["resolved"] = data["resolved"]
        row["resolver"] = account
        return 200, {f"{kind}_report_view": self.show_report(row)}

    def get_post_report_list(self, query, account):
        return self.list_reports("post", query)

    def get_comment_report_list(self, query, account):
        return self.list_reports("comment", query)

    def get_private_message_report_list(self, query, account):
        return self.list_reports("private_message", query) if self.server.is_admin else (400, {"error": "not_an_admin"})

    def post_post_report_resolve(self, data, account):
        return self.resolve("post", data, account)

    def post_comment_report_resolve(self, data, account):
        return self.resolve("comment", data, account)

    def show_application(self, row):
        fx = self.server
        return {"registration_application": {"id": row["id"], "answer": row["answer"], "published": row["published"], "deny_reason": row["deny_reason"]},
                "creator_local_user": {"email": f"{row['name']}@mail.test", "accepted_application": row["accepted"]},
                "creator": {"id": 200 + row["id"], "name": row["name"], "actor_id": f"{fx.origin}/u/{row['name']}"},
                **({"admin": row["admin"]} if row["admin"] else {})}

    def get_admin_registration_application_count(self, query, account):
        return 200, {"registration_applications": sum(row["admin"] is None for row in self.server.applications)}

    def get_admin_registration_application_list(self, query, account):
        rows = [self.show_application(row) for row in self.server.applications if row["admin"] is None or query.get("unread_only") != "true"]
        return 200, {"registration_applications": self.page(rows, query)}

    def post_admin_registration_application_approve(self, data, account):
        row = next(row for row in self.server.applications if row["id"] == data["id"])
        row.update(admin=account, accepted=data["approve"], deny_reason=data.get("deny_reason"))
        return 200, {"registration_application": self.show_application(row)}

    def get_user_banned(self, query, account):
        ends = {ident: end and time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(end)) for ident, end in self.server.banned.items()}
        return 200, {"banned": [{"person": {**self.person(ident), "banned": True, "ban_expires": end}} for ident, end in ends.items()]}

    def list_votes(self, kind, query):
        fx = self.server
        rows = [{"creator": who, "score": score} for who, score in ((fx.fan, 1), (fx.peer, -1), (fx.second, 1))]
        return 200, {f"{kind}_likes": self.page(rows, query)}

    def get_post_like_list(self, query, account):
        return self.list_votes("post", query)

    def get_comment_like_list(self, query, account):
        return self.list_votes("comment", query)

    def get_modlog(self, query, account):
        fx = self.server
        kinds = {entry.title().replace("_", ""): path for path, (_, entry, _) in LOG.items()}

        def is_wanted(path, view):
            who = view.get("banned_person") or view.get("modded_person") or view.get("commenter") or {}
            return (kinds.get(query.get("type_"), path) == path
                    and query.get("community_id") in (None, str(view.get("community", {}).get("id")))
                    and query.get("post_id") in (None, str(view.get("post", {}).get("id")))
                    and query.get("comment_id") in (None, str(view.get("comment", {}).get("id")))
                    and query.get("other_person_id") in (None, str(who.get("id"))))
        lists = {name: self.page([view for path, view in fx.log if LOG[path][0] == name and is_wanted(path, view)], query)
                 for name, _, _ in LOG.values()}
        # Lemmy leaves out who it was for everybody else.
        return 200, lists if account else {name: [{key: value for key, value in view.items() if key not in ("moderator", "admin")} for view in rows]
                                           for name, rows in lists.items()}


def back(phone):
    phone.adb("shell", "input", "keyevent", "4")


def open_home(phone):
    phone.restart("MainActivity")
    phone.element("post_title")


def open_drawer(phone):
    phone.element(DRAWER, tap=True)
    phone.await_text("Shown Name")


def moderate(phone, title, action):
    """Chooses an action for a post from its menu."""
    left, top, right, bottom = bounds(phone.bring_up(title))
    phone.adb("shell", "input", "swipe", *(str((left + right) // 2), str((top + bottom) // 2)) * 2, "900")
    phone.await_text("Share")
    choose(phone, "Moderation")
    choose(phone, action)


def choose(phone, name):
    """Chooses an entry of a sheet, which can be longer than the screen."""
    for _ in range(5):
        if name in phone.texts():
            return phone.element(name, tap=True)
        phone.swipe((0.5, 0.8), (0.5, 0.4), 300)
    raise AssertionError(f"The sheet has no {name!r}: {phone.texts()}")


def await_tab(phone, *names):
    """Waits until these are among the tabs, which can be written in capitals."""
    deadline = time.monotonic() + 20
    wanted = {name.upper() for name in names}
    while not wanted <= {text.upper() for text in phone.texts()}:
        assert time.monotonic() < deadline, f"The tabs are not {names}: {phone.texts()}"
        time.sleep(0.5)


def turn_to(phone, text):
    """Goes through the pages until this is on one of them."""
    for _ in range(8):
        if text in phone.texts():
            return
        phone.swipe((0.9, 0.5), (0.1, 0.5), 150)
        time.sleep(1)
    raise AssertionError(f"No page has {text!r}: {phone.texts()}")


def check_drawer(phone, fixture):
    """The drawer counts what waits for a moderator, and leads there."""
    open_home(phone)
    open_drawer(phone)
    phone.element("Moderation (3)", tap=True)
    phone.await_activity("ModerationActivity")
    await_tab(phone, "Post reports (1)", "Comment reports (2)", "Moderation log")
    phone.await_text("Spam in the title")
    assert not fixture.asked_for("admin/registration_application/count"), "Only administrators may ask for applications"
    print("The drawer says how many reports are open.", flush=True)


def check_open_tab(phone, fixture):
    """The names do not all fit on a phone of the usual width. The open one is in sight, also when the others get their numbers."""
    with phone.width(360) as screen:
        phone.restart("ModerationActivity", "--es", "list", "LOG")
        phone.await_text("Comment reports (2)")
        time.sleep(1)
        # The tab itself may reach the edge. Its name does so only if a part of it is out of sight.
        left, _, right, _ = next(bounds(node) for node in phone.nodes() if node.get("text") == "Moderation log")
    assert 0 < left < right < screen, f"The name of the open tab is from {left} to {right}, of {screen}"
    print("The open tab is in sight.", flush=True)


def check_reports(phone, fixture):
    phone.restart("ModerationActivity", behind="MainActivity")
    phone.await_text("Spam in the title")
    found = phone.texts()
    assert "Tea in the garden" in found and any("second@" in text for text in found), f"The report shows {found}"
    fixture.asked.clear()
    phone.element("Resolve report", tap=True)
    fixture.await_request("Resolving", "post/report/resolve", report_id=1, resolved=True)
    phone.await_text("Resolved by tester@")
    # The count follows, while the report stays until the list is loaded again.
    await_tab(phone, "Post reports", "Comment reports (2)")
    phone.menu("Refresh")
    phone.await_text("No reports")
    phone.menu("Unresolved only")
    fixture.await_request("All reports", "post/report/list", unresolved_only="false")
    phone.await_text("Spam in the title")
    phone.element("Reopen report", tap=True)
    fixture.await_request("Reopening", "post/report/resolve", report_id=1, resolved=False)
    phone.element("Tea in the garden", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    back(phone)
    phone.await_activity("ModerationActivity")
    with phone.landscape():
        phone.await_text("Spam in the title")
    print("Reports can be resolved, reopened and followed to what they are about.", flush=True)


def check_posts(phone, fixture):
    """A moderator's actions are in the menu of a post, and show on it at once."""
    open_home(phone)
    moderate(phone, "Tea in the garden", "Lock post")
    fixture.await_request("Locking", "post/lock", post_id=21, locked=True)
    phone.below("Tea in the garden", "post_lock")
    moderate(phone, "Tea in the garden", "Unlock post")
    fixture.await_request("Unlocking", "post/lock", post_id=21, locked=False)
    moderate(phone, "Tea in the garden", "Remove from community")
    phone.await_text("Reason (optional)")
    phone.enter("reason", "Rule%s1")
    phone.element("OK", tap=True)
    fixture.await_request("Removing", "post/remove", post_id=21, removed=True, reason="Rule 1")
    moderate(phone, "Tea in the garden", "Restore to community")
    phone.element("OK", tap=True)
    fixture.await_request("Restoring", "post/remove", post_id=21, removed=False)
    fixture.asked.clear()
    moderate(phone, "Tea in the garden", "Ban author from community")
    phone.await_text("teafan@other.test")
    phone.enter("days", "3")
    phone.element("Also remove their posts and comments", tap=True)
    phone.element("OK", tap=True)
    ban, = fixture.await_request("Banning", "community/ban_user", person_id=8, community_id=2, ban=True, remove_data=True)
    days = (ban["parameters"]["expires"] - time.time()) / 86400
    assert 2.9 < days < 3.1, f"The ban ends after {days} days"
    moderate(phone, "Tea in the garden", "Unban author from community")
    phone.element("OK", tap=True)
    fixture.await_request("Unbanning", "community/ban_user", person_id=8, ban=False, remove_data=False)
    print("Posts can be locked and removed, and their authors banned, from the menu of a post.", flush=True)


def check_refusal(phone, fixture):
    """What the instance refuses is taken back."""
    fixture.refused["post/lock"] = "not_a_moderator"
    open_home(phone)
    moderate(phone, "Tea in the garden", "Lock post")
    fixture.await_request("Locking", "post/lock", post_id=21, locked=True)
    time.sleep(1)
    assert phone.below("Tea in the garden", "post_lock", waits=False) is None, "The post still looks locked"
    fixture.refused.clear()
    print("What the instance refuses does not stay on the screen.", flush=True)


def open_comment_menu(phone, text):
    """Opens what a moderator can do with a comment."""
    phone.scroll_to(text)
    phone.tap(phone.below(text, "comment_more"))
    phone.await_text("Share")
    choose(phone, "Moderation")


def check_comments(phone, fixture):
    phone.restart("ViewPostDetailActivity", "--ei", "EPI", str(TALK))
    phone.await_text("Mild words")
    open_comment_menu(phone, "Harsh words")
    choose(phone, "Remove from community")
    phone.await_text("Reason (optional)")
    phone.element("OK", tap=True)
    fixture.await_request("Removing a comment", "comment/remove", comment_id=702, removed=True)
    phone.await_text("Harsh words", gone=True)
    open_comment_menu(phone, "My own words")
    found = phone.texts()
    assert "Ban author from community" not in found, f"Moderators can ban themselves: {found}"
    choose(phone, "Distinguish as moderator")
    fixture.await_request("Distinguishing a comment", "comment/distinguish", comment_id=703, distinguished=True)
    open_comment_menu(phone, "Mild words")
    choose(phone, "View votes")
    phone.await_activity("ModerationActivity")
    phone.await_text("teafan@other.test")
    fixture.await_request("The votes", "comment/like/list", comment_id="701")
    phone.swipe((0.1, 0.5), (0.9, 0.5), 150)
    phone.await_text("No entries")
    fixture.await_request("The log about a comment", "modlog", comment_id="701")
    print("Comments can be removed and distinguished, and moderators see who voted.", flush=True)


def check_log(phone, fixture):
    """Follows the other steps, whose traces are in it."""
    phone.restart("ViewUserDetailActivity", "--es", "EQUNK", "teafan@other.test")
    phone.await_text("Likes tea")
    phone.menu("Moderation log")
    phone.await_text("Unbanned from the community")
    found = phone.texts()
    assert "Banned from the community" in found and "teafan@other.test" in found, f"The log about a person shows {found}"
    assert any("Sample talk" in text or "sample@" in text for text in found), f"It does not say where: {found}"
    phone.restart("InstanceInfoActivity")
    phone.await_text("About this instance")
    phone.menu("Moderation log")
    phone.await_text("Removed a comment")
    phone.element("Filter the moderation log by action", tap=True)
    phone.element("Post locks", tap=True)
    fixture.await_request("Some actions", "modlog", type_="ModLockPost")
    phone.await_text("Locked a post")
    phone.await_text("Unlocked a post")
    assert "Removed a comment" not in phone.texts(), "The log is not filtered"
    phone.element("Unlocked a post", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    print("The log can be read about a person and about the instance, and filtered.", flush=True)


def check_administration(phone, fixture):
    fixture.is_admin = True
    phone.sign_in("tester", fixture.origin)
    time.sleep(3)
    phone.restart("ModerationActivity")
    await_tab(phone, "Post reports (1)", "Comment reports (2)")
    turn_to(phone, "I like tea very much")
    phone.element("newbie@" + fixture.host, tap=True)
    phone.element("Approve", tap=True)
    fixture.await_request("Approving", "admin/registration_application/approve", id=1, approve=True)
    phone.await_text("Approved by tester@")
    phone.element("robot@" + fixture.host, tap=True)
    phone.element("Deny", tap=True)
    phone.enter("reason", "No")
    phone.element("OK", tap=True)
    fixture.await_request("Denying", "admin/registration_application/approve", id=2, approve=False, deny_reason="No")
    phone.await_text("Denied by tester@")

    phone.restart("ViewUserDetailActivity", "--es", "EQUNK", "bob@remote.test")
    phone.await_text("Likes tea")
    phone.menu("Administer user")
    phone.element("Ban from instance", tap=True)
    phone.await_text("Days (empty: permanent)")
    phone.element("OK", tap=True)
    fixture.await_request("Banning from the instance", "user/ban", person_id=7, ban=True, remove_data=False)
    phone.restart("ModerationActivity")
    turn_to(phone, "Banned permanently")
    phone.element("Unban from instance", tap=True)
    phone.element("OK", tap=True)
    fixture.await_request("Unbanning from the instance", "user/ban", person_id=7, ban=False)
    phone.await_text("Unbanned from the instance")

    open_home(phone)
    moderate(phone, "Post 1", "Purge permanently")
    phone.await_text("cannot be undone")
    phone.element("OK", tap=True)
    fixture.await_request("Purging", "admin/purge/post", post_id=1001)
    print("Administrators decide on applications, ban people and purge posts.", flush=True)


def check_signed_out(phone, fixture):
    phone.clear_data()
    phone.set_preferences(anonymous_account_instance=fixture.origin + "/")
    fixture.asked.clear()
    phone.start("ViewSubredditDetailActivity", "--es", "ECFNK", "sample@" + fixture.host)
    phone.await_text("Sample talk")
    phone.menu("Moderation")
    phone.await_text("Removed a comment")
    found = phone.texts()
    assert not any("reports" in text.lower() for text in found), f"Without an account, there are reports: {found}"
    assert not fixture.asked_for("user/report_count"), "Without an account, the app asks for reports"
    print("Everybody can read the log of a community.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ModerationFixture(GUEST_PORT)
        fixture.add_posts(30)
        fixture.report("post", 1, fixture.posts[0], fixture.fan, "Spam in the title")
        for ident, reason in (701, "Off topic"), (702, "Rude"):
            fixture.report("comment", ident, next(row for row in fixture.comments if row["id"] == ident), fixture.fan, reason)
        fixture.apply(1, "newbie", "I like tea very much")
        fixture.apply(2, "robot", "Buy cheap tea")
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            time.sleep(4)
            run_steps(args, (phone, fixture), check_drawer, check_open_tab, check_reports, check_posts, check_refusal, check_comments,
                      check_log, check_administration, check_signed_out)


if __name__ == "__main__":
    main()
