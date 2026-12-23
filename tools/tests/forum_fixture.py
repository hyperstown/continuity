"""A small Lemmy 0.19 instance in memory: communities, people, posts and comments, whose subscriptions and blocks last.

It keeps every request, so that a check can tell what the app asked for, and for whom.
"""

import json
import time
from urllib.parse import parse_qsl, urlsplit

from inbox_fixture import Handler, InboxFixture, person

OTHER = "https://other.test"
PUBLISHED = "2026-01-01T10:00:00Z"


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
        self.blocked = {"person": [7], "community": [], "instance": [5]}
        self.instances = {5: "loud.test", 11: "other.test"}
        self.posts = [self.post(21, "Tea in the garden", self.fan, 2), self.post(23, "Sensitive tea", self.fan, 2, nsfw=True)]
        self.comments = [self.comment(100 + n, f"Tea comment {n}", self.owner if n == 1 else self.fan, 21) for n in range(1, 61)]
        # What this instance finds under the addresses of others, and the original address of a post of which another has a copy.
        self.elsewhere = {f"{OTHER}/post/77": ("post", 21), f"{OTHER}/comment/88": ("comment", 105), "https://third.test/post/5": ("post", 21)}
        self.copies = {"900": "https://third.test/post/5"}
        self.asked = []

    @staticmethod
    def community(ident, name, title, origin, **values):
        return {"id": ident, "name": name, "title": title, "actor_id": f"{origin}/c/{name}", "description": f"About {name}",
                "nsfw": False, "posting_restricted_to_mods": False, "removed": False, "deleted": False, "hidden": False,
                "local": origin != OTHER, "instance_id": 11 if origin == OTHER else 1, "published": PUBLISHED, "visibility": "Public", **values}

    def post(self, ident, title, creator, community_id, **values):
        return {"id": ident, "name": title, "community_id": community_id, "creator_id": creator["id"], "nsfw": False,
                "ap_id": f"{self.origin}/post/{ident}", "published": PUBLISHED, "locked": False, "deleted": False, "removed": False,
                "featured_community": False, "featured_local": False, "local": True, "language_id": 0, "creator": creator, **values}

    def comment(self, ident, content, creator, post_id):
        return {"id": ident, "content": content, "post_id": post_id, "creator_id": creator["id"], "path": f"0.{ident}",
                "published": PUBLISHED, "ap_id": f"{self.origin}/comment/{ident}", "deleted": False, "removed": False,
                "distinguished": False, "local": True, "language_id": 0, "creator": creator}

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

    def community_view(self, ident, account):
        return {"community": self.communities[ident], "blocked": ident in self.blocked["community"],
                "counts": {"subscribers": 1200 + ident, "users_active_month": 12, "posts": 3, "comments": 4},
                "subscribed": "Subscribed" if account and ident in self.followed[account["id"]] else "NotSubscribed"}

    def person_view(self, who):
        return {"person": {"banned": False, "published": PUBLISHED, "local": who["actor_id"].startswith(self.origin), "deleted": False,
                           "bot_account": False, "instance_id": 1, **who},
                "is_admin": False, "counts": {"person_id": who["id"], "post_count": 2, "comment_count": 61}}

    def post_view(self, post):
        creator = post["creator"]
        return {"post": {key: value for key, value in post.items() if key != "creator"}, "creator": creator,
                "community": self.communities[post["community_id"]], "creator_is_moderator": False, "creator_is_admin": False,
                "saved": False, "read": False, "hidden": False, "subscribed": "Subscribed", "creator_blocked": False, "unread_comments": 0,
                "counts": {"upvotes": 3, "downvotes": 1, "score": 2, "comments": len(self.comments), "child_count": 0}}

    def comment_view(self, comment):
        post = next(post for post in self.posts if post["id"] == comment["post_id"])
        view = self.post_view(post)
        view["comment"] = {key: value for key, value in comment.items() if key != "creator"}
        view["creator"] = comment["creator"]
        view["counts"] = {"upvotes": 3, "downvotes": 1, "score": 2, "child_count": 0}
        return view


