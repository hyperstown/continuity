#!/usr/bin/env python3
"""Check the inbox: its lists, what counts as read, conversations, writing, changing, reporting and blocking, an account other
than the current one, and the notifications. The steps build on one another."""

import re
import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19126
BOB = "bob@remote.test"


def fill(fixture):
    owner, second, bob, fan = fixture.owner, fixture.second, fixture.peer, fixture.fan
    fixture.blocked["person"] = []
    fixture.posts.append(fixture.post(24, "My own post", owner, 2))
    fixture.discuss(24, ("201", "About your post", fan), ("202", "First words", owner), ("202.203", "An answer for you", second),
                    ("204", f"Look at this, @tester@{fixture.host}", fan))
    fixture.notify("reply", 71, owner, 203, hours=1)
    fixture.notify("mention", 72, owner, 204, hours=3)
    fixture.notify("reply", 73, owner, 201, hours=4)
    fixture.messages.clear()
    for n in range(60, 0, -1):
        sender, recipient = (bob, owner) if n % 2 else (owner, bob)
        fixture.write(sender, recipient, f"Message {n}", days=1, minutes=n)["private_message"]["read"] = True
    fixture.write(fan, owner, "Tea at **five**?", hours=5)
    fixture.write(bob, owner, "Are you coming?", hours=2)
    fixture.write(bob, second, "Only for the second account", hours=1)


def back(phone):
    phone.adb("shell", "input", "keyevent", "4")


def open_inbox(phone, kind=None):
    phone.restart("InboxActivity", *(("--es", "kind", kind) if kind else ()))


def await_unread(phone, text, wanted=True):
    """Waits until the comment or message with this text counts as unread, or as read."""
    deadline = time.monotonic() + 20
    while True:
        # The reason is the first line of an entry. Only a screen reader is told in words whether it is unread.
        reasons = [phone.above(text, name) for name in ("comment_reason", "message_reason")]
        reason = max((node for node in reasons if node is not None), key=lambda node: bounds(node)[1], default=None)
        if reason is not None and reason.get("content-desc", "").startswith("Unread: ") == wanted:
            return
        if time.monotonic() > deadline:
            raise AssertionError(f"{text!r} should be {'unread' if wanted else 'read'}: {reason is not None and reason.attrib}")
        time.sleep(0.5)


def count_in_drawer(phone):
    """What the drawer of the main page calls the inbox."""
    phone.restart("MainActivity")
    phone.element("post_title")
    # The number may still be on its way.
    time.sleep(4)
    phone.element("Open navigation drawer", tap=True)
    phone.await_text("Inbox")
    return next(text for text in phone.texts() if text.startswith("Inbox"))


def check_lists(phone, fixture):
    news = ["An answer for you", "Are you coming?", f"Look at this, @tester@{fixture.host}", "About your post", "Tea at five?"]
    found = count_in_drawer(phone)
    assert found == "Inbox (5)", f"There are five unread things, but the drawer has {found!r}"
    phone.element("Inbox (5)", tap=True)
    phone.await_activity("InboxActivity")
    phone.await_text(news[0])
    reasons = phone.read_list(lambda text: text in news, screens=4)
    assert reasons == news, f"All of them, the newest first, should be {news}, not {reasons}"
    for kind, reason in (("REPLY", "Replied to your comment"), ("MENTION", "Mentioned you"), ("MESSAGE", BOB)):
        open_inbox(phone, kind)
        phone.await_text(reason)
        shown = [text for text in news if text in phone.texts()]
        wanted = {"REPLY": [news[0], news[3]], "MENTION": [news[2]], "MESSAGE": [news[1], news[4]]}[kind]
        assert shown == wanted, f"The list for {kind} has {shown}, not {wanted}"
    phone.element("All", tap=True)
    phone.await_text("Private message")
    phone.element("Replies", tap=True)
    phone.await_text("Replied to your post")
    print("The inbox has one list with everything, and one for each kind.", flush=True)


