"""Test encrypted session retention across real process restarts and APK update.

Only uses isolated test preferences, fake tokens and a fake HTTP transport.
No user account, production preferences, network API or SMS is involved.
"""
from pathlib import Path
import re
from device_tests import run, SERIAL, ROOT

RUNNER = "de.stellantisapp.test/androidx.test.runner.AndroidJUnitRunner"
SUITE = "de.stellantisapp.SessionLifecycleTest"


def main():
    devices = run("devices", timeout=20)
    if not re.search(rf"^{SERIAL}\s+device$", devices, re.MULTILINE):
        raise RuntimeError(f"Test emulator {SERIAL} is not ready.")
    if run("-s", SERIAL, "shell", "getprop", "sys.boot_completed", timeout=20).strip() != "1":
        raise RuntimeError("Test emulator has not booted yet.")
    app = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
    tests = ROOT / "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
    run("-s", SERIAL, "install", "-r", str(app), timeout=120)
    run("-s", SERIAL, "install", "-r", str(tests), timeout=120)
    transcript = []

    def phase(name):
        output = run("-s", SERIAL, "shell", "am", "instrument", "-w", "-e", "class", f"{SUITE}#{name}", RUNNER, timeout=60)
        transcript.append(f"PHASE {name}\n{output}")
        if not re.search(r"OK \(1 test\)", output) or "FAILURES!!!" in output or "INSTRUMENTATION_FAILED" in output:
            raise RuntimeError(f"Session lifecycle phase failed: {name}")

    try:
        phase("seedExpiredSession")
        run("-s", SERIAL, "shell", "am", "force-stop", "de.stellantisapp")
        phase("restoreInNewProcessAndRefresh")
        run("-s", SERIAL, "shell", "am", "force-stop", "de.stellantisapp")
        transcript.append("APK installed again with -r, without clearing app data.")
        run("-s", SERIAL, "install", "-r", str(app), timeout=120)
        phase("reuseRotatedSessionAfterRestartAndUpdate")
    finally:
        try:
            phase("cleanupFixture")
        finally:
            (ROOT / "docs/session-lifecycle-results.txt").write_text("\n".join(transcript), encoding="utf-8")
    print("Session lifecycle test passed: real process restarts, token refresh, APK update.", flush=True)


if __name__ == "__main__":
    main()
