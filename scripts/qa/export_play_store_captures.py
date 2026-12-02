#!/usr/bin/env python3
"""Export the Play Store screenshots produced by the Android instrumentation tests."""

import subprocess
import sys
from pathlib import Path

from capture_matrix import PACKAGE, adb


SCREENS = (
    "01-identity-chat",
    "02-liar-vote",
    "03-identity-result",
    "04-game-catalog",
    "05-invite-friends",
    "06-online-rooms",
)
CAPTURE_TEST_COUNT = 6


def export_screenshots(output):
    output.mkdir(parents=True, exist_ok=True)
    adb("shell", "wm", "size", "1080x1920")
    adb("shell", "wm", "density", "336")
    adb("shell", "settings", "put", "system", "font_scale", "1.0")
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", "run-as", PACKAGE, "rm", "-rf", "files/play-store-captures")
    report = output / "instrumentation.txt"
    instrumentation = adb(
        "shell", "am", "instrument", "-w", "-r", "-e", "capturePlayStore", "true",
        "-e", "class", f"{PACKAGE}.StoreScreenshotsTest",
        f"{PACKAGE}.test/androidx.test.runner.AndroidJUnitRunner",
    )
    report.write_text(instrumentation, encoding="utf-8")
    try:
        subprocess.run([
            sys.executable, str(Path(__file__).with_name("assert_instrumentation.py")), str(report), str(CAPTURE_TEST_COUNT)
        ], check=True)
    except subprocess.CalledProcessError:
        print(instrumentation, file=sys.stderr)
        raise
    for screen in SCREENS:
        filename = f"{screen}.jpg"
        screenshot = adb(
            "exec-out", "run-as", PACKAGE, "cat", f"files/play-store-captures/{filename}", binary=True
        )
        if not screenshot.startswith(b"\xff\xd8\xff") or not screenshot.endswith(b"\xff\xd9"):
            raise RuntimeError(f"Invalid Play Store JPEG: {filename}")
        (output / filename).write_bytes(screenshot)


if __name__ == "__main__":
    export_screenshots(Path(sys.argv[1]))