def check_reading(phone, fixture):
    open_inbox(phone)
    await_unread(phone, "An answer for you")
    fixture.asked.clear()
    phone.element("An answer for you", tap=True)
    phone.await_activity("ViewPostDetailActivity")
    phone.await_text("An answer for you")
    fixture.await_request("Opening an answer", "comment/mark_as_read", comment_reply_id=71, read=True)
    back(phone)
    phone.await_activity("InboxActivity")
    await_unread(phone, "An answer for you", False)

    fixture.refused["comment/mark_as_read"] = "fixture"
    phone.tap(phone.below("An answer for you", "comment_more"))
    phone.element("Mark as Unread", tap=True)
    fixture.await_request("Marking as unread", "comment/mark_as_read", comment_reply_id=71, read=False)
    await_unread(phone, "An answer for you", False)
    fixture.refused.clear()
    phone.tap(phone.below("An answer for you", "comment_more"))
    phone.element("Mark as Unread", tap=True)
    await_unread(phone, "An answer for you")
    phone.tap(phone.below("An answer for you", "comment_more"))
    phone.element("Mark as Read", tap=True)
    await_unread(phone, "An answer for you", False)

    fixture.asked.clear()
    phone.menu("Unread only")
    fixture.await_request("Only what is unread", "user/replies", unread_only="true")
    phone.await_text("An answer for you", gone=True)
    phone.await_text("Are you coming?")
    phone.menu("Read All Messages")
    fixture.await_request("Reading everything", "user/mark_all_as_read")
    phone.await_text("You have read everything.")
    phone.menu("Unread only")
    phone.await_text("An answer for you")
    await_unread(phone, "Are you coming?", False)
    fixture.asked.clear()
    phone.tap(phone.below("An answer for you", "comment_more"))
    phone.element("Mark as Unread", tap=True)
    fixture.await_request("Marking as unread", "comment/mark_as_read", comment_reply_id=71, read=False)
    with phone.preferences(enable_swipe_action=True, comment_swipe_right_action="2"):
        open_inbox(phone)
        await_unread(phone, "An answer for you")
        _, top, _, bottom = bounds(next(node for node in phone.nodes() if node.get("text") == "An answer for you"))
        y = (top + bottom) / 2 / bounds(phone.nodes()[0])[3]
        phone.swipe((0.1, y), (0.9, y), 600)
        fixture.await_request("Swiping", "comment/mark_as_read", comment_reply_id=71, read=True)
        await_unread(phone, "An answer for you", False)
    found = count_in_drawer(phone)
    assert found == "Inbox", f"Everything is read, but the drawer has {found!r}"
    print("What the user opens or marks is read, and the number of unread things follows.", flush=True)


def open_conversation(phone):
    open_inbox(phone, "MESSAGE")
    phone.element(BOB, tap=True)
    phone.await_activity("ConversationActivity")


def check_conversation(phone, fixture):
    question = fixture.write(fixture.peer, fixture.owner, "Are you there?")["private_message"]
    open_inbox(phone, "MESSAGE")
    phone.await_text("Are you there?")
    person = next(node for node in phone.nodes() if node.get("text") == BOB)
    assert person.get("content-desc") == "Unread: " + BOB, f"The conversation has something unread: {person.attrib}"
    fixture.asked.clear()
    phone.element(BOB, tap=True)
    phone.await_activity("ConversationActivity")
    phone.await_text("Are you there?")
    fixture.await_request("Showing a message", "private_message/mark_as_read", private_message_id=question["id"], read=True)

    found = []
    for _ in range(40):
        found += [text for text in reversed(phone.texts()) if re.fullmatch(r"Message \d+", text) and text not in found]
        if "Message 60" in found:
            break
        phone.swipe((0.5, 0.3), (0.5, 0.7), 300)
    assert found == [f"Message {n}" for n in range(1, 61)], f"Not all of the older messages are there, in order: {found}"
    pages = [request["parameters"]["page"] for request in fixture.asked_for("private_message/list", creator_id="7", limit="25")]
    assert pages == ["1", "2", "3"], f"The pages of a conversation should load once each, not {pages}"

    open_conversation(phone)
    phone.await_text("Are you there?")
    news = fixture.write(fixture.peer, fixture.owner, "One more thing")["private_message"]
    phone.await_text("One more thing", timeout=40)
    fixture.await_request("Reading what has just come", "private_message/mark_as_read", private_message_id=news["id"], read=True)
    back(phone)
    phone.await_activity("InboxActivity")
    phone.await_text("One more thing", timeout=40)
    print("A conversation loads what is older, and shows what is new.", flush=True)


