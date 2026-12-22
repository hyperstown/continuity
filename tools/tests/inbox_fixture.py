"""Small, in-memory Lemmy 0.19 fixture for the Android release inbox test."""

import json
import struct
import time
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit


def png_image(width, height):
    """A PNG in one color."""
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
    rows = (b"\0" + b"\x31\x70\xab" * width) * height
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))


def person(origin, name, ident):
    return {"id": ident, "name": name, "actor_id": f"{origin}/u/{name}"}


def message(ident, sender, recipient, content, read=False):
    return {
        "creator": sender, "recipient": recipient,
        "private_message": {
            "id": ident, "creator_id": sender["id"], "recipient_id": recipient["id"],
            "content": content, "read": read, "deleted": False,
            "published": f"2026-01-{ident:02d}T12:00:00Z",
        },
    }


class InboxFixture(ThreadingHTTPServer):
    def __init__(self, guest_port, handler=None):
        super().__init__(("127.0.0.1", 0), handler or Handler)
        self.origin = f"http://127.0.0.1:{guest_port}"
        self.owner = person(self.origin, "tester", 1)
        self.second = person(self.origin, "second", 9)
        self.peer = person("https://remote.test", "bob", 7)
        self.accounts = {"fixture-one": self.owner, "fixture-two": self.second}
        self.messages = [
            message(2, self.owner, self.peer, "Outgoing fixture"),
            message(1, self.peer, self.owner, "Incoming fixture"),
            message(3, self.peer, self.second, "Second account only"),
        ]
        self.events = []
        self.delay_site = False
        self.hidden = set()

    def vote_view(self, kind, direction):
        score = 1 if direction == "Upvoted" else -1
        ident = 21 if score > 0 else 22
        post = {"id": ident, "name": f"{direction} fixture post", "community_id": 2, "creator_id": 8,
                "ap_id": f"{self.origin}/post/{ident}", "published": "2026-01-01T10:00:00Z",
                "nsfw": False, "locked": False, "deleted": False, "removed": False,
                "featured_community": False, "featured_local": False}
        view = {"post": post, "creator": person(self.origin, "robin", 8), "creator_is_moderator": False, "creator_is_admin": False,
                "saved": False, "read": True, "hidden": ident in self.hidden,
                "community": {"id": 2, "name": "sample", "title": "Sample", "actor_id": self.origin + "/c/sample"},
                "counts": {"upvotes": int(score > 0), "downvotes": int(score < 0), "score": score,
                           "comments": 1, "child_count": 0}, "my_vote": score}
        if kind == "comment":
            view["comment"] = {"id": ident, "post_id": ident, "creator_id": 8, "path": f"0.{ident}",
                               "content": f"{direction} fixture comment", "published": post["published"],
                               "ap_id": f"{self.origin}/comment/{ident}", "deleted": False, "removed": False}
        return view


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def send_json(self, status, data):
        body = json.dumps(data).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def send_png(self, width=64, height=64):
        data = png_image(width, height)
        self.send_response(200)
        self.send_header("Content-Type", "image/png")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def account(self):
        return self.server.accounts.get(self.headers.get("Authorization", "").removeprefix("Bearer "))

    def do_GET(self):
        uri = urlsplit(self.path)
        query = parse_qs(uri.query)
        account = self.account()
        if uri.path == "/api/v3/site":
            account = account or self.server.accounts.get(query.get("auth", [""])[0])
            if self.server.delay_site:
                time.sleep(3)
            data = {
                "version": "0.19.21", "admins": [],
                "site_view": {
                    "site": {"id": 1, "name": "Continuity fixture"},
                    "local_site": {"enable_nsfw": False, "enable_downvotes": True,
                                   "community_creation_admin_only": False},
                    "counts": {"users": 2, "posts": 0, "comments": 0, "communities": 0,
                               "users_active_month": 2},
                },
            }
            if account:
                data["my_user"] = {"local_user_view": {"person": account, "local_user": {"id": account["id"]}},
                                   "follows": [], "moderates": [], "person_blocks": [], "community_blocks": [],
                                   "instance_blocks": [], "discussion_languages": []}
            self.send_json(200, data)
        elif uri.path == "/api/v3/private_message/list":
            if not account:
                self.server.events.append(("unauthenticated_inbox", uri.path))
                return self.send_json(401, {})
            rows = [r for r in self.server.messages if account in (r["creator"], r["recipient"])]
            if query.get("unread_only") == ["true"]:
                rows = [r for r in rows if r["recipient"] == account and not r["private_message"]["read"]]
                self.server.events.append(("poll", account["name"]))
            else:
                self.server.events.append(("inbox", account["name"]))
            self.send_json(200, {"private_messages": rows if query.get("page", ["1"]) == ["1"] else []})
        elif uri.path == "/api/v3/post" and query.get("id") == ["22"]:
            view = self.server.vote_view("post", "Downvoted")
            self.send_json(200, {"post_view": view, "moderators": [], "cross_posts": []})
        elif uri.path == "/api/v3/user/unread_count":
            self.send_json(200, {"replies": 0, "mentions": 0, "private_messages": 0})
        elif uri.path in ("/api/v3/post/list", "/api/v3/comment/list"):
            kind = uri.path.split("/")[3]
            direction = {(True, False): "Upvoted", (False, True): "Downvoted"}.get(
                (query.get("liked_only") == ["true"], query.get("disliked_only") == ["true"]))
            rows = []
            if direction:
                if account != self.server.owner:
                    return self.send_json(403, {})
                self.server.events.append(("votes", kind, direction))
                if query.get("page", ["1"]) == ["1"]:
                    rows.append(self.server.vote_view(kind, direction))
            self.send_json(200, {kind + "s": rows})
        elif uri.path in ("/api/v3/user/replies",
                          "/api/v3/user/mention", "/api/v3/community/list"):
            self.send_json(200, {"posts": [], "comments": [], "replies": [], "mentions": [], "communities": []})
        else:
            self.send_json(404, {})

    def do_POST(self):
        data = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        fx = self.server
        if self.path == "/api/v3/user/login":
            for token, account in fx.accounts.items():
                if data == {"username_or_email": account["name"], "password": "fixture"}:
                    return self.send_json(200, {"jwt": token})
            return self.send_json(401, {"error": "incorrect_login"})
        if self.account() != fx.owner:
            return self.send_json(403, {})
        if self.path == "/api/v3/private_message/mark_as_read" and data == {"private_message_id": 1, "read": True}:
            row = next(r for r in fx.messages if r["private_message"]["id"] == 1)
            row["private_message"]["read"] = True
            fx.events.append(("read", 1))
            self.send_json(200, {"private_message_view": row})
        elif self.path == "/api/v3/private_message" and data == {"recipient_id": 7, "content": "FixtureReply"}:
            row = message(4, fx.owner, fx.peer, "FixtureReply")
            fx.messages.insert(0, row)
            fx.events.append(("reply", 7))
            self.send_json(200, {"private_message_view": row})
        elif self.path == "/api/v3/post/hide" and data.get("post_ids") == [22] and isinstance(data.get("hide"), bool):
            if data["hide"]:
                fx.hidden.add(22)
            else:
                fx.hidden.discard(22)
            fx.events.append(("hide", 22, data["hide"]))
            self.send_json(200, {"success": True})
        elif self.path == "/api/v3/private_message/report" and data == {"private_message_id": 1, "reason": "FixtureReason"}:
            fx.events.append(("report", 1))
            self.send_json(200, {"private_message_report_view": {"private_message_report": {"private_message_id": 1}}})
        elif self.path == "/api/v3/user/block" and data == {"person_id": 7, "block": True}:
            fx.events.append(("block", 7))
            self.send_json(200, {"blocked": True, "person_view": {"person": fx.peer}})
        else:
            self.send_json(422, {})
