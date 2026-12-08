"""Run the instrumentation APK directly, without Gradle's optional UTP service."""
from pathlib import Path
import os
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
SDK = Path(os.environ.get("ANDROID_HOME", Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk"))
ADB = str(SDK / "platform-tools/adb.exe")
SERIAL = "emulator-5554"


def run(*args, timeout=60):
    result = subprocess.run([ADB, *args], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    output = result.stdout + result.stderr
    print(output, flush=True)
    if result.returncode:
        raise RuntimeError(f"adb failed ({result.returncode})")
    return output


def main():
    if "--restart-server" in sys.argv:
        run("kill-server", timeout=20)
        run("start-server", timeout=20)
    devices = run("devices", timeout=20)
    if not re.search(rf"^{SERIAL}\s+device$", devices, re.MULTILINE):
        raise RuntimeError(f"Testemulator {SERIAL} ist nicht bereit.")
    boot = run("-s", SERIAL, "shell", "getprop", "sys.boot_completed", timeout=20)
    if boot.strip() != "1":
        raise RuntimeError("Emulator ist noch nicht vollständig gestartet.")
    print("Installing app and isolated tests …", flush=True)
    run("-s", SERIAL, "install", "-r", str(ROOT / "app/build/outputs/apk/debug/app-debug.apk"), timeout=120)
    run("-s", SERIAL, "install", "-r", str(ROOT / "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"), timeout=120)
    # Lifecycle phases require host-controlled process restarts; run them separately.
    result = run("-s", SERIAL, "shell", "am", "instrument", "-w", "-e", "notClass", "de.stellantisapp.SessionLifecycleTest",
                 "de.stellantisapp.test/androidx.test.runner.AndroidJUnitRunner", timeout=180)
    report = ROOT / "docs/device-test-results.txt"
    report.write_text(result, encoding="utf-8")
    summary = re.search(r"OK \((\d+) tests?\)", result)
    if not summary or int(summary.group(1)) < 19 or "FAILURES!!!" in result or "INSTRUMENTATION_FAILED" in result:
        raise RuntimeError("Nicht alle neunzehn Android-Tests sind bestanden.")
    run("-s", SERIAL, "pull", "/sdcard/Android/data/de.stellantisapp/files/qa-login.png", str(ROOT / "docs/qa-login.png"))
    for name in ("overview", "location", "status"):
        run("-s", SERIAL, "pull", f"/sdcard/Android/data/de.stellantisapp/files/qa-{name}.png", str(ROOT / f"docs/qa-{name}.png"))
    print("Android tests passed.", flush=True)


if __name__ == "__main__":
    main()
