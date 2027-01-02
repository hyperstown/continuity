"""ADB controls and loopback HTTP routing for Continuity release tests."""

import argparse
import atexit
from contextlib import contextmanager, ExitStack
from functools import cached_property
import hashlib
from pathlib import Path
import os
import re
import shutil
import socket
import subprocess
import tempfile
import threading
import time
import traceback
from xml.etree import ElementTree

APP = "io.github.hyperstown.continuity"
SCREENS = "eu.toldi.infinityforlemmy.activities."


def check_parser(description):
    """The command line of a check. All checks take these two arguments, and some add their own."""
    parser = argparse.ArgumentParser(description=description)
    parser.add_argument("--serial", required=True, help="Disposable rooted emulator with English locale")
    parser.add_argument("--app", default=APP, help="Application id, for example the .debug variant")
    return parser


def run_steps(args, given, *steps):
    """Runs the steps of a check, each with the given arguments, and goes on after a failure, so that one run shows all.
    With --only, which add_only() adds, just the named ones run."""
    failed = []
    for step in steps:
        if args.only and step.__name__ not in args.only:
            continue
        try:
            step(*given)
            print(f"PASS {step.__name__}", flush=True)
        except Exception as error:
            lines = [f"{Path(frame.filename).name}:{frame.lineno}" for frame in traceback.extract_tb(error.__traceback__)[1:]]
            print(f"FAIL {step.__name__} ({' > '.join(lines)}): {type(error).__name__}: {error}", flush=True)
            failed.append(step.__name__)
    if failed:
        raise SystemExit(f"Failed: {', '.join(failed)}")


def add_only(parser):
    parser.add_argument("--only", action="append", help="Run only this step, for example check_post. Can be repeated")
    return parser


@contextmanager
def tested_app(args, may_crash=False):
    """The emulator with the app stopped and allowed to notify, which it would otherwise ask for on top of a screen.
    The check fails when the app crashes meanwhile."""
    phone = Emulator(args.serial, args.app)
    if phone.adb("shell", "getprop", "ro.kernel.qemu").strip() != "1" or phone.adb("shell", "id", "-u").strip() != "0":
        raise ValueError("Use a disposable emulator with adb root so internal activities can be opened.")
    phone.stop()
    # A check that failed can leave them open.
    phone.show_notifications(False)
    phone.allow_notifications()
    phone.adb("logcat", "-b", "crash", "-c")
    try:
        yield phone
    finally:
        crashes = phone.adb("logcat", "-b", "crash", "-d")
        if f"Process: {phone.app}," in crashes and not may_crash:
            print(crashes, flush=True)
            raise AssertionError("The app crashed")


