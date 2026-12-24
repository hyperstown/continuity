#!/usr/bin/env python3
"""Check account selection for local and federated comment targets on a disposable emulator."""

import json
import time
from urllib.parse import parse_qs, urlsplit

from android_ui import check_parser, serve_fixture, tested_app
from inbox_fixture import Handler, InboxFixture

SOURCE_PORT, DESTINATION_PORT = 19132, 19133
POST, PARENT = 22, 741
REMOTE_POST, REMOTE_PARENT = 182, 881
SENT = 921


class ComposerHandler(Handler):
    def do_GET(self):
        uri = urlsplit(self.path)
        if uri.path != "/api/v3/resolve_object":
            return super().do_GET()
        query = parse_qs(uri.query)
        kind = self.server.kind
        if self.server.guest_port == SOURCE_PORT and query.get("q", [""])[0].endswith(f"/comment/{SENT}"):
            # The app looks up what another account wrote, to show it in the discussion at once.
            self.server.events.append(("lookup", self.account()["name"]))
            return self.send_json(200, {"comment": self.comment(POST, PARENT if kind == "comment" else None, self.server.sent)})
        canonical = f"http://127.0.0.1:{SOURCE_PORT}/{kind}/{PARENT if kind == 'comment' else POST}"
        if self.account() != self.server.second or self.server.guest_port != DESTINATION_PORT or query != {"q": [canonical]}:
            return self.send_json(400, {})
        self.server.events.append(("resolve", kind))
        if self.server.fail_resolution:
            return self.send_json(404, {})
        row = {"id": REMOTE_POST, "ap_id": canonical} if kind == "post" else {
            "id": REMOTE_PARENT, "post_id": REMOTE_POST, "ap_id": canonical,
        }
        self.send_json(200, {kind: {kind: row}})

    def comment(self, post_id, parent_id, content):
        view = self.server.vote_view("comment", "Downvoted")
        view["post"]["id"] = post_id
        view["creator"] = self.server.second
        view["comment"].update(id=SENT, post_id=post_id, content=content, path=f"0.{parent_id}.{SENT}" if parent_id else f"0.{SENT}",
                               ap_id=f"{self.server.origin}/comment/{SENT}")
        return view

    def do_POST(self):
        if self.path != "/api/v3/comment":
            return super().do_POST()
        form = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        remote = self.server.guest_port == DESTINATION_PORT
        post_id = REMOTE_POST if remote else POST
        parent_id = (REMOTE_PARENT if remote else PARENT) if self.server.kind == "comment" else None
        self.server.events.append(("comment", self.account()["name"] if self.account() else None,
                                   form.get("post_id"), form.get("parent_id"), form.get("content")))
        if (self.account() != self.server.second or form.get("post_id") != post_id
                or form.get("parent_id") != parent_id or form.get("auth") != "fixture-two"):
            return self.send_json(422, {})
        self.send_json(200, {"comment_view": self.comment(post_id, parent_id, form["content"])})


def select_author(phone, port):
    phone.element("author", tap=True)
    name = f"second@127.0.0.1:{port}"
    phone.element(name, tap=True, resource_id=phone.app + ":id/username_text_view_item_account")
    phone.element(name, resource_id=phone.app + ":id/author_name")


def send(phone, source, destination, kind, remote, retry=False):
    for fixture in (source, destination):
        fixture.kind = kind
        fixture.events.clear()
    target = destination if remote else source
    target.fail_resolution = retry
    ident = PARENT if kind == "comment" else POST
    body = "AccountReply" if kind == "comment" else "AccountComment"
    source.sent = body
    extras = ["--ei", "post", str(POST), "--es", "permalink", f"{source.origin}/{kind}/{ident}"]
    if kind == "comment":
        extras += ["--ei", "comment", str(PARENT)]
    from_thread = kind == "post" and remote
    if from_thread:
        phone.start("ViewPostDetailActivity", "--ei", "EPI", str(POST))
        phone.element("Downvoted fixture post")
        try:
            phone.element("Add a comment", tap=True, timeout=5)
        except AssertionError:
            phone.element("More options", tap=True)
            phone.element("Add a comment", tap=True)
    else:
        phone.start("ComposeCommentActivity", *extras)
    phone.element(f"tester@127.0.0.1:{SOURCE_PORT}", resource_id=phone.app + ":id/author_name")
    select_author(phone, target.guest_port)
    phone.enter("text", body)
    phone.element("action_send", tap=True)
    if retry:
        deadline = time.monotonic() + 15
        while ("resolve", kind) not in target.events and time.monotonic() < deadline:
            time.sleep(0.1)
        phone.element(body, resource_id=phone.app + ":id/text")
        if [e for e in target.events if e[0] in ("comment", "resolve")] != [("resolve", kind)]:
            raise AssertionError(f"Unexpected requests after resolution failed: {target.events}")
        target.fail_resolution = False
        phone.element("action_send", tap=True)
    phone.await_activity("ComposeCommentActivity", active=False)
    post_id = REMOTE_POST if remote else POST
    parent_id = (REMOTE_PARENT if remote else PARENT) if kind == "comment" else None
    expected = [("resolve", kind)] * ((2 if retry else 1) if remote else 0)
    expected += [("comment", "second", post_id, parent_id, body)]
    if [e for e in target.events if e[0] in ("comment", "resolve")] != expected:
        raise AssertionError(f"Unexpected composer requests: {target.events}")
    if remote and any(e[0] in ("comment", "resolve") for e in source.events):
        raise AssertionError("The source instance received a federated compose request")
    if from_thread:
        phone.await_activity("ViewPostDetailActivity")
        phone.element(body)
        if ("lookup", "tester") not in source.events:
            raise AssertionError(f"The discussion did not get the comment from its own instance: {source.events}")
    print(f"{kind} passed on {'another' if remote else 'the same'} instance", flush=True)


def main():
    args = check_parser(__doc__).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, InboxFixture(SOURCE_PORT, ComposerHandler), SOURCE_PORT) as source, \
             serve_fixture(phone, InboxFixture(DESTINATION_PORT, ComposerHandler), DESTINATION_PORT) as dest:
            source.guest_port, dest.guest_port = SOURCE_PORT, DESTINATION_PORT
            phone.sign_in("second", dest.origin)
            phone.sign_in("second", source.origin)
            phone.sign_in("tester", source.origin)
            phone.start("MainActivity")
            phone.element("toolbar")
            send(phone, source, dest, "post", False)
            send(phone, source, dest, "comment", True, retry=True)
            send(phone, source, dest, "post", True)


if __name__ == "__main__":
    main()
