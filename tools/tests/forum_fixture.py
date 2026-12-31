"""A small Lemmy 0.19 instance in memory: communities, people, posts and comments. It remembers what the accounts do with
them: subscriptions, blocks, votes, what they write and upload, and which posts are saved, read or hidden.

It keeps every request, so that a check can tell what the app asked for, and for whom.
"""

from datetime import datetime, timedelta, timezone
from email.parser import BytesParser
from email.policy import default
import io
import json
import re
import struct
import threading
import time
from urllib.parse import parse_qsl, urlsplit
import zlib

from inbox_fixture import Handler, InboxFixture, message, person

OTHER = "https://other.test"
PUBLISHED = "2026-01-01T10:00:00Z"
LANGUAGES = {0: ("und", "Undetermined"), 32: ("de", "Deutsch"), 37: ("en", "English"), 47: ("fr", "Français")}


def now(**ago):
    """The time as Lemmy writes it, now or for example now(hours=2) ago."""
    return (datetime.now(timezone.utc) - timedelta(**ago)).strftime("%Y-%m-%dT%H:%M:%SZ")


def picture_size(data):
    """Width and height of a PNG or JPEG, or None."""
    if data.startswith(b"\x89PNG"):
        return struct.unpack(">II", data[16:24])
    place = 2
    while data.startswith(b"\xff\xd8") and place < len(data):
        _, marker, size = struct.unpack(">BBH", data[place:place + 4])
        if 0xC0 <= marker <= 0xC2:
            return struct.unpack(">HH", data[place + 5:place + 9])[::-1]
        place += 2 + size
    return None


def picture_colours(png):
    """The colours in a PNG as Android writes it, as (red, green, blue)."""
    width, _, _, kind = struct.unpack(">IIBB", png[16:26])
    step = {2: 3, 6: 4}[kind]
    packed, place = b"", 8
    while place < len(png):
        size, tag = struct.unpack(">I4s", png[place:place + 8])
        if tag == b"IDAT":
            packed += png[place + 8:place + 8 + size]
        place += size + 12
    rows, colours, line = zlib.decompress(packed), set(), bytes(width * step)
    for start in range(0, len(rows), width * step + 1):
        above, line = line, bytearray(rows[start + 1:start + 1 + width * step])
        for n in range(len(line)):
            left, corner = (line[n - step], above[n - step]) if n >= step else (0, 0)
            line[n] = (line[n] + {
                0: lambda: 0,
                1: lambda: left,
                2: lambda: above[n],
                3: lambda: (left + above[n]) // 2,
                4: lambda: min((left, above[n], corner), key=lambda value: abs(left + above[n] - corner - value)),
            }[rows[start]]()) & 255
        colours.update(zip(line[::step], line[1::step], line[2::step]))
    return colours