class ScreenReader:
    """Lists the views on the screen through ScreenReader.java, which stays connected to the device. That is what makes the
    checks fast: `uiautomator dump` needs two seconds each time."""

    ON_DEVICE = "/data/local/tmp/continuity-screen-reader.jar"

    def __init__(self, adb, sdk):
        self.adb, self.sdk, self.connection, self.has_answered, self.refusals = adb, sdk, None, False, 0

    def compile(self):
        source = Path(__file__).with_name("ScreenReader.java")
        archive = Path(tempfile.gettempdir()) / f"continuity-screen-reader-{hashlib.sha256(source.read_bytes()).hexdigest()[:16]}.jar"
        if not archive.exists():
            newest = {folder: max((self.sdk / folder).iterdir(), key=lambda path: [int(part) for part in re.findall(r"\d+", path.name)])
                      for folder in ("platforms", "build-tools")}
            with tempfile.TemporaryDirectory() as folder:
                subprocess.run(["javac", "-nowarn", "-source", "11", "-target", "11", "-cp", newest["platforms"] / "android.jar",
                                "-d", folder, source], check=True, capture_output=True)
                subprocess.run([newest["build-tools"] / "d8", "--min-api", "23", "--output", f"{folder}/reader.jar",
                                *Path(folder).glob("*.class")], check=True, capture_output=True)
                shutil.move(f"{folder}/reader.jar", archive)
        return archive

    def start(self):
        subprocess.run(self.adb + ["push", self.compile(), self.ON_DEVICE], check=True, capture_output=True)
        classes = f"/system/framework/android.test.runner.jar:/system/framework/uiautomator.jar:{self.ON_DEVICE}"
        # Asks the server of adb itself: `adb shell` would change the ends of lines on Android 6.
        connection = socket.create_connection(("127.0.0.1", int(os.environ.get("ANDROID_ADB_SERVER_PORT", 5037))), timeout=40)
        for request in (f"host:transport:{self.adb[-1]}",
                        f"exec:CLASSPATH={classes} exec app_process /system/bin ScreenReader 2> /dev/null"):
            connection.sendall(f"{len(request):04x}{request}".encode())
            if connection.recv(4, socket.MSG_WAITALL) != b"OKAY":
                raise RuntimeError(f"The device refuses {request!r}")
        self.connection = connection.makefile("rwb")
        connection.close()  # The file keeps it open.
        self.has_answered = False
        atexit.register(self.stop)

    def read(self):
        """The views as XML; nothing while something on the screen moves, or when the device does not answer in time."""
        if self.connection is None:
            self.start()
        try:
            self.connection.write(b"\n")
            self.connection.flush()
            size = self.connection.readline()
            views = self.connection.read(int(size)) if size else b""
        except OSError:
            # A device that is busy for too long gets a new connection the next time.
            self.stop()
            return b""
        if not size:
            self.stop()
            if not self.has_answered:
                # Android allows one connection at a time, and needs a moment to end the one before.
                self.refusals += 1
                if self.refusals > 5:
                    raise RuntimeError("The screen cannot be read. Is another check or uiautomator still connected to the device?")
                time.sleep(1)
            return b""
        self.has_answered, self.refusals = True, 0
        if not views:
            time.sleep(0.2)
        return views

    def stop(self):
        """Ends the reader on the device, too."""
        if self.connection is not None:
            try:
                self.connection.close()
            except OSError:
                pass  # What was still to be sent has nobody to go to.
            self.connection = None