def field(phone):
    return phone.element(f"{phone.app}:id/text").get("text")


def check_writing(phone, fixture):
    open_conversation(phone)
    phone.await_text("One more thing")
    fixture.refused["private_message"] = "person_is_blocked"
    phone.enter("text", "FixtureReply")
    fixture.asked.clear()
    with phone.patient_messages():
        phone.element("send", tap=True)
        fixture.await_request("Sending", "private_message", recipient_id=7, content="FixtureReply")
        phone.await_text("blocked")
    assert field(phone) == "FixtureReply", "A message that was not sent must not be lost"
    fixture.refused.clear()

    # What was not sent stays, and goes to the composer and back.
    back(phone)
    phone.await_activity("InboxActivity")
    phone.element(BOB, tap=True)
    phone.await_activity("ConversationActivity")
    phone.await_text("FixtureReply")
    phone.element("open_composer", tap=True)
    phone.await_activity("ComposeMessageActivity")
    phone.await_text("FixtureReply")
    phone.element("text", tap=True)
    phone.adb("shell", "input", "text", "A")
    back(phone)
    back(phone)
    phone.await_activity("ConversationActivity")
    phone.await_text("FixtureReplyA")
    phone.element("send", tap=True)
    phone.await_text("Message")
    assert field(phone) == "Message", f"The field should be empty after sending, not {field(phone)!r}"
    phone.await_text("FixtureReplyA")

    phone.element("FixtureReplyA", tap=True)
    phone.element("Edit", tap=True)
    phone.await_activity("ComposeMessageActivity")
    phone.await_text("Edit Message")
    phone.element("text", tap=True)
    phone.adb("shell", "input", "keyevent", "123")
    phone.adb("shell", "input", "text", "B")
    phone.element("action_send", tap=True)
    phone.await_activity("ConversationActivity")
    phone.await_text("FixtureReplyAB")
    phone.await_text("· edited")
    phone.element("FixtureReplyAB", tap=True)
    phone.element("Delete", tap=True)
    phone.await_text("Delete This Message")
    phone.element("android:id/button1", tap=True)
    fixture.await_request("Deleting", "private_message/delete", deleted=True)
    phone.await_text("deleted by creator")
    phone.element("deleted by creator", tap=True)
    phone.element("Restore", tap=True)
    phone.await_text("FixtureReplyAB")
    assert len([row for row in fixture.messages if row["private_message"]["content"].startswith("Fixture")]) == 1, "It was sent twice"
    print("Messages can be sent, changed, deleted and restored.", flush=True)


def chosen_colors(phone):
    """The colours that are chosen for the user's messages and for those of others."""
    return [node.get("content-desc") for node in phone.nodes() if node.get("checked") == "true" and node.get("class") == "android.widget.RadioButton"]


def await_colors(phone, *wanted):
    phone.await_text("Your messages")
    deadline = time.monotonic() + 10
    while (found := chosen_colors(phone)) != list(wanted):
        assert time.monotonic() < deadline, f"The colors should be {wanted}, not {found}"
        time.sleep(0.5)


