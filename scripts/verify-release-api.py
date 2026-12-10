#!/usr/bin/env python3
"""Check Retrofit's reflected return types in the actual Android release artifact."""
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
    expected = {
        "userUnreadCount": "Lretrofit2/Call<Leu/toldi/infinityforlemmy/message/MessageCount;>;",
        "privateMessageList": "Lretrofit2/Call<Ljava/lang/String;>;",
        "getUserPostsListenableFuture":
            "Lcom/google/common/util/concurrent/ListenableFuture<Lretrofit2/Response<Ljava/lang/String;>;>;",
    }
    matched = set()
    method = None
    with subprocess.Popen([find_dexdump(), "-a", "-n", apk], stdout=subprocess.PIPE,
                          text=True, errors="replace") as process:
        for line in process.stdout:
            if line.startswith("Annotations on method #"):
                method = line.rstrip().split("'")[-2]
            elif method in expected and "Ldalvik/annotation/Signature;" in line:
                signature = "".join(re.findall(r'"([^"]*)"', line))
                if signature.endswith(")" + expected[method]):
                    matched.add(method)
                method = None
        if process.wait():
            raise SystemExit("dexdump could not read the APK.")
    missing = expected.keys() - matched
    if missing:
        sys.exit("Missing release API signatures for " + ", ".join(sorted(missing)))
    print("Release APK retains Retrofit call, message DTO and paged response signatures.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    verify(parser.parse_args().apk)