class ForumFixture(InboxFixture):
    def __init__(self, guest_port, handler=None):
        super().__init__(guest_port, handler or ForumHandler)
        self.host = self.origin.removeprefix("http://")
        # The name that the owner shows differs from the one they sign in with, as it does for many people.
        self.owner["display_name"] = "Shown Name"
        self.fan = person(OTHER, "teafan", 8)
        self.fan["display_name"] = "Tea Fan"
        self.people = [self.owner, self.second, self.peer, self.fan]
        self.communities = {2: self.community(2, "sample", "Sample talk", self.origin),
                            3: self.community(3, "linux", "Linux lovers", OTHER),
                            4: self.community(4, "teagarden", "Tea garden", OTHER),
                            6: self.community(6, "teagarden", "Tea garden at home", self.origin)}
        self.followed = {1: [2, 3], 9: []}             # the communities of each account
        self.moderated = {}
        self.blocked = {"person": [7], "community": [], "instance": [5]}
        self.instances = {5: "loud.test", 11: "other.test"}
        self.cut_off = {12: "cut-off.test"}            # the instances that this one does not want to know
        self.choices = {1: {}, 9: {}}                  # the settings of the accounts, such as "default_sort_type"
        self.posts = [self.post(21, "Tea in the garden", self.fan, 2), self.post(23, "Sensitive tea", self.fan, 2, nsfw=True)]
        self.comments = [self.comment(100 + n, f"Tea comment {n}", self.owner if n == 1 else self.fan, 21) for n in range(1, 61)]
        self.discussions = set()                       # the posts that have comments of their own, instead of these
        self.longest_tree = 300                        # so many comments come at once when the app asks for a tree
        # What this instance finds under the addresses of others, and the original address of a post of which another has a copy.
        self.elsewhere = {f"{OTHER}/post/77": ("post", 21), f"{OTHER}/comment/88": ("comment", 105), "https://third.test/post/5": ("post", 21)}
        self.copies = {"900": "https://third.test/post/5"}
        # What the accounts did with posts, the oldest first. The keys are the ids of the account and of the post.
        self.read, self.saved, self.hidden, self.votes = {}, {}, {}, {}
        self.saved_comments, self.comment_votes = {}, {}
        self.seen = {}                                 # how many comments a post had when the account last opened it
        self.large = {}                                # numbers as on a large instance, such as "subscribers", for everything that has them
        self.failures = 0                              # how many of the next requests for lists of posts fail
        self.refused = {}                              # the changes that fail, such as "post/like", and Lemmy's name for the reason
        self.asked = []
        self.notices = []                              # the replies and mentions in the inboxes, see notify
        self.site_languages = [0, 32, 37]              # the languages that the instance allows
        self.languages = {3: [0, 37]}                  # the languages of the communities that do not allow all of these
        self.pages = {"https://www.example.org/page": "An example page"}  # the titles of pages that this instance can read
        self.files = {}                                # what was uploaded: the name with its type, its bytes, the account and the time
        self.undeletable = set()                       # the names of files that this instance does not want to delete
        self.uploads_gate = threading.Event()          # the list of uploads waits while this is not set
        self.uploads_gate.set()
        self.longest_side = 8000                       # of a picture that can be uploaded
        self.upload_seconds = 0                        # how long the instance looks through a file before it answers
        self.site_seconds = 0                          # how long it takes to say who is signed in

    @staticmethod
    def community(ident, name, title, origin, **values):
        return {"id": ident, "name": name, "title": title, "actor_id": f"{origin}/c/{name}", "description": f"About {name}",
                "nsfw": False, "posting_restricted_to_mods": False, "removed": False, "deleted": False, "hidden": False,
                "local": origin != OTHER, "instance_id": 11 if origin == OTHER else 1, "published": PUBLISHED, "visibility": "Public", **values}

    def post(self, ident, title, creator, community_id, **values):
        return {"id": ident, "name": title, "community_id": community_id, "creator_id": creator["id"], "nsfw": False,
                "ap_id": f"{self.origin}/post/{ident}", "published": PUBLISHED, "locked": False, "deleted": False, "removed": False,
                "featured_community": False, "featured_local": False, "local": True, "language_id": 0, "creator": creator, **values}

    def add_posts(self, count, communities=(2, 3, 4, 6)):
        """Fills lists: "Post 1" is the newest one, and each of the others an hour older than the one before."""
        for n in range(1, count + 1):
            self.posts.append(self.post(1000 + n, f"Post {n}", self.fan, communities[n % len(communities)], published=now(hours=n)))

    def comment(self, ident, content, creator, post_id):
        return {"id": ident, "content": content, "post_id": post_id, "creator_id": creator["id"], "path": f"0.{ident}",
                "published": PUBLISHED, "ap_id": f"{self.origin}/comment/{ident}", "deleted": False, "removed": False,
                "distinguished": False, "local": True, "language_id": 0, "creator": creator}

    def upload(self, name, account, kind="image/png", data=b"", **ago):
        """Something that an account has uploaded before. A picture has the size that its name begins with, such as 640x480-tea.png."""
        self.files[name] = {"type": kind, "data": data, "account": account["name"], "published": now(**ago)}

    def discuss(self, post_id, *rows):
        """Gives a post comments of its own: for each the path, such as "1.2" for comment 2 that answers comment 1, the text,
        the author and, if there is more to say, a dictionary."""
        self.discussions.add(post_id)
        for path, content, creator, *values in rows:
            comment = self.comment(int(path.split(".")[-1]), content, creator, post_id)
            comment.update(path=f"0.{path}", **(values[0] if values else {}))
            self.comments.append(comment)

    def notify(self, kind, ident, recipient, comment_id, **ago):
        """Puts a comment into the inbox of an account, as a "reply" or a "mention"."""
        self.notices.append({"kind": kind, "id": ident, "recipient_id": recipient["id"], "comment_id": comment_id, "read": False,
                             "published": now(**ago)})

    def write(self, sender, recipient, content, **ago):
        """Sends a private message."""
        row = message(max((row["private_message"]["id"] for row in self.messages), default=0) + 1, sender, recipient, content)
        row["private_message"].update(published=now(**ago), ap_id=f"{self.origin}/private_message/{len(self.messages) + 1}", local=True)
        self.messages.insert(0, row)
        return row

    def comments_on(self, post_id):
        own = post_id in self.discussions
        return [row for row in self.comments if (row["post_id"] == post_id if own else row["post_id"] not in self.discussions)]

    def asked_for(self, path, **parameters):
        """The requests for a path of the API that had these parameters; None stands for one that must be missing."""
        return [request for request in self.asked if request["path"] == "/api/v3/" + path
                and all(request["parameters"].get(key) == value for key, value in parameters.items())]

    def await_request(self, what, path, **parameters):
        """Waits until the app has asked for this. What it is about names the step in case it does not."""
        deadline = time.monotonic() + 20
        while not (found := self.asked_for(path, **parameters)):
            if time.monotonic() > deadline:
                asked = [request for request in self.asked if request["path"].endswith(path)]
                raise AssertionError(f"{what}: no request for {path} with {parameters}, only {asked}")
            time.sleep(0.3)
        return found

    def counts(self, **usual):
        return {name: self.large.get(name, value) for name, value in usual.items()}

    def community_view(self, ident, account):
        return {"community": self.communities[ident], "blocked": ident in self.blocked["community"],
                "counts": self.counts(subscribers=1200 + ident, users_active_month=12, posts=3, comments=4),
                "subscribed": "Subscribed" if account and ident in self.followed[account["id"]] else "NotSubscribed"}

    def person_view(self, who):
        return {"person": {"banned": False, "published": PUBLISHED, "local": who["actor_id"].startswith(self.origin), "deleted": False,
                           "bot_account": False, "instance_id": 1, **who},
                "is_admin": False, "counts": self.counts(person_id=who["id"], post_count=2, comment_count=61)}

    def post_view(self, post, account=None):
        key = (account and account["id"], post["id"])
        vote = self.votes.get(key, 0)
        ups, downs, comments = 3 + (vote > 0), 1 + (vote < 0), self.large.get("comments", len(self.comments_on(post["id"])))
        view = {"post": {name: value for name, value in post.items() if name != "creator"}, "creator": post["creator"],
                "community": self.communities[post["community_id"]], "creator_is_moderator": False, "creator_is_admin": False,
                "saved": key in self.saved, "read": key in self.read, "hidden": key in self.hidden, "subscribed": "Subscribed",
                "creator_blocked": False, "unread_comments": comments - self.seen.get(key, 0),
                "counts": self.counts(upvotes=ups, downvotes=downs, score=ups - downs, comments=comments, child_count=0,
                                      published=post["published"], newest_comment_time=post["published"])}
        if vote:
            view["my_vote"] = vote
        return view

    def with_link(self, address, account, but=None):
        """The posts with exactly this link, without the one with this id."""
        return [self.post_view(post, account) for post in self.posts if address and post.get("url") == address and post["id"] != but]

    def is_listed(self, post, query, account):
        """Whether Lemmy lists the post for these parameters. See PostQuery in crates/db_views/src/post_view.rs."""
        community, who = self.communities[post["community_id"]], account and account["id"]
        key, kind = (who, post["id"]), query.get("type_", "Local")
        vote = self.votes.get(key, 0)
        names = [f"{community['name']}@{urlsplit(community['actor_id']).netloc}"] + [community["name"]] * community["local"]

        def wants(name, otherwise="false"):
            return query.get(name, otherwise) == "true"
        return ((not post["nsfw"] or wants("show_nsfw"))
                and (not post["deleted"] or post["creator_id"] == who)
                and post["community_id"] not in (self.blocked["community"] if who else ())
                and (query["community_name"] in names if "community_name" in query else
                     kind == "All" or kind == "Local" and community["local"]
                     or kind == "Subscribed" and post["community_id"] in self.followed.get(who, [])
                     or kind == "ModeratorView" and post["community_id"] in self.moderated.get(who, []))
                and (key in self.saved if wants("saved_only") else key not in self.read or wants("show_read", "true"))
                and (key not in self.hidden or wants("show_hidden"))
                and (vote > 0 or not wants("liked_only")) and (vote < 0 or not wants("disliked_only")))

    def comment_view(self, comment, account=None):
        post = next(post for post in self.posts if post["id"] == comment["post_id"])
        key, ident = (account and account["id"], comment["id"]), str(comment["id"])
        vote, community = self.comment_votes.get(key, 0), post["community_id"]
        ups, downs = 3 + (vote > 0), 1 + (vote < 0)
        view = {**self.post_view(post, account), "creator": comment["creator"], "saved": key in self.saved_comments,
                "comment": {name: value for name, value in comment.items() if name != "creator"},
                "creator_is_admin": comment["creator"] is self.second,
                "creator_is_moderator": community in self.moderated.get(comment["creator_id"], []),
                # The replies on all levels, also those that the account does not get to see
                "counts": self.counts(upvotes=ups, downvotes=downs, score=ups - downs,
                                      child_count=sum(ident in row["path"].split(".")[:-1] for row in self.comments))}
        if comment["deleted"] or comment["removed"]:
            view["comment"]["content"] = ""
        view.pop("my_vote", None)
        if vote:
            view["my_vote"] = vote
        return view