class Emulator:
    def __init__(self, serial, app):
        self.app = app
        sdk = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk"))
        self.command = [shutil.which("adb") or str(sdk / "platform-tools/adb"), "-s", serial]
        self.reader = ScreenReader(self.command, sdk)
        self.acted = 0

    @cached_property
    def api_level(self):
        return int(self.adb("shell", "getprop", "ro.build.version.sdk"))

    @cached_property
    def has_key_combinations(self):
        """Whether Android can press two keys at the same time."""
        return self.api_level >= 31

    def adb(self, *args):
        output = subprocess.check_output(self.command + list(args), timeout=40, text=True)
        if args[:2] in (("shell", "input"), ("shell", "am")):
            self.acted = time.monotonic()
        return output

    def start(self, activity, *extras):
        print(f"Opening {activity}", flush=True)
        result = self.adb("shell", "am", "start", "-n", f"{self.app}/{SCREENS}{activity}", *extras)
        if "Exception" in result or "Error:" in result:
            raise RuntimeError(result)

    def stop(self):
        """Ends the app. Android 6 starts it again at once if a page was below the one on the screen, so there it takes more."""
        for _ in range(5):
            self.adb("shell", "am", "force-stop", self.app)
            if self.api_level >= 24:
                return
            time.sleep(0.5)
            if not self.is_running():
                return
        raise AssertionError("The app does not end")

    def restart(self, activity, *extras, behind=None):
        """Opens a screen in a new process. The same command alone would only bring a running app to the front. It can have another
        one behind it, as when the user comes from there."""
        self.stop()
        # What the system has shown for the app, such as the choice of an app to share with, is still there.
        fresh = ["--activity-clear-task"]
        if behind:
            self.start(behind, *fresh)
            self.await_activity(behind)
            fresh = []
        self.start(activity, *fresh, *extras)
        self.await_activity(activity)

    def is_running(self):
        """Whether the app has a process."""
        # Android 6 has another ps, which does not know -A, and its pidof lists everything.
        return any(line.split()[-1:] == [self.app] for line in self.adb("shell", "ps; ps -A").splitlines())

    def end_process(self):
        """Leaves the app, and ends it like Android does when it needs the memory: its screens can come back, and its
        notifications stay."""
        # The light image ignores the home button.
        self.adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
        deadline = time.monotonic() + 20
        while self.is_running():
            if time.monotonic() > deadline:
                raise AssertionError("The app's process does not end")
            # Android only ends a process that is in the background, which takes a moment after the button.
            time.sleep(1)
            self.adb("shell", "am", "kill", self.app)

    def allow_notifications(self):
        if self.api_level >= 33:
            self.adb("shell", "pm", "grant", self.app, "android.permission.POST_NOTIFICATIONS")

    def show_notifications(self, is_shown=True):
        """Opens or closes the list of notifications. Android 6 has no command for it, only the service's first two calls."""
        command, call = ("expand-notifications", 1) if is_shown else ("collapse", 2)
        self.adb("shell", f"cmd statusbar {command} || service call statusbar {call}")

    def go_online(self):
        """Gives the device a network, without which Android starts no work in the background that needs one. The light image
        begins without; the app itself reaches a fixture through adb's forwarding."""
        deadline = time.monotonic() + 40
        while "Active default network: none" in self.adb("shell", "dumpsys", "connectivity"):
            if time.monotonic() > deadline:
                raise AssertionError("The emulator does not connect to its Wi-Fi")
            self.adb("shell", "cmd", "wifi", "connect-network", "AndroidWifi", "open")
            time.sleep(2)

    def clear_data(self):
        """The app as after its installation, but allowed to notify."""
        self.adb("shell", "pm", "clear", self.app)
        self.allow_notifications()

    def dump(self):
        """The views on the screen, or None while something on it moves or the device is too busy to list them."""
        # What a tap sets off takes a moment to begin.
        time.sleep(max(0, self.acted + 0.5 - time.monotonic()))
        views = self.reader.read()
        try:
            return list(ElementTree.fromstring(views).iter("node")) if views else None
        except ElementTree.ParseError:
            return None  # A list made while System UI is not responding can be cut off.

    def element(self, name, tap=False, resource_id=None, timeout=40):
        """Waits for a view with this text, description or id, taps it if wanted, and returns it."""
        deadline = time.monotonic() + timeout
        nodes, place = [], None
        while time.monotonic() < deadline:
            nodes = self.dump() or []
            for node in nodes:
                resource = node.get("resource-id", "")
                if resource_id not in (None, resource) or tap and node.get("enabled") != "true":
                    continue
                if name in (resource, resource.removeprefix(self.app + ":id/"), node.get("text"), node.get("content-desc")):
                    break
            else:
                if not nodes or not self.dismiss_not_responding(nodes):
                    time.sleep(0.5)
                continue
            if not tap:
                return node
            if node.get("bounds") == place:
                self.tap(node)
                return node
            # A sheet that is still sliding in would take the tap for the start of a drag.
            place = node.get("bounds")
            time.sleep(0.1)
        found = [node.get("text") or node.get("resource-id") for node in nodes]
        raise AssertionError(f"Missing UI element {name}. Visible elements: {[label for label in found if label]}")

    def nodes(self):
        """The views on the screen. It has to come to rest first, which one with a playing video never does."""
        deadline = time.monotonic() + 40
        while time.monotonic() < deadline:
            found = self.dump()
            if found is not None and not self.dismiss_not_responding(found):
                return found
            time.sleep(0.5)
        raise AssertionError("The screen does not come to rest. Something on it keeps moving or loading.")

    def texts(self):
        return [node.get("text") for node in self.nodes() if node.get("text")]

    def await_text(self, part, gone=False, timeout=20):
        """Waits until a text that contains part is on the screen, or no longer is."""
        deadline = time.monotonic() + timeout
        while True:
            found = self.texts()
            if any(part in text for text in found) != gone:
                return
            if time.monotonic() > deadline:
                raise AssertionError(f"{part!r} is {'still' if gone else 'not'} on the screen: {found}")
            time.sleep(0.5)

    def beside(self, label, resource_id):
        """The view with this id on the row of a label, or None."""
        found = self.nodes()
        rows = [bounds(node) for node in found if node.get("text") == label]
        for left, top, right, bottom in rows:
            for node in found:
                if node.get("resource-id", "").removeprefix(self.app + ":id/") == resource_id:
                    box = bounds(node)
                    # The button of a list row is level with its label; that of a comment is just below its text.
                    if box[1] <= (top + bottom) // 2 <= box[3] or 0 <= box[1] - bottom < 60:
                        return node
        return None

    def tap_beside(self, label, resource_id):
        deadline = time.monotonic() + 20
        while (node := self.beside(label, resource_id)) is None:
            if time.monotonic() > deadline:
                raise AssertionError(f"No {resource_id} beside {label!r}: {self.texts()}")
            time.sleep(0.5)
        self.tap(node)

    def below(self, label, resource_id, waits=True):
        """The first view with this id below a label, such as a button of the post with this title. Without waiting, None if there is none yet."""
        deadline = time.monotonic() + 20
        while True:
            found = self.nodes()
            labels = [bounds(node) for node in found if node.get("text") == label]
            for node in found if labels else []:
                if node.get("resource-id", "").removeprefix(self.app + ":id/") == resource_id and bounds(node)[1] >= labels[0][3]:
                    return node
            if not waits:
                return None
            if time.monotonic() > deadline:
                raise AssertionError(f"No {resource_id} below {label!r}: {self.texts()}")
            time.sleep(0.5)

    def above(self, label, resource_id):
        """The last view with this id above a label, or None."""
        found = self.nodes()
        labels = [bounds(node) for node in found if node.get("text") == label]
        ids = [node for node in found if node.get("resource-id", "").removeprefix(self.app + ":id/") == resource_id]
        return next((node for node in reversed(ids) if labels and bounds(node)[3] <= labels[0][1]), None)

    def await_description(self, label, resource_id, wanted):
        """Waits until the button on the row of a label has this description for screen readers."""
        deadline = time.monotonic() + 20
        while True:
            node = self.beside(label, resource_id)
            if node is not None and node.get("content-desc") == wanted:
                return
            if time.monotonic() > deadline:
                raise AssertionError(f"The {resource_id} beside {label!r} is {node is not None and node.get('content-desc')!r}, not {wanted!r}")
            time.sleep(0.5)

    def tap(self, node):
        left, top, right, bottom = bounds(node)
        self.adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))

    def density(self):
        """How many pixels a dp has."""
        return int(re.findall(r"\d+", self.adb("shell", "wm", "density"))[-1]) / 160

    def swipe(self, start, end, millis=400):
        """Swipes between two points, given in parts of the screen's width and height as it is turned now."""
        self.adb("shell", "input", "swipe", *(str(int(part * size)) for part, size in zip(start + end, self.size() * 2)), str(millis))

    def size(self):
        """Width and height of the screen as it is turned now."""
        return tuple(map(int, re.search(r"\bcur=(\d+)x(\d+)", self.adb("shell", "dumpsys", "window", "displays")).groups()))

    def read_list(self, is_wanted, screens=40):
        """Scrolls down a list to its end. Returns the texts that are wanted, each of them once, from top to bottom."""
        found, quiet = [], 0
        for _ in range(screens):
            new = [text for text in self.texts() if is_wanted(text) and text not in found]
            found += new
            # The next page may still be loading.
            quiet = 0 if new else quiet + 1
            if quiet == 3:
                break
            self.swipe((0.5, 0.8), (0.5, 0.3), 300)
        return found

    def bring_up(self, label):
        """Scrolls down until this text is in the upper half of the screen, so that what belongs to it is there, too."""
        for _ in range(20):
            found = self.nodes()
            for node in found:
                if node.get("text") == label and bounds(node)[1] < bounds(found[0])[3] * 0.55:
                    return node
            self.swipe((0.5, 0.75), (0.5, 0.45), 600)
        raise AssertionError(f"{label!r} is not in the list: {self.texts()}")

    @contextmanager
    def landscape(self):
        """Turns the screen for a while. Most home screens keep it upright, also when they are behind a page that can be swiped
        away. Such a page needs another one of the app behind it."""
        self.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
        self.turn("1")
        try:
            yield
        finally:
            # Android 17 takes a turn while a page is closing as part of closing it, and can then lose all windows.
            time.sleep(2)
            self.turn("0")

    def turn(self, rotation):
        """Turns the screen. Pages are made anew when that happens, which can take a while on a busy device."""
        if self.adb("shell", "settings", "get", "system", "user_rotation").strip() == rotation:
            return  # A check that failed can have left it like this.
        before, deadline = self.size(), time.monotonic() + 15
        self.adb("shell", "settings", "put", "system", "user_rotation", rotation)
        while self.size() == before:
            assert time.monotonic() < deadline, "The screen does not turn"
            time.sleep(0.3)
        time.sleep(2)

    @contextmanager
    def patient_messages(self):
        """Keeps messages on the screen for longer. Listing the views can take as long as they last."""
        if self.api_level < 29:
            yield  # Android has had these settings since version 10.
            return
        # The first one is for messages with a button.
        keys = "accessibility_interactive_ui_timeout_ms", "accessibility_non_interactive_ui_timeout_ms"
        previous = {key: self.adb("shell", "settings", "get", "secure", key).strip() for key in keys}
        for key in keys:
            self.adb("shell", "settings", "put", "secure", key, "30000")
        try:
            yield
        finally:
            for key, value in previous.items():
                self.adb("shell", "settings", *(["delete", "secure", key] if value == "null" else ["put", "secure", key, value]))

    def menu(self, label):
        """Chooses an entry of the toolbar's overflow menu."""
        self.element("More options", tap=True)
        self.element(label, tap=True)

    def scroll_to(self, label):
        width, height = map(int, re.findall(r"(\d+)x(\d+)", self.adb("shell", "wm", "size"))[-1])
        for _ in range(8):
            found = self.texts()
            if label in found:
                return
            self.adb("shell", "input", "swipe", str(width // 2), str(height * 3 // 4), str(width // 2), str(height // 3), "400")
        raise AssertionError(f"{label} is not on the screen: {found}")

    def open_setting(self, *path):
        """Restarts the app in its settings and follows the given entries."""
        self.stop()
        self.start("SettingsActivity")
        # Looking for an entry only scrolls down, so the first look must not come before the list is there.
        self.await_text("Settings")
        for label in path:
            self.scroll_to(label)
            self.element(label, tap=True)
            time.sleep(1)

    def dismiss_not_responding(self, nodes):
        """Taps Wait on a system "isn't responding" dialog, which slow software rendering raises, and names the app."""
        title = next((n.get("text") for n in nodes if re.search(r"isn.t responding", n.get("text", ""))), None)
        wait = next((n for n in nodes if n.get("text") == "Wait" and n.get("enabled") == "true"), None)
        if title is None or wait is None:
            return False
        print(f"Dismissed: {title}", flush=True)
        left, top, right, bottom = map(int, re.findall(r"\d+", wait.get("bounds")))
        self.adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
        time.sleep(2)
        return True

    def enter(self, field, text):
        self.element(field, tap=True)
        self.adb("shell", "input", "text", text)
        self.hide_keyboard()

    @cached_property
    def has_keyboard(self):
        """Whether Android shows one on the screen. The light images have keys instead."""
        return ("-nokeys-" in self.adb("shell", "am", "get-config")
                or self.adb("shell", "settings", "get", "secure", "show_ime_with_hard_keyboard").strip() == "1")

    def hide_keyboard(self, wait=0):
        """A small screen has no room for all fields of a form beside the keyboard. That opens by itself a moment after a form,
        at the latest after the given number of seconds."""
        # A tap on a list only counts a moment after the finger has left. The key would close the list before.
        time.sleep(max(0.0, self.acted + 0.3 - time.monotonic()))
        deadline = time.monotonic() + (wait if self.has_keyboard else 0)
        while "mInputShown=true" not in self.adb("shell", "dumpsys", "input_method"):
            if time.monotonic() >= deadline:
                return
            time.sleep(0.3)
        # It is not there yet when Android begins to open it, and the page would get the key.
        time.sleep(1 if wait else 0)
        self.adb("shell", "input", "keyevent", "4")

    def copied(self):
        """The text that the app has copied. Only the app in front may read the clipboard, so this puts it into a text field."""
        def clear():
            if self.has_key_combinations:
                self.adb("shell", "input", "keycombination", "113", "29")  # Ctrl and A
                self.adb("shell", "input", "keyevent", "67")
            else:
                self.adb("shell", "input", "keyevent", "123", *["67"] * 250)  # The cursor is in the last line.
        self.start("ComposePostActivity")
        self.await_activity("ComposePostActivity")
        self.hide_keyboard(5)
        self.element("text", tap=True)
        time.sleep(1)
        clear()
        if self.api_level >= 24:
            self.adb("shell", "input", "keyevent", "279")
        else:
            # A long touch offers it above the line, in a window that no list of views has.
            left, top = (part / self.density() for part in bounds(self.element("text"))[:2])
            place = [str(int(part * self.density())) for part in (left + 60, top + 28, left + 60, top - 16)]
            self.adb("shell", "input", "swipe", *place[:2], *place[:2], "900")
            time.sleep(1)
            self.adb("shell", "input", "tap", *place[2:])
        time.sleep(1)
        text = next(node.get("text", "") for node in self.nodes() if node.get("resource-id", "").endswith("/text"))
        clear()  # Nothing is left to keep as a draft.
        return text

    @contextmanager
    def share_sheet(self):
        """Expects that Android is asked to let the user choose an app to share something with."""
        self.adb("logcat", "-c")
        yield
        deadline = time.monotonic() + 20
        while "android.intent.action.CHOOSER" not in (log := self.adb("logcat", "-d", "-s", "ActivityTaskManager:I", "ActivityManager:I")):
            assert time.monotonic() < deadline, f"Nothing asks where to share this: {log}"
            time.sleep(0.5)

    def leave_share_sheet(self):
        """Goes back from Android's question where to share something."""
        # Its process drops the key until it has drawn the question, which takes seconds the first time after a start.
        deadline = time.monotonic() + 60
        while any(node.get("resource-id", "").startswith(f"{self.app}:id/") for node in self.nodes()):
            assert time.monotonic() < deadline, "Android's question does not open"
            time.sleep(0.5)
        self.adb("shell", "input", "keyevent", "4")

    def shared_file(self, name):
        """What the app has made for other apps."""
        return subprocess.check_output(self.command + ["exec-out", "cat", f"/data/data/{self.app}/cache/shared/{name}"])

    def sign_in(self, name, origin):
        for attempt in range(3):
            self.start("LoginActivity", "--es", "INPUT_INSTANCE", origin, "--es", "INPUT_USERNAME", name)
            self.enter("user_password_input", "fixture")
            try:
                self.element("user_login_button", tap=True, timeout=15)
                break
            except AssertionError:
                # A busy device can report its keyboard and not show it. Hiding it then leaves the screen instead.
                if attempt == 2:
                    raise
        self.await_activity("LoginActivity", active=False)

    def set_preferences(self, file=None, **values):
        """Writes switches (bool), numbers (int) and choices (str) into the app's default preferences or those with the given
        name, or removes them (None). This stops the app."""
        self.stop()
        folder = f"/data/data/{self.app}/shared_prefs"
        path = f"{folder}/{file or self.app + '_preferences'}.xml"
        text = self.adb("shell", f"if [ -e {path} ]; then cat {path}; else echo missing; fi")
        if text.strip() == "missing":
            # A fresh app may not have written its default preferences yet.
            text = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n</map>\n"
        if "<map />" in text:
            text = text.replace("<map />", "<map>\n</map>")
        if "</map>" not in text:
            # Never replace preferences that could not be read: that would also drop the instance and the settings.
            raise AssertionError(f"Could not read {path}: {text[:200]!r}")
        for key, value in values.items():
            text = re.sub(rf'\s*<(boolean|int|string) name="{key}"(?: value="\w+" />|>[^<]*</string>)', "", text)
            if value is None:
                continue
            kind = "boolean" if isinstance(value, bool) else "int"
            entry = (f'<{kind} name="{key}" value="{str(value).lower()}" />' if isinstance(value, int)
                     else f'<string name="{key}">{value}</string>')
            text = text.replace("</map>", f"    {entry}\n</map>")
        with tempfile.NamedTemporaryFile("w") as changed:
            changed.write(text)
            changed.flush()
            self.adb("shell", "mkdir", "-p", folder)
            self.adb("push", changed.name, path)
        owner = self.adb("shell", "stat", "-c", "%u:%g", f"/data/data/{self.app}").strip()
        self.adb("shell", "chown", "-R", owner, folder)
        # After the app was removed and installed again, the pushed file has the label of the app before. This one may not read
        # it then, and starts with its defaults. restorecon does not correct that. Android 6 does not tell the label.
        self.adb("shell", f"L=$(stat -c %C /data/data/{self.app}); case $L in u:*) chcon -R $L {folder};; *) restorecon -R {folder};; esac")

    @contextmanager
    def preferences(self, **values):
        """Default preferences for a part of a check, which starts and ends with the app stopped."""
        self.set_preferences(**values)
        try:
            yield
        finally:
            self.set_preferences(**dict.fromkeys(values))

    @contextmanager
    def width(self, dp):
        """The screen is so many dp wide for a part of a check, which gets its width in pixels. That does not change."""
        pixels = int(re.findall(r"(\d+)x\d+", self.adb("shell", "wm", "size"))[-1])
        self.adb("shell", "wm", "density", str(pixels * 160 // dp))
        try:
            yield pixels
        finally:
            self.adb("shell", "wm", "density", "reset")

    def await_activity(self, name, active=True, timeout=30):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            activities = self.adb("shell", "dumpsys", "activity", "activities")
            resumed = [s for s in activities.splitlines() if
                       "mResumedActivity:" in s or "topResumedActivity=" in s]
            if resumed and any(name in s for s in resumed) == active:
                return
            time.sleep(0.5)
        front = re.findall(r"/[\w.]*?(\w+)[ }]", " ".join(resumed))
        raise AssertionError(f"Unexpected foreground activity while waiting for {name}: {', '.join(front) or 'none'}")


def bounds(node):
    return tuple(map(int, re.findall(r"\d+", node.get("bounds"))))


@contextmanager
def serve_fixture(phone, fixture, guest_port):
    guest = f"tcp:{guest_port}"
    with ExitStack() as cleanup:
        cleanup.callback(fixture.server_close)
        if any(line.split()[1:2] == [guest] for line in phone.adb("reverse", "--list").splitlines()):
            raise ValueError(f"The emulator already uses {guest}")
        serving = threading.Thread(target=fixture.serve_forever)
        serving.start()
        cleanup.callback(serving.join)
        cleanup.callback(fixture.shutdown)
        phone.adb("reverse", guest, f"tcp:{fixture.server_port}")
        cleanup.callback(remove_reverse, phone, guest)
        yield fixture


def remove_reverse(phone, guest):
    # The emulator is thrown away after the run, so a flaky adb daemon here must not fail it.
    try:
        # adb 37 aborts its server when the app connects to a forwarding that has just been removed.
        phone.stop()
        phone.adb("reverse", "--remove", guest)
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
        print(f"Could not remove the {guest} reverse: {error}", flush=True)
