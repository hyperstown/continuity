#!/usr/bin/env python3
"""Check account selection for local and federated comment targets on a disposable emulator."""

import argparse
import json
import time
from urllib.parse import parse_qs, urlsplit

from android_ui import APP, Emulator, serve_fixture
from inbox_fixture import Handler, InboxFixture

SOURCE_PORT, DESTINATION_PORT = 19132, 19133
POST, PARENT = 22, 741
REMOTE_POST, REMOTE_PARENT = 182, 881


class ComposerHandler(Handler):
    def do_GET(self):
        uri = urlsplit(self.path)
        if uri.path == "/api/v3/post" and parse_qs(uri.query).get("id") == [str(POST)]:
            account = self.account()
            self.server.events.append(("view", account["name"] if account else None))
        if uri.path != "/api/v3/resolve_object":
            return super().do_GET()
        query = parse_qs(uri.query)
        kind = self.server.kind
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
                or form.get("parent_id") != parent_id or "auth" in form):
            return self.send_json(422, {})
        view = self.server.vote_view("comment", "Downvoted")
        view["post"]["id"] = post_id
        path = f"0.{parent_id}.921" if parent_id else "0.921"
        view["comment"].update(id=921, post_id=post_id, content=form["content"], path=path)
        self.send_json(200, {"comment_view": view})


def select_author(phone, port):
    phone.element("comment_account_linear_layout", tap=True)
    name = f"second@127.0.0.1:{port}"
    phone.element(name, tap=True, resource_id=APP + ":id/username_text_view_item_account")
    phone.element(name, resource_id=APP + ":id/comment_account_name_text_view")


def send(phone, source, destination, kind, remote, retry=False):
    for fixture in (source, destination):
        fixture.kind = kind
        fixture.events.clear()
    target = destination if remote else source
    target.fail_resolution = retry
    ident = PARENT if kind == "comment" else POST
    extras = ["--ei", "EPIK", str(POST), "--es", "target_permalink", f"{source.origin}/{kind}/{ident}"]
    if kind == "comment":
        extras += ["--ez", "EIRK", "true", "--ei", "ECPIDK", str(PARENT)]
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
        phone.start("CommentActivity", *extras)
    phone.element(f"tester@127.0.0.1:{SOURCE_PORT}", resource_id=APP + ":id/comment_account_name_text_view")
    select_author(phone, target.guest_port)
    body = "AccountReply" if kind == "comment" else "AccountComment"
    phone.enter("comment_comment_edit_text", body)
    phone.element("action_send_comment_activity", tap=True)
    if retry:
        deadline = time.monotonic() + 15
        while ("resolve", kind) not in target.events and time.monotonic() < deadline:
            time.sleep(0.1)
        phone.element(body, resource_id=APP + ":id/comment_comment_edit_text")
        if [e for e in target.events if e[0] in ("comment", "resolve")] != [("resolve", kind)]:
            raise AssertionError(f"Unexpected requests after resolution failed: {target.events}")
        target.fail_resolution = False
        phone.element("action_send_comment_activity", tap=True)
    phone.await_activity("CommentActivity", active=False)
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
        deadline = time.monotonic() + 15
        while source.events.count(("view", "tester")) < 2 and time.monotonic() < deadline:
            time.sleep(0.1)
        if source.events.count(("view", "tester")) < 2:
            raise AssertionError(f"The original thread did not reload under the browsing account: {source.events}")
    print(f"{kind} passed on {'another' if remote else 'the same'} instance", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable rooted emulator with English locale")
    phone = Emulator(parser.parse_args().serial)
    phone.check_disposable()
    phone.adb("shell", "am", "force-stop", APP)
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