class ForumHandler(Handler):
    for_guests = ()                                    # the changes that need no account, such as "user/register"

    def do_GET(self):
        fx, uri = self.server, urlsplit(self.path)
        query, account = dict(parse_qsl(uri.query)), self.account()
        if picture := re.fullmatch(r"/pictrs/image/(\d+)x(\d+).*", uri.path):
            return self.send_png(int(picture[1]), int(picture[2]))
        if uri.path.startswith("/pictrs/image/delete/"):
            token, name = uri.path.split("/")[-2:]
            if name in fx.undeletable:
                return self.send_json(500, {"msg": "The file is still needed"})
            if account and token == f"delete-{name}" and fx.files.get(name, {}).get("account") == account["name"]:
                del fx.files[name]
            self.send_response(204)
            return self.end_headers()
        fx.asked.append({"method": "GET", "path": uri.path, "parameters": query, "account": account and account["name"]})
        answer = getattr(self, "get_" + uri.path.removeprefix("/api/v3/").replace("/", "_"), None)
        if answer is None:
            return super().do_GET()
        status, body = answer(query, account)
        self.send_json(status, body)

    def do_POST(self):
        fx = self.server
        body = self.rfile.read(int(self.headers["Content-Length"]))
        account, path = self.account(), urlsplit(self.path).path
        if path == "/pictrs/image":
            return self.send_json(*self.keep_file(body, account))
        data = json.loads(body)
        fx.asked.append({"method": self.command, "path": path, "parameters": data, "account": account and account["name"]})
        if reason := fx.refused.get(path.removeprefix("/api/v3/")):
            return self.send_json(400, {"error": reason})
        answer = getattr(self, "post_" + path.removeprefix("/api/v3/").replace("/", "_"), None)
        if answer is None:
            self.rfile = io.BytesIO(body)
            return super().do_POST()
        may_change = account or path.removeprefix("/api/v3/") in self.for_guests
        status, body = answer(data, account) if may_change else (401, {"error": "not_logged_in"})
        self.send_json(status, body)

    do_PUT = do_POST

    def keep_file(self, body, account):
        """Answers like pict-rs, which keeps the files behind Lemmy."""
        fx = self.server
        head = b"Content-Type: " + self.headers["Content-Type"].encode() + b"\r\n\r\n"
        parts = list(BytesParser(policy=default).parsebytes(head + body).iter_parts())
        if not account or len(parts) != 1 or parts[0].get_param("name", header="content-disposition") != "images[]":
            return 400, {"error": "incorrect_login"}
        time.sleep(fx.upload_seconds)
        data, kind = parts[0].get_payload(decode=True), parts[0].get_content_type()
        width, height = picture_size(data) or (320, 180)
        if max(width, height) > fx.longest_side:
            return 400, {"msg": "Error in upload: Too wide", "code": "validate-width"}
        name = f"{width}x{height}-{len(fx.files) + 1}.{kind.split('/')[1]}"
        fx.upload(name, account, kind, data)
        return 201, {"msg": "ok", "files": [{"file": name, "delete_token": f"delete-{name}"}]}

    def page(self, rows, query):
        """One page of a list, as large as the app asks for."""
        size, first = int(query.get("limit", 10)), int(query.get("page", 1)) - 1
        return rows[first * size:(first + 1) * size]

    def get_site(self, query, account):
        fx = self.server
        account = account or fx.accounts.get(query.get("auth"))
        time.sleep(fx.site_seconds)
        site = {"version": "0.19.21", "admins": [fx.person_view(fx.second)],
                "all_languages": [{"id": ident, "code": code, "name": name} for ident, (code, name) in LANGUAGES.items()],
                "discussion_languages": fx.site_languages,
                "site_view": {"site": {"id": 1, "name": "Forum fixture", "sidebar": "About this instance"},
                              "local_site": {"enable_nsfw": True, "enable_downvotes": True, "community_creation_admin_only": False},
                              "counts": fx.counts(users=4, posts=2, comments=60, communities=4, users_active_month=2)}}
        if account:
            instances = [{"instance": {"id": ident, "domain": fx.instances[ident]}} for ident in fx.blocked["instance"]]
            site["my_user"] = {
                "local_user_view": {"person": account, "local_user": {"id": account["id"], "admin": False, **fx.choices[account["id"]]},
                                    "counts": {"post_count": 1, "comment_count": 1}},
                "follows": [{"community": fx.communities[ident], "follower": account} for ident in fx.followed[account["id"]]],
                "moderates": [{"community": fx.communities[ident], "moderator": account} for ident in fx.moderated.get(account["id"], [])],
                "discussion_languages": [], "instance_blocks": instances,
                "person_blocks": [{"person": account, "target": who} for who in fx.people if who["id"] in fx.blocked["person"]],
                "community_blocks": [{"person": account, "community": fx.communities[ident]} for ident in fx.blocked["community"]]}
        return 200, site

    def get_federated_instances(self, query, account):
        fx = self.server
        linked, blocked = ([{"id": ident, "domain": domain, "published": PUBLISHED, "software": "lemmy", "version": "0.19.21"}
                            for ident, domain in instances.items()] for instances in (fx.instances, fx.cut_off))
        return 200, {"federated_instances": {"linked": linked, "allowed": [], "blocked": blocked}}

    def get_community(self, query, account):
        fx, name = self.server, query.get("name", "")
        for ident, community in fx.communities.items():
            full = f"{community['name']}@{urlsplit(community['actor_id']).netloc}"
            if query.get("id") == str(ident) or name == full or (name == community["name"] and community["local"]):
                return 200, {"community_view": fx.community_view(ident, account), "discussion_languages": fx.languages.get(ident, []),
                             "moderators": [{"community": community, "moderator": fx.fan}]}
        return 404, {"error": "couldnt_find_community"}

    def get_community_list(self, query, account):
        fx = self.server
        return 200, {"communities": self.page([fx.community_view(ident, account) for ident in fx.communities], query)}

    def get_user(self, query, account):
        fx, name = self.server, query.get("username", "")
        for who in fx.people:
            host = urlsplit(who["actor_id"]).netloc
            if name == f"{who['name']}@{host}" or (name == who["name"] and host == fx.host) or query.get("person_id") == str(who["id"]):
                view = fx.person_view(who)
                view["person"].update(bio="Likes **tea**", bot_account=who is fx.fan)
                own = [fx.comment_view(comment, account) for comment in fx.comments if comment["creator"] is who]
                moderates = [{"community": fx.communities[ident], "moderator": who} for ident in fx.moderated.get(who["id"], [])]
                return 200, {"person_view": view, "moderates": moderates, "comments": self.page(own, query),
                             "posts": self.page([fx.post_view(post, account) for post in fx.posts if post["creator"] is who], query)}
        return 404, {"error": "couldnt_find_person"}

    def get_post_list(self, query, account):
        """A cursor names the last post of a page, so that what happens to posts meanwhile does not move the next page."""
        fx = self.server
        if fx.failures > 0:
            fx.failures -= 1
            return 500, {"error": "fixture"}
        # All posts have the same score, so the newest are also the hottest. "Tea in the garden" is old, but active.
        by_age = query.get("sort") in ("New", "Hot")
        rows = sorted(fx.posts, key=lambda post: post["published"], reverse=True) if by_age else fx.posts
        if query.get("saved_only") == "true":
            order = [ident for who, ident in reversed(fx.saved) if account and who == account["id"]]
            rows = sorted((post for post in rows if post["id"] in order), key=lambda post: order.index(post["id"]))
        if "page_cursor" in query:
            rows = rows[[f"P{post['id']:x}" for post in rows].index(query["page_cursor"]) + 1:]
        rows = self.page([post for post in rows if fx.is_listed(post, query, account)], query)
        return 200, {"posts": [fx.post_view(post, account) for post in rows], "next_page": f"P{rows[-1]['id']:x}" if rows else None}

    def get_post(self, query, account):
        fx, ident = self.server, query.get("id")
        if ident in fx.copies:
            return 200, {"post_view": fx.post_view({**fx.posts[0], "id": int(ident), "ap_id": fx.copies[ident]}, account),
                         "moderators": [], "cross_posts": []}
        found = [post for post in fx.posts if str(post["id"]) == ident]
        if not found:
            return 404, {"error": "couldnt_find_post"}
        # The answer still tells how it was before this visit.
        view = fx.post_view(found[0], account)
        if account:
            key = account["id"], found[0]["id"]
            fx.read[key], fx.seen[key] = True, len(fx.comments_on(found[0]["id"]))
        return 200, {"post_view": view, "moderators": [], "cross_posts": fx.with_link(found[0].get("url"), account, found[0]["id"])}

    def get_post_site_metadata(self, query, account):
        title = self.server.pages.get(query.get("url"))
        return 200, {"metadata": {"title": title, "content_type": "text/html"} if title else {}}

    def get_comment(self, query, account):
        fx = self.server
        found = [comment for comment in fx.comments if str(comment["id"]) == query.get("id")]
        return (200, {"comment_view": fx.comment_view(found[0], account), "recipient_ids": []}) if found else (404, {"error": "couldnt_find_comment"})

    def get_comment_list(self, query, account):
        """A tree if the app says how deep it may be, and one page of a plain list otherwise. See CommentQuery in
        crates/db_views/src/comment_view.rs."""
        fx, parent, who = self.server, query.get("parent_id"), account and account["id"]
        if fx.failures > 0:
            fx.failures -= 1
            return 500, {"error": "fixture"}
        if int(query.get("limit", 10)) > 50:
            return 400, {"error": "couldnt_get_comments"}
        rows = fx.comments_on(int(query["post_id"])) if "post_id" in query else list(fx.comments)
        if "post_id" in query and query.get("type_") != "All":
            rows = []  # What comes then depends on the account's settings.
        rows = [row for row in rows if (parent is None or parent in row["path"].split("."))
                and not (who and row["creator_id"] in fx.blocked["person"])
                and (query.get("saved_only") != "true" or (who, row["id"]) in fx.saved_comments)
                and (query.get("liked_only") != "true" or fx.comment_votes.get((who, row["id"]), 0) > 0)
                and (query.get("disliked_only") != "true" or fx.comment_votes.get((who, row["id"]), 0) < 0)]
        # The hottest ones are those that are listed first.
        if query.get("sort") in ("New", "Old"):
            rows.sort(key=lambda row: (row["published"], row["id"]), reverse=query["sort"] == "New")
        rows.sort(key=lambda row: not row["distinguished"])
        if "max_depth" not in query:
            return 200, {"comments": self.page([fx.comment_view(row, account) for row in rows], query)}
        above = next((row["path"].count(".") for row in fx.comments if str(row["id"]) == parent), 0)
        rows = [row for row in rows if row["path"].count(".") <= above + int(query["max_depth"])]
        rows.sort(key=lambda row: row["path"].split(".")[:-1])
        return 200, {"comments": [fx.comment_view(row, account) for row in rows[:fx.longest_tree]]}

    def get_resolve_object(self, query, account):
        fx, address = self.server, query.get("q", "")
        if "slow" in address:
            time.sleep(6)
        own = {row["ap_id"]: (kind, row["id"]) for kind, rows in (("post", fx.posts), ("comment", fx.comments)) for row in rows}
        if address not in fx.elsewhere | own:
            return 400, {"error": "couldnt_find_object"}
        kind, ident = (fx.elsewhere | own)[address]
        if kind == "post":
            return 200, {"post": fx.post_view(next(post for post in fx.posts if post["id"] == ident))}
        return 200, {"comment": fx.comment_view(next(comment for comment in fx.comments if comment["id"] == ident), account)}

    def get_search(self, query, account):
        fx, words, kind = self.server, query.get("q", "").lower(), query.get("type_", "All")
        found = {"type_": kind, "posts": [], "comments": [], "communities": [], "users": []}
        if kind in ("All", "Posts"):
            is_in_text = query.get("post_title_only") != "true"
            found["posts"] = self.page([fx.post_view(post, account) for post in fx.posts if words in post["name"].lower()
                                        or is_in_text and words in post.get("body", "").lower()], query)
        if kind == "Url":
            found["posts"] = self.page(fx.with_link(query.get("q"), account), query)
        if kind in ("All", "Comments"):
            found["comments"] = self.page([fx.comment_view(row, account) for row in fx.comments if words in row["content"].lower()], query)
        if kind in ("All", "Communities"):
            found["communities"] = self.page([fx.community_view(ident, account) for ident, row in fx.communities.items()
                                              if words in row["name"] or words in row["title"].lower()], query)
        if kind in ("All", "Users"):
            found["users"] = self.page([fx.person_view(who) for who in fx.people if words in who["name"]], query)
        return 200, found

    def notices(self, kind, account, unread_only=False):
        """The newest first. See CommentReplyQuery in crates/db_views_actor/src/comment_reply_view.rs."""
        fx, name = self.server, {"reply": "comment_reply", "mention": "person_mention"}[kind]
        rows = [(row, next(comment for comment in fx.comments if comment["id"] == row["comment_id"]))
                for row in fx.notices if row["kind"] == kind and row["recipient_id"] == account["id"] and not (unread_only and row["read"])]
        rows = [(row, comment) for row, comment in rows if comment["creator_id"] not in fx.blocked["person"]]
        rows.sort(key=lambda row: row[0]["published"], reverse=True)
        return [{**fx.comment_view(comment, account), "recipient": account,
                 name: {key: value for key, value in row.items() if key != "kind"}} for row, comment in rows]

    def messages(self, account, unread_only=False, peer=None):
        """The newest first, without those that were deleted and those of blocked people. See PrivateMessageQuery in
        crates/db_views/src/private_message_view.rs."""
        rows, me = [], account["id"]
        for row in self.server.messages:
            about = row["private_message"]
            sender, recipient = about["creator_id"], about["recipient_id"]
            is_listed = (recipient == me and not about["read"] and peer in (None, sender) if unread_only else
                         me in (sender, recipient) and peer in (None, sender, recipient))
            if is_listed and not about["deleted"] and not (recipient == me and sender in self.server.blocked["person"]):
                rows.append(row)
        return sorted(rows, key=lambda row: (row["private_message"]["published"], row["private_message"]["id"]), reverse=True)

    def get_user_replies(self, query, account):
        if not account:
            return 401, {"error": "not_logged_in"}
        return 200, {"replies": self.page(self.notices("reply", account, query.get("unread_only") == "true"), query)}

    def get_user_mention(self, query, account):
        if not account:
            return 401, {"error": "not_logged_in"}
        return 200, {"mentions": self.page(self.notices("mention", account, query.get("unread_only") == "true"), query)}

    def get_private_message_list(self, query, account):
        if not account:
            return 401, {"error": "not_logged_in"}
        if int(query.get("limit", 10)) > 50:
            return 400, {"error": "couldnt_get_private_messages"}
        peer = int(query["creator_id"]) if "creator_id" in query else None
        return 200, {"private_messages": self.page(self.messages(account, query.get("unread_only") == "true", peer), query)}

    def get_account_list_media(self, query, account):
        self.server.uploads_gate.wait(25)
        rows = sorted(((file["published"], name) for name, file in self.server.files.items() if account and file["account"] == account["name"]),
                      reverse=True)
        return 200, {"images": [{"local_image": {"local_user_id": account["id"], "pictrs_alias": name, "pictrs_delete_token": f"delete-{name}",
                                                 "published": published}, "person": account} for published, name in self.page(rows, query)]}

    def get_user_unread_count(self, query, account):
        if not account:
            return 401, {"error": "not_logged_in"}
        return 200, {"replies": len(self.notices("reply", account, True)), "mentions": len(self.notices("mention", account, True)),
                     "private_messages": len(self.messages(account, True))}

    def mark_notice(self, kind, ident, account, is_read):
        row = next(row for row in self.server.notices if row["kind"] == kind and row["id"] == ident)
        if row["recipient_id"] != account["id"]:
            return 400, {"error": "couldnt_update_comment"}
        row["read"] = is_read
        name = {"reply": "comment_reply", "mention": "person_mention"}[kind]
        return 200, {f"{name}_view": next((view for view in self.notices(kind, account) if view[name]["id"] == ident), None)}

    def post_comment_mark_as_read(self, data, account):
        return self.mark_notice("reply", data["comment_reply_id"], account, data["read"])

    def post_user_mention_mark_as_read(self, data, account):
        return self.mark_notice("mention", data["person_mention_id"], account, data["read"])

    def post_user_mark_all_as_read(self, data, account):
        for row in self.server.notices + [row["private_message"] for row in self.server.messages]:
            if row["recipient_id"] == account["id"]:
                row["read"] = True
        return 200, {"replies": []}

    def change_message(self, ident, account, by, **values):
        """Changes a private message. Lemmy lets only its author ("creator") or its "recipient" do so, depending on the change."""
        row = next(row for row in self.server.messages if row["private_message"]["id"] == ident)
        if row[by] is not account:
            return 400, {"error": "edit_private_message_not_allowed" if by == "creator" else "couldnt_update_private_message"}
        row["private_message"].update(values)
        return 200, {"private_message_view": row}

    def post_private_message(self, data, account):
        """Creates a private message, or changes one."""
        fx = self.server
        if self.command == "PUT":
            return self.change_message(data["private_message_id"], account, "creator", content=data["content"], updated=now())
        return 200, {"private_message_view": fx.write(account, next(who for who in fx.people if who["id"] == data["recipient_id"]), data["content"])}

    def post_private_message_delete(self, data, account):
        return self.change_message(data["private_message_id"], account, "creator", deleted=data["deleted"])

    def post_private_message_mark_as_read(self, data, account):
        return self.change_message(data["private_message_id"], account, "recipient", read=data["read"])

    def post_private_message_report(self, data, account):
        status, body = self.change_message(data["private_message_id"], account, "recipient")
        if status != 200:
            return 400, {"error": "couldnt_create_report"}
        return 200, {"private_message_report_view": {"private_message_report": {"id": 1, **data}, **body["private_message_view"]}}

    def mark(self, marks, account, idents, value):
        """Keeps what the account did with these posts, or forgets it. Voting and saving mark a post as read, too."""
        fx = self.server
        for ident in idents:
            marks.pop((account["id"], ident), None)
            if value:
                marks[account["id"], ident] = value
            if marks is fx.votes or marks is fx.saved:
                fx.read[account["id"], ident] = True
        return 200, {"post_view": fx.post_view(next(post for post in fx.posts if post["id"] == idents[0]), account)}

    def post_post_like(self, data, account):
        return self.mark(self.server.votes, account, [data["post_id"]], data["score"])

    def post_post_save(self, data, account):
        return self.mark(self.server.saved, account, [data["post_id"]], data["save"])

    def mark_comment(self, marks, account, ident, value):
        fx = self.server
        marks.pop((account["id"], ident), None)
        if value:
            marks[account["id"], ident] = value
        return 200, {"comment_view": fx.comment_view(next(row for row in fx.comments if row["id"] == ident), account), "recipient_ids": []}

    def post_comment_like(self, data, account):
        return self.mark_comment(self.server.comment_votes, account, data["comment_id"], data["score"])

    def post_comment_save(self, data, account):
        return self.mark_comment(self.server.saved_comments, account, data["comment_id"], data["save"])

    def post_post_mark_as_read(self, data, account):
        self.mark(self.server.read, account, data["post_ids"], data["read"])
        return 200, {"success": True}

    def post_post_hide(self, data, account):
        self.mark(self.server.hidden, account, data["post_ids"], data["hide"])
        return 200, {"success": True}

    def change_own_post(self, data, account, **values):
        fx = self.server
        post = next(post for post in fx.posts if post["id"] == data["post_id"])
        if post["creator"] is not account:
            return 400, {"error": "no_post_edit_allowed"}
        post.update(values)
        return 200, {"post_view": fx.post_view(post, account)}

    def is_language_allowed(self, data, community_id):
        """Lemmy only looks at a language that the app names, also when that is the one that something has already."""
        allowed = self.server.languages.get(community_id)
        return not allowed or data.get("language_id") in (None, *allowed)

    def post_post(self, data, account):
        """Creates a post, or changes one: what the app leaves out stays as it is, and what it sends empty goes."""
        fx = self.server
        community_id = data["community_id"] if self.command == "POST" else next(
            post["community_id"] for post in fx.posts if post["id"] == data["post_id"])
        if not self.is_language_allowed(data, community_id):
            return 400, {"error": "language_not_allowed"}
        names = {"name": "name", "url": "url", "body": "body", "alt_text": "alt_text", "nsfw": "nsfw", "language_id": "language_id",
                 "custom_thumbnail": "thumbnail_url"}
        values = {names[name]: None if value == "" else value for name, value in data.items() if name in names}
        if "url" in values:
            values["url_content_type"] = "image/png" if "/pictrs/image/" in (values["url"] or "") else None
        if self.command == "PUT":
            return self.change_own_post(data, account, updated=now(), **values)
        post = fx.post(max(post["id"] for post in fx.posts) + 1, values.pop("name"), account, data["community_id"], published=now(), **values)
        fx.posts.insert(0, post)
        fx.votes[account["id"], post["id"]], fx.read[account["id"], post["id"]] = 1, True
        return 200, {"post_view": fx.post_view(post, account)}

    def post_comment(self, data, account):
        """Creates a comment, or changes one."""
        fx = self.server
        if self.command == "PUT":
            comment = next(row for row in fx.comments if row["id"] == data["comment_id"])
            if comment["creator"] is not account:
                return 400, {"error": "no_comment_edit_allowed"}
            comment.update(content=data["content"], updated=now(), language_id=data.get("language_id", comment["language_id"]))
        else:
            post = next(post for post in fx.posts if post["id"] == data["post_id"])
            if post["locked"] and post["community_id"] not in fx.moderated.get(account["id"], []):
                return 400, {"error": "locked"}
            if not self.is_language_allowed(data, post["community_id"]):
                return 400, {"error": "language_not_allowed"}
            comment = fx.comment(max(row["id"] for row in fx.comments) + 1, data["content"], account, data["post_id"])
            comment.update(published=now(), language_id=data.get("language_id", 0))
            if parent := next((row for row in fx.comments if row["id"] == data.get("parent_id")), None):
                comment["path"] = f"{parent['path']}.{comment['id']}"
                for row in fx.notices:
                    # Whoever answers a comment has read it.
                    if row["comment_id"] == parent["id"] and row["recipient_id"] == account["id"]:
                        row["read"] = True
            fx.comments.append(comment)
        return 200, {"comment_view": fx.comment_view(comment, account), "recipient_ids": []}

    def post_post_delete(self, data, account):
        return self.change_own_post(data, account, deleted=data["deleted"])

    def post_post_report(self, data, account):
        return 200, {"post_report_view": {"post_report": {"id": 1, "post_id": data["post_id"], "reason": data["reason"]}}}

    def change(self, rows, ident, wanted):
        if wanted and ident not in rows:
            rows.append(ident)
        elif not wanted and ident in rows:
            rows.remove(ident)

    def post_community_follow(self, data, account):
        fx, ident = self.server, data["community_id"]
        self.change(fx.followed[account["id"]], ident, data["follow"])
        return 200, {"community_view": fx.community_view(ident, account), "discussion_languages": []}

    def post_community_block(self, data, account):
        fx, ident = self.server, data["community_id"]
        self.change(fx.blocked["community"], ident, data["block"])
        return 200, {"community_view": fx.community_view(ident, account), "blocked": data["block"]}

    def post_user_block(self, data, account):
        fx, ident = self.server, data["person_id"]
        self.change(fx.blocked["person"], ident, data["block"])
        return 200, {"person_view": fx.person_view(next(who for who in fx.people if who["id"] == ident)), "blocked": data["block"]}

    def post_site_block(self, data, account):
        self.change(self.server.blocked["instance"], data["instance_id"], data["block"])
        return 200, {"blocked": data["block"]}

    def post_comment_delete(self, data, account):
        fx = self.server
        comment = next(row for row in fx.comments if row["id"] == data["comment_id"])
        if comment["creator"] is not account:
            return 400, {"error": "no_comment_edit_allowed"}
        comment["deleted"] = data["deleted"]
        return 200, {"comment_view": fx.comment_view(comment, account), "recipient_ids": []}
