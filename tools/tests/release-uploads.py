#!/usr/bin/env python3
"""Check the page with what the user has uploaded: the months, further pages, the viewer, selecting, copying addresses and deleting. The
steps build on one another."""

import time

from android_ui import add_only, bounds, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19164
DRAWER = "Open navigation drawer"
COUNT = 70  # More than a page has


def fill(fixture):
    """The newest file is the first one, and every tenth is a video. They are half a day apart, so there are at least two months."""
    for n in range(COUNT):
        name, kind = (f"{n:02}.mp4", "video/mp4") if n % 10 == 3 else (f"640x480-{n:02}.png", "image/png")
        fixture.upload(name, fixture.owner, kind, hours=12 * n)
    fixture.upload("640x480-other.png", fixture.second)


def cells(phone):
    """The files on the screen, in their order."""
    return [node for node in phone.nodes() if (node.get("content-desc") or "").startswith(("Picture, uploaded ", "Video, uploaded "))]


def await_cells(phone, count=1):
    deadline = time.monotonic() + 20
    while len(found := cells(phone)) < count:
        assert time.monotonic() < deadline, f"There are only {len(found)} files: {phone.texts()}"
        time.sleep(0.5)
    return found


def open_uploads(phone):
    phone.restart("UploadedMediaActivity")
    return await_cells(phone, 6)