class ForumHandler(Handler):
    def do_GET(self):
        fx, uri = self.server, urlsplit(self.path)
        query, account = dict(parse_qsl(uri.query)), self.account()
        fx.asked.append({"method": "GET", "path": uri.path, "parameters": query, "account": account and account["name"]})
        answer = getattr(self, "get_" + uri.path.removeprefix("/api/v3/").replace("/", "_"), None)
        if answer is None:
            return super().do_GET()
        status, body = answer(query, account)
        self.send_json(status, body)

    def do_POST(self):
        fx = self.server
        body = self.rfile.read(int(self.headers["Content-Length"]))
        data, account, path = json.loads(body), self.account(), urlsplit(self.path).path
        fx.asked.append({"method": "POST", "path": path, "parameters": data, "account": account and account["name"]})
        answer = getattr(self, "post_" + path.removeprefix("/api/v3/").replace("/", "_"), None)
        if answer is None:
            self.rfile = __import__("io").BytesIO(body)
            return super().do_POST()
        status, body = answer(data, account) if account else (401, {"error": "not_logged_in"})
        self.send_json(status, body)

    def page(self, rows, query):
        """One page of a list, as large as the app asks for."""
        size, first = int(query.get("limit", 10)), int(query.get("page", 1)) - 1
        return rows[first * size:(first + 1) * size]

    def get_site(self, query, account):
        fx = self.server
        account = account or fx.accounts.get(query.get("auth"))
        site = {"version": "0.19.21", "admins": [fx.person_view(fx.second)], "all_languages": [{"id": 0, "code": "und", "name": "Undetermined"}],
                "site_view": {"site": {"id": 1, "name": "Forum fixture", "sidebar": "About this instance"},
                              "local_site": {"enable_nsfw": True, "enable_downvotes": True, "community_creation_admin_only": False},
                              "counts": {"users": 4, "posts": 2, "comments": 60, "communities": 4, "users_active_month": 2}}}
        if account:
            instances = [{"instance": {"id": ident, "domain": fx.instances[ident]}} for ident in fx.blocked["instance"]]
            site["my_user"] = {
                "local_user_view": {"person": account, "local_user": {"id": account["id"], "admin": False}, "counts": {"post_count": 1, "comment_count": 1}},
                "follows": [{"community": fx.communities[ident], "follower": account} for ident in fx.followed[account["id"]]],
                "moderates": [], "discussion_languages": [], "instance_blocks": instances,
                "person_blocks": [{"person": account, "target": who} for who in fx.people if who["id"] in fx.blocked["person"]],
                "community_blocks": [{"person": account, "community": fx.communities[ident]} for ident in fx.blocked["community"]]}
        return 200, site

    def get_community(self, query, account):
        fx, name = self.server, query.get("name", "")
        for ident, community in fx.communities.items():
            full = f"{community['name']}@{urlsplit(community['actor_id']).netloc}"
            if query.get("id") == str(ident) or name == full or (name == community["name"] and community["local"]):
                return 200, {"community_view": fx.community_view(ident, account), "discussion_languages": [],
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
                own = [fx.comment_view(comment) for comment in fx.comments if comment["creator"] is who]
                return 200, {"person_view": view, "moderates": [], "comments": self.page(own, query),
                             "posts": self.page([fx.post_view(post) for post in fx.posts if post["creator"] is who], query)}
        return 404, {"error": "couldnt_find_person"}

    def get_post_list(self, query, account):
        fx = self.server
        posts = [fx.post_view(post) for post in fx.posts if not post["nsfw"] or query.get("show_nsfw") == "true"]
        return 200, {"posts": self.page(posts, query)}

    def get_post(self, query, account):
        fx, ident = self.server, query.get("id")
        if ident in fx.copies:
            return 200, {"post_view": fx.post_view({**fx.posts[0], "id": int(ident), "ap_id": fx.copies[ident]}), "moderators": [], "cross_posts": []}
        found = [post for post in fx.posts if str(post["id"]) == ident]
        if not found:
            return 404, {"error": "couldnt_find_post"}
        return 200, {"post_view": fx.post_view(found[0]), "moderators": [], "cross_posts": []}

    def get_comment(self, query, account):
        fx = self.server
        found = [comment for comment in fx.comments if str(comment["id"]) == query.get("id")]
        return (200, {"comment_view": fx.comment_view(found[0]), "recipient_ids": []}) if found else (404, {"error": "couldnt_find_comment"})

    def get_comment_list(self, query, account):
        fx, parent = self.server, query.get("parent_id")
        rows = [comment for comment in fx.comments if parent is None or parent in comment["path"].split(".")]
        return 200, {"comments": self.page([fx.comment_view(comment) for comment in rows], query)}

    def get_resolve_object(self, query, account):
        fx, address = self.server, query.get("q", "")
        if "slow" in address:
            time.sleep(6)
        if address not in fx.elsewhere:
            return 400, {"error": "couldnt_find_object"}
        kind, ident = fx.elsewhere[address]
        if kind == "post":
            return 200, {"post": fx.post_view(next(post for post in fx.posts if post["id"] == ident))}
        return 200, {"comment": fx.comment_view(next(comment for comment in fx.comments if comment["id"] == ident))}

    def get_search(self, query, account):
        fx, words, kind = self.server, query.get("q", "").lower(), query.get("type_", "All")
        found = {"type_": kind, "posts": [], "comments": [], "communities": [], "users": []}
        if kind in ("All", "Posts"):
            found["posts"] = self.page([fx.post_view(post) for post in fx.posts if words in post["name"].lower()], query)
        if kind in ("All", "Comments"):
            found["comments"] = self.page([fx.comment_view(row) for row in fx.comments if words in row["content"].lower()], query)
        if kind in ("All", "Communities"):
            found["communities"] = self.page([fx.community_view(ident, account) for ident, row in fx.communities.items()
                                              if words in row["name"] or words in row["title"].lower()], query)
        if kind in ("All", "Users"):
            found["users"] = self.page([fx.person_view(who) for who in fx.people if words in who["name"]], query)
        return 200, found

    def get_user_unread_count(self, query, account):
        return (200, {"replies": 0, "mentions": 0, "private_messages": 0}) if account else (401, {"error": "not_logged_in"})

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
        return 200, {"comment_view": fx.comment_view(comment), "recipient_ids": []}
