"""ADB controls and loopback HTTP routing for Continuity release tests."""

import argparse
from contextlib import contextmanager, ExitStack
from pathlib import Path
import os
import re
import shutil
import subprocess
import threading
import time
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
            print(f"FAIL {step.__name__}: {type(error).__name__}: {error}", flush=True)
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
    phone.adb("shell", "am", "force-stop", phone.app)
    if int(phone.adb("shell", "getprop", "ro.build.version.sdk")) >= 33:
        phone.adb("shell", "pm", "grant", phone.app, "android.permission.POST_NOTIFICATIONS")
    phone.adb("logcat", "-b", "crash", "-c")
    try:
        yield phone
    finally:
        crashes = phone.adb("logcat", "-b", "crash", "-d")
        if f"Process: {phone.app}," in crashes and not may_crash:
            print(crashes, flush=True)
            raise AssertionError("The app crashed")


class Emulator:
    def __init__(self, serial, app):
        self.app = app
        sdk = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk"))
        self.command = [shutil.which("adb") or str(sdk / "platform-tools/adb"), "-s", serial]

    def adb(self, *args):
        return subprocess.check_output(self.command + list(args), timeout=40, text=True)

    def start(self, activity, *extras):
        print(f"Opening {activity}", flush=True)
        result = self.adb("shell", "am", "start", "-n", f"{self.app}/{SCREENS}{activity}", *extras)
        if "Exception" in result or "Error:" in result:
            raise RuntimeError(result)

    def dump(self):
        """The views on the screen, or None while something on it moves or the device is too busy to list them."""
        path = "/sdcard/continuity-ui.xml"
        for _ in range(3):
            try:
                # A dump that fails leaves the previous one in place, so read the file only after a good one.
                if "dumped to:" in self.adb("shell", "uiautomator", "dump", path).lower():
                    return list(ElementTree.fromstring(self.adb("exec-out", "cat", path)).iter("node"))
                return None
            except ElementTree.ParseError:
                return None  # A dump taken while System UI is not responding can come back empty.
            except (subprocess.TimeoutExpired, subprocess.CalledProcessError):
                # A full system image can be that busy for minutes after its boot. The dump then goes on without the
                # test, and another one crashes while it does.
                print("The device took too long to list its views", flush=True)
                self.adb("shell", "pkill uiautomator || true")
        return None

    def element(self, name, tap=False, resource_id=None, timeout=40):
        deadline = time.monotonic() + timeout
        labels = []
        while time.monotonic() < deadline:
            nodes = self.dump()
            if nodes is None:
                time.sleep(0.5)
                continue
            labels = []
            for node in nodes:
                resource = node.get("resource-id", "")
                label = node.get("text", "")
                labels.append(label or resource)
                if resource_id is not None and resource != resource_id:
                    continue
                if name not in (resource, resource.removeprefix(self.app + ":id/"), label, node.get("content-desc")):
                    continue
                if tap:
                    if node.get("enabled") != "true":
                        continue
                    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                    self.adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                return
            if self.dismiss_not_responding(nodes):
                continue
            time.sleep(0.5)
        raise AssertionError(f"Missing UI element {name}. Visible elements: {[label for label in labels if label]}")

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

    def swipe(self, start, end, millis=400):
        """Swipes between two points, given in parts of the screen's width and height."""
        width, height = map(int, re.findall(r"(\d+)x(\d+)", self.adb("shell", "wm", "size"))[-1])
        self.adb("shell", "input", "swipe", *(str(int(part * size)) for part, size in zip(start + end, (width, height) * 2)), str(millis))
        time.sleep(1)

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
            time.sleep(1)
        raise AssertionError(f"{label} is not on the screen: {found}")

    def open_setting(self, *path):
        """Restarts the app in its settings and follows the given entries."""
        self.adb("shell", "am", "force-stop", self.app)
        self.start("SettingsActivity")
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
        if "mInputShown=true" in self.adb("shell", "dumpsys", "input_method"):
            self.adb("shell", "input", "keyevent", "4")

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

    def set_preferences(self, **values):
        """Writes switches (bool) and choices (str) into the app's default preferences while the app is stopped."""
        self.adb("shell", "am", "force-stop", self.app)
        path = f"/data/data/{self.app}/shared_prefs/{self.app}_preferences.xml"
        if subprocess.run(self.command + ["shell", f"test -e {path}"]).returncode == 0:
            text = subprocess.run(self.command + ["shell", f"cat {path}"], capture_output=True, text=True).stdout
        else:
            # A fresh app may not have written its default preferences yet.
            text = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n</map>\n"
        if "<map />" in text:
            text = text.replace("<map />", "<map>\n</map>")
        if "</map>" not in text:
            # Never replace preferences that could not be read: that would also drop the instance and the settings.
            raise AssertionError(f"Could not read {path}: {text[:200]!r}")
        for key, value in values.items():
            text = re.sub(rf'\s*<(boolean|string) name="{key}"(?: value="\w+" />|>[^<]*</string>)', "", text)
            entry = (f'<boolean name="{key}" value="{str(value).lower()}" />' if isinstance(value, bool)
                     else f'<string name="{key}">{value}</string>')
            text = text.replace("</map>", f"    {entry}\n</map>")
        subprocess.run(self.command + ["shell", f"mkdir -p {path.rsplit('/', 1)[0]} && cat > {path}"], input=text, text=True, check=True)
        owner = self.adb("shell", "stat", "-c", "%u:%g", f"/data/data/{self.app}").strip()
        self.adb("shell", "chown", "-R", owner, path.rsplit("/", 1)[0])
        self.adb("shell", "restorecon", "-R", path.rsplit("/", 1)[0])

    def await_activity(self, name, active=True, timeout=30):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            activities = self.adb("shell", "dumpsys", "activity", "activities")
            resumed = [s for s in activities.splitlines() if
                       "mResumedActivity:" in s or "topResumedActivity=" in s]
            if resumed and any(name in s for s in resumed) == active:
                return
            time.sleep(0.5)
        raise AssertionError(f"Unexpected foreground activity while waiting for {name}")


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
        phone.adb("shell", "am", "force-stop", phone.app)
        phone.adb("reverse", "--remove", guest)
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
        print(f"Could not remove the {guest} reverse: {error}", flush=True)