def check_colors(phone, fixture):
    """The colours of messages can be chosen in a conversation and on the page about themes, and stay."""
    open_conversation(phone)
    phone.menu("Message colors")
    await_colors(phone, "Color of the theme", "Color of the theme")
    phone.element("Red", tap=True)
    await_colors(phone, "Red", "Color of the theme")
    phone.tap([node for node in phone.nodes() if node.get("content-desc") == "Teal"][1])
    await_colors(phone, "Red", "Teal")
    phone.open_setting("Theme", "Message colors")
    await_colors(phone, "Red", "Teal")
    for wanted in ("Color of the theme", "Teal"), ("Color of the theme", "Color of the theme"):
        # The first one is that of the user's messages.
        phone.tap([node for node in phone.nodes() if node.get("content-desc") == "Color of the theme"][wanted.count("Color of the theme") - 1])
        await_colors(phone, *wanted)
    print("The colors of messages can be chosen, and stay.", flush=True)


def check_reporting(phone, fixture):
    open_conversation(phone)
    phone.element("One more thing", tap=True)
    phone.element("Report Message", tap=True)
    phone.await_text("The administrators of your instance")
    phone.enter("reasonEditText", "FixtureReason")
    phone.element("android:id/button1", tap=True)
    fixture.await_request("Reporting", "private_message/report", reason="FixtureReason")
    phone.menu("Block User")
    phone.element("android:id/button1", tap=True)
    fixture.await_request("Blocking", "user/block", person_id=7, block=True)
    phone.await_activity("InboxActivity")
    # What the user has written to a blocked person stays in the instance's list.
    open_conversation(phone)
    phone.await_text("FixtureReplyAB")
    assert "One more thing" not in phone.texts(), "The conversation still has messages of the blocked person"
    open_inbox(phone)
    phone.await_text("Replied to your comment")
    shown = phone.read_list(lambda text: text in ("One more thing", "Are you coming?", "Tea at five?"), screens=4)
    assert shown == ["Tea at five?"], f"Only the messages of others than the blocked person should be there, not {shown}"
    fixture.blocked["person"].clear()
    print("A message can be reported, and its author blocked.", flush=True)


def check_accounts(phone, fixture):
    """A notification can be for another account than the current one."""
    phone.sign_in("second", fixture.origin)
    open_inbox(phone)
    phone.await_text("Only for the second account")
    fixture.site_seconds = 3
    fixture.asked.clear()
    # Like those of notifications, the intents have actions of their own. Android only shows the old screen again without them.
    phone.start("InboxActivity", "-a", "fixture.tester", "--es", "kind", "MESSAGE", "--es", "ENAN", f"tester@{fixture.host}")
    phone.await_text("Tea at five?")
    assert "Only for the second account" not in phone.texts(), "The list has messages of the other account"
    asking = {request["account"] for request in fixture.asked_for("private_message/list")}
    assert asking == {"tester"}, f"The list was loaded for {asking}"
    fixture.site_seconds = 0
    back(phone)
    # The list of the account before is gone.
    phone.await_activity("InboxActivity", active=False)

    phone.start("InboxActivity", "-a", "fixture.nobody", "--es", "ENAN", "nobody@home.test")
    phone.await_activity("InboxActivity", active=False)
    print("The app changes to the account that a notification is for.", flush=True)


def list_notifications(phone):
    """Tag and number of each notification that the app shows, and what Android tells about all of them."""
    found = phone.adb("shell", "dumpsys", "notification", "--noredact")
    return {(tag, int(ident)) for ident, tag in re.findall(rf"NotificationRecord\(\S+ pkg={re.escape(phone.app)} .*? id=(\d+) tag=(\S+)", found)}, found


def await_notifications(phone, what, wanted, timeout=60):
    """Android 6 only has the one for the whole account. That says how many things it stands for, and has a line for each."""
    details = []
    if phone.api_level < 24 and wanted:
        details = [f"({len(wanted) - 1} New Messages)", f"textLines=CharSequence[] ({len(wanted) - 1})"]
        wanted = {row for row in wanted if row[1] == 0}
    deadline = time.monotonic() + timeout
    while True:
        found, told = list_notifications(phone)
        if found == wanted and all(detail in told for detail in details):
            return
        if time.monotonic() > deadline:
            raise AssertionError(f"{what}: the notifications are {found}, not {wanted} {details}")
        time.sleep(1)