def hold(phone, node):
    left, top, right, bottom = bounds(node)
    center = str((left + right) // 2), str((top + bottom) // 2)
    phone.adb("shell", "input", "swipe", *center, *center, "900")


def pages(fixture):
    return [request["parameters"]["page"] for request in fixture.asked_for("account/list_media", limit="50")]


def delete(phone, question):
    """Deletes what is selected, once the user has agreed."""
    phone.element("Delete", tap=True)
    phone.await_text(question)
    phone.element("Delete", tap=True, resource_id="android:id/button1")


def link(fixture, name):
    return f"{fixture.origin}/pictrs/image/{name}"


def check_list(phone, fixture):
    phone.restart("MainActivity")
    phone.element("post_title")
    phone.element(DRAWER, tap=True)
    phone.scroll_to("Uploads")
    phone.element("Uploads", tap=True)
    phone.await_activity("UploadedMediaActivity")
    found = [node.get("content-desc").split(",")[0] for node in await_cells(phone, 6)]
    assert found[:6] == ["Picture"] * 3 + ["Video"] + ["Picture"] * 2, f"The newest file comes first: {found}"
    assert pages(fixture) == ["1"], f"Only the first page is loaded as long as nobody scrolls, not {pages(fixture)}"
    seen, months = set(), []
    for _ in range(25):
        nodes = phone.nodes()
        seen |= {node.get("content-desc") for node in nodes if ", uploaded " in (node.get("content-desc") or "")}
        months += [text for node in nodes if (text := node.get("text")) and text[-4:].isdigit() and text not in months]
        if len(seen) == COUNT:
            break
        phone.swipe((0.5, 0.8), (0.5, 0.35), 400)
    assert len(seen) == COUNT, f"The list has {len(seen)} files instead of {COUNT}"
    assert len(months) >= 2, f"The files are below the months in which they were uploaded, not {months}"
    assert pages(fixture) == ["1", "2"], f"Each page is loaded once, not {pages(fixture)}"
    print(f"All of {COUNT} files are there, below {', '.join(months)}.", flush=True)


def check_viewer(phone, fixture):
    first = open_uploads(phone)[0]
    phone.tap(first)
    phone.await_activity("MediaActivity")
    phone.await_text("Uploads")
    date = first.get("content-desc").partition(", uploaded ")[2]
    phone.await_text(date)
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_activity("UploadedMediaActivity")
    print("A file opens in the viewer, with the time when it was uploaded.", flush=True)


def check_copying(phone, fixture):
    found = open_uploads(phone)
    hold(phone, found[1])
    phone.await_text("1 selected")
    phone.tap(found[3])
    phone.await_text("2 selected")
    # Going back only ends the selection.
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_text("selected", gone=True)
    phone.await_activity("UploadedMediaActivity")
    phone.element("Select", tap=True)
    phone.await_text("0 selected")
    for node in found[1], found[3], found[1], found[0]:
        phone.tap(node)
        time.sleep(0.5)
    phone.await_text("2 selected")
    with phone.share_sheet():
        phone.menu("Share links")
    # Before Android's question is there, the key would end the selection.
    phone.await_activity("UploadedMediaActivity", active=False)
    time.sleep(1)
    phone.adb("shell", "input", "keyevent", "4")
    phone.await_activity("UploadedMediaActivity")
    phone.element("Copy links", tap=True)
    phone.await_text("selected", gone=True)
    copied = phone.copied()
    # The field that shows it here can have one line.
    assert copied.split() == [link(fixture, "640x480-00.png"), link(fixture, "03.mp4")], f"The addresses of both are copied, not {copied!r}"
    print("The addresses of several files can be copied and shared.", flush=True)


def check_deleting(phone, fixture):
    fixture.undeletable = {"640x480-01.png"}
    found = open_uploads(phone)
    hold(phone, found[0])
    phone.await_text("1 selected")
    phone.tap(found[1])
    phone.await_text("2 selected")
    phone.element("Delete", tap=True)
    phone.await_text("Delete 2 files?")
    phone.element("Cancel", tap=True)
    phone.await_text("2 selected")
    assert len(fixture.files) == COUNT + 1, "Nothing is deleted before the user has agreed"
    with phone.patient_messages():
        delete(phone, "Delete 2 files?")
        phone.await_text("Could not delete 1 file: ")
        phone.await_text("The file is still needed")
    assert "640x480-00.png" not in fixture.files and "640x480-01.png" in fixture.files, "One of the two files is deleted"
    names = {node.get("content-desc") for node in await_cells(phone)}
    assert found[0].get("content-desc") not in names and found[1].get("content-desc") in names, "The list still has what could not be deleted"
    fixture.undeletable = set()

    # Those that follow move forward each time, and none of them is left out.
    for name in "640x480-01.png", "640x480-02.png":
        hold(phone, await_cells(phone)[0])
        delete(phone, "Delete 1 file?")
        deadline = time.monotonic() + 20
        while name in fixture.files:
            assert time.monotonic() < deadline, f"{name} is still there"
            time.sleep(0.3)
        phone.element("Select")
    # What is not loaded yet is selected, too.
    left = COUNT - 3
    phone.element("Select", tap=True)
    phone.menu("Select all")
    phone.await_text(f"{left} selected")
    with phone.patient_messages():
        delete(phone, f"Delete {left} files?")
        phone.await_text(f"{left} files deleted", timeout=60)
    phone.await_text("You have not uploaded any pictures or videos")
    assert set(fixture.files) == {"640x480-other.png"}, f"Only the files of the other account are left: {fixture.files.keys()}"

    # More can be selected while the user reads the question. That is not deleted.
    fill(fixture)
    open_uploads(phone)
    fixture.asked.clear()
    fixture.uploads_gate.clear()
    phone.element("Select", tap=True)
    phone.menu("Select all")
    phone.element("Delete", tap=True)
    phone.await_text("Delete 50 files?")
    fixture.await_request("Selecting everything", "account/list_media", page="2")
    fixture.uploads_gate.set()
    time.sleep(3)
    with phone.patient_messages():
        phone.element("Delete", tap=True, resource_id="android:id/button1")
        phone.await_text("50 files deleted", timeout=60)
    assert len(fixture.files) == COUNT + 1 - 50, f"{len(fixture.files)} files are left"
    print("Exactly those files are deleted that the user has agreed to, also many at once, and a failure is told.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        fill(fixture)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            run_steps(args, (phone, fixture), check_list, check_viewer, check_copying, check_deleting)


if __name__ == "__main__":
    main()
