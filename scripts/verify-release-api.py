#!/usr/bin/env python3
"""Check that the finished APK still has the return types of the API's functions, which Retrofit reads at run time."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys


def find_dexdump():
    command = shutil.which("dexdump")
    if command:
        return command
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk:
        tools = Path(sdk) / "build-tools"
        versions = [p for p in tools.glob("*/dexdump") if re.fullmatch(r"\d+(\.\d+)*", p.parent.name)]
        if versions:
            return max(versions, key=lambda p: tuple(map(int, p.parent.name.split("."))))
    raise SystemExit("Install Android SDK Build Tools and set ANDROID_HOME or put dexdump on PATH.")


def verify(apk):
    """R8 can remove what a function returns. Retrofit reads it when the app runs, so the request would fail only then."""
    request = re.compile(r"Lretrofit2/http/(GET|POST|PUT|PATCH|DELETE|HEAD|HTTP);")
    functions = []
    method = None
    with subprocess.Popen([find_dexdump(), "-a", "-n", apk], stdout=subprocess.PIPE,
                          text=True, errors="replace") as process:
        for line in process.stdout:
            if line.startswith("Annotations on"):
                method = {"name": line.split("'")[1]} if line.startswith("Annotations on method #") else None
            elif method and request.search(line):
                functions.append(method)
            elif method and "Ldalvik/annotation/Signature;" in line:
                method["signature"] = "".join(re.findall(r'"([^"]*)"', line))
        if process.wait():
            raise SystemExit("dexdump could not read the APK.")
    broken = [method["name"] for method in functions
              if not re.search(r"\)L.+<.+>;$", method.get("signature", ""))]
    if broken or not functions:
        sys.exit("Missing return types of API functions: " + (", ".join(sorted(broken)) or "there are no functions at all"))
    print(f"All {len(functions)} API functions in the release say what they return.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    verify(parser.parse_args().apk)