def look_for_news(phone):
    """The app plans to look for news once an hour, beginning at once. It does so again if that plan is gone. Stopping the app
    by force would also take back its notifications."""
    phone.end_process()
    phone.adb("shell", f"rm -f /data/data/{phone.app}/no_backup/androidx.work.workdb*")
    phone.start("MainActivity")
    phone.element("post_title")


def ask(fixture, text):
    """Writes to the account, and tells the tag and the number of the notification about that."""
    return f"tester@{fixture.host}:private_messages", fixture.write(fixture.fan, fixture.owner, text)["private_message"]["id"]


def start_with_news(phone, fixture):
    """As after the installation, with something new for the account that is signed in."""
    phone.go_online()
    phone.clear_data()
    for row in fixture.notices + [row["private_message"] for row in fixture.messages]:
        row["read"] = row["id"] not in (71, 72)
    question = ask(fixture, "Milk or ||lemon||?")
    phone.sign_in("tester", fixture.origin)
    look_for_news(phone)
    return question


def check_notifications(phone, fixture):
    question, account = start_with_news(phone, fixture), f"tester@{fixture.host}"
    everything = {(account, 0), (f"{account}:replies", 71), (f"{account}:mentions", 72), question}
    await_notifications(phone, "News", everything)

    # What such a notification opens when it is tapped.
    phone.start("ViewPostDetailActivity", "--ei", "EPI", "24", "--ei", "ESCI", "203", "--es", "ENAN", account,
                "--es", "notice_kind", "REPLY", "--ei", "notice_id", "71")
    phone.await_text("An answer for you")
    await_notifications(phone, "After reading an answer", everything - {(f"{account}:replies", 71)})
    assert next(row for row in fixture.notices if row["id"] == 71)["read"], "The answer still counts as unread"

    # The user reads a mention somewhere else, and gets another message.
    next(row for row in fixture.notices if row["id"] == 72)["read"] = True
    left = {(account, 0), question, ask(fixture, "Or honey?")}
    look_for_news(phone)
    await_notifications(phone, "After reading a mention elsewhere", left)
    # The conversation shows both messages, so that both are read at once.
    phone.start("InboxActivity", "--es", "kind", "MESSAGE")
    phone.element("Tea Fan@other.test", tap=True)
    phone.await_activity("ConversationActivity")
    await_notifications(phone, "After reading everything", set())
    print("There are notifications about what is new, until it is read.", flush=True)


def check_shade(phone, fixture):
    """Taps the notification itself. Android 6 shows one for the whole account."""
    start_with_news(phone, fixture)
    account = f"tester@{fixture.host}"
    phone.sign_in("second", fixture.origin)
    deadline = time.monotonic() + 60
    while (account, 0) not in (found := list_notifications(phone)[0]):
        assert time.monotonic() < deadline, f"There is no notification for {account}: {found}"
        time.sleep(1)
    phone.adb("shell", "input", "keyevent", "3")
    phone.show_notifications()
    fixture.site_seconds = 3
    fixture.asked.clear()
    phone.element(account, tap=True)
    phone.await_activity("InboxActivity")
    phone.await_text("An answer for you")
    assert {request["account"] for request in fixture.asked_for("user/replies")} == {"tester"}, "This is another account's inbox"
    print("The notification leads to the inbox of its account.", flush=True)


def main():
    parser = add_only(check_parser(__doc__))
    parser.add_argument("--system-notification", action="store_true", help="tap the notification in the shade instead, on Android 6")
    args = parser.parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        fill(fixture)
        with serve_fixture(phone, fixture, GUEST_PORT):
            if args.system_notification:
                run_steps(args, (phone, fixture), check_shade)
                return
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            run_steps(args, (phone, fixture), check_lists, check_reading, check_conversation, check_writing, check_colors,
                      check_reporting, check_accounts, check_notifications)


if __name__ == "__main__":
    main()
