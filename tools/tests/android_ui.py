"""ADB controls and loopback HTTP routing for Continuity release tests."""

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
ACTIVITIES = APP + "/eu.toldi.infinityforlemmy.activities."


class Emulator:
    def __init__(self, serial):
        sdk = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk"))
        self.command = [shutil.which("adb") or str(sdk / "platform-tools/adb"), "-s", serial]

    def adb(self, *args):
        return subprocess.check_output(self.command + list(args), timeout=40, text=True)

    def start(self, activity, *extras):
        print(f"Opening {activity}", flush=True)
        result = self.adb("shell", "am", "start", "-n", ACTIVITIES + activity, *extras)
        if "Exception" in result or "Error:" in result:
            raise RuntimeError(result)

    def element(self, name, tap=False, resource_id=None, timeout=40):
        deadline = time.monotonic() + timeout
        labels = []
        while time.monotonic() < deadline:
            path = "/sdcard/continuity-inbox-ui.xml"
            result = self.adb("shell", "uiautomator", "dump", path)
            if "dumped to:" not in result.lower():
                time.sleep(0.5)
                continue
            xml = self.adb("exec-out", "cat", path)
            try:
                nodes = list(ElementTree.fromstring(xml).iter("node"))
            except ElementTree.ParseError:
                time.sleep(0.5)
                continue
            labels = []
            for node in nodes:
                resource = node.get("resource-id", "")
                label = node.get("text", "")
                labels.append(label or resource)
                if resource_id is not None and resource != resource_id:
                    continue
                if name not in (resource, resource.removeprefix(APP + ":id/"), label, node.get("content-desc")):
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
        self.start("LoginActivity", "--es", "INPUT_INSTANCE", origin, "--es", "INPUT_USERNAME", name)
        self.enter("user_password_input", "fixture")
        self.element("user_login_button", tap=True)
        self.await_activity("LoginActivity", active=False)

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

    def check_disposable(self):
        if self.adb("shell", "getprop", "ro.kernel.qemu").strip() != "1" or self.adb("shell", "id", "-u").strip() != "0":
            raise ValueError("Use a disposable emulator with adb root so internal activities can be opened.")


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
        phone.adb("reverse", "--remove", guest)
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
        print(f"Could not remove the {guest} reverse: {error}", flush=True)
