"""Compare the same release APK journeys on the dedicated 1080x1920 test emulator.

The emulator is intentionally required: these are controlled local comparisons,
not performance claims about physical phones. No device other than --serial is used.
"""

import argparse
import json
import re
import statistics
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path


PACKAGE = "com.finnvek.clocklings"
ACTIVITY = f"{PACKAGE}/fi.clocklings.MainActivity"


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--label", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if not args.serial.startswith("emulator-"):
        raise ValueError("A dedicated emulator is required")

    def adb(*command: str, binary: bool = False):
        return subprocess.check_output(
            ["adb", "-s", args.serial, *command], text=not binary, timeout=120
        )

    avd = adb("emu", "avd", "name").splitlines()
    if not avd or avd[0].strip() != "ClocklingsOptimization":
        raise ValueError("Refusing to change an unrelated emulator")
    package_info = adb("shell", "dumpsys", "package", PACKAGE)
    if "DEBUGGABLE" in package_info:
        raise ValueError("Performance measurements require a non-debuggable release APK")
    def display_value(property_name: str) -> str:
        lines = adb("shell", "wm", property_name).strip().splitlines()
        return lines[-1].partition(":")[2].strip() if lines else ""

    if display_value("density") != "420":
        raise ValueError("The verified journey coordinates require 420 dpi")
    if display_value("size") != "1080x1920":
        raise ValueError("The verified journey coordinates require 1080x1920")
    if adb("shell", "settings", "get", "system", "font_scale").strip() != "1.0":
        raise ValueError("Measure at font scale 1.0; accessibility checks run separately")

    config = adb("shell", "am", "get-config")
    if not re.search(r"^config:\s*(?:mcc\d+-)?(?:mnc\d+-)?(?:en[-,]|b\+en[+,-])", config, re.MULTILINE):
        raise ValueError("The benchmark journeys require English as the primary device language")

    args.output.parent.mkdir(parents=True, exist_ok=True)
    result = {
        "label": args.label,
        "device": adb("shell", "getprop", "ro.build.fingerprint").strip(),
        "avd": avd[0].strip(),
        "display": "1080x1920, 420 dpi, font scale 1.0",
        "rendering": "Emulator SwiftShader; not representative of physical-device speed",
        "compilation": "cmd package compile -m speed -f",
        "startup_metric": "am start -W TotalTime: process-cold first displayed activity, filesystem caches warm",
        "frame_metric": "FrameCompleted - IntendedVsync; nonzero Flags excluded; 60 Hz budget",
        "startup_ms": [],
        "journeys": {},
    }

    def save() -> None:
        args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")

    def require_foreground() -> None:
        windows = adb("shell", "dumpsys", "window")
        focus = next((line for line in windows.splitlines() if "mCurrentFocus=" in line), "")
        if ACTIVITY not in focus:
            raise RuntimeError(f"Measurement blocked by a dialog or another window: {focus}")

    def memory() -> dict:
        raw = adb("shell", "dumpsys", "meminfo", PACKAGE)
        values = {}
        for label in ("TOTAL PSS", "TOTAL RSS", "Java Heap", "Native Heap", "Graphics"):
            match = re.search(rf"{label}:\s+(\d+)", raw)
            if match:
                values[label + " KiB"] = int(match.group(1))
        if "TOTAL PSS KiB" not in values:
            raise RuntimeError(f"App memory unavailable: {raw}")
        return values

    def frames(idle: bool) -> dict:
        raw = adb("shell", "dumpsys", "gfxinfo", PACKAGE, "framestats")
        header = None
        durations = []
        for line in raw.splitlines():
            if line.startswith("Flags,"):
                header = line.rstrip(",").split(",")
            elif header and re.match(r"^\d+,", line):
                values = dict(zip(header, map(int, line.rstrip(",").split(","))))
                duration = (values["FrameCompleted"] - values["IntendedVsync"]) / 1_000_000
                if (
                    values["Flags"] == 0
                    and 0 < values["FrameCompleted"] < 2**63 - 1
                    and duration > 0
                ):
                    durations.append(duration)
        if not durations:
            if idle:
                return {"frames": 0, "median_ms": None, "p95_ms": None, "over_16_67ms_percent": None, "frame_ms": []}
            raise RuntimeError("No valid frame timing samples")
        ordered = sorted(durations)
        return {
            "frames": len(durations),
            "median_ms": statistics.median(durations),
            "p95_ms": ordered[min(len(ordered) - 1, int(len(ordered) * 0.95))],
            "over_16_67ms_percent": 100 * sum(value > 1000 / 60 for value in durations) / len(durations),
            "frame_ms": durations,
        }

    def tap(x: int, y: int) -> None:
        adb("shell", "input", "tap", str(x), str(y))

    def expect_screen(label: str, *, selected: bool = False) -> None:
        tree = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        start, end = tree.find("<hierarchy"), tree.rfind("</hierarchy>")
        if start >= 0 and end >= start:
            for node in ET.fromstring(tree[start:end + len("</hierarchy>")]).iter("node"):
                if label in (node.get("text"), node.get("content-desc")):
                    if not selected or node.get("selected") == "true" or node.get("checked") == "true":
                        return
        raise RuntimeError(f"Expected journey destination or selection {label!r}")

    def snapshot(name: str) -> None:
        path = args.output.parent / f"{args.label}-{name}.png"
        path.write_bytes(adb("exec-out", "screencap", "-p", binary=True))

    def sample(name: str, action, settle: float = 4) -> None:
        require_foreground()
        adb("shell", "dumpsys", "gfxinfo", PACKAGE, "reset")
        start_ns = int(float(adb("shell", "cat", "/proc/uptime").split()[0]) * 1_000_000_000)
        action()
        time.sleep(settle)
        entry = {"start_uptime_ns": start_ns, "timing": frames(name == "home_idle"), "memory": memory()}
        require_foreground()
        if name == "open_companions":
            expect_screen("Make it yours")
        elif name in ("select_cat", "select_doll"):
            expect_screen("Cat" if name == "select_cat" else "Doll", selected=True)
        elif name == "open_wardrobe":
            expect_screen("Hair")
        result["journeys"].setdefault(name, []).append(entry)
        save()
        p95 = entry["timing"]["p95_ms"]
        timing = f"{p95:.2f} ms" if p95 is not None else "no frames"
        print(f"{name}: p95={timing}, PSS={entry['memory']['TOTAL PSS KiB']} KiB", flush=True)

    adb("shell", "pm", "clear", PACKAGE)
    adb("shell", "am", "start", "-W", "-n", ACTIVITY)
    time.sleep(8)  # Exclude the first-launch fixture/intro from repeated startup samples.
    require_foreground()
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", "cmd", "package", "compile", "-m", "speed", "-f", PACKAGE)
    for index in range(7):
        adb("shell", "am", "force-stop", PACKAGE)
        launched = adb("shell", "am", "start", "-W", "-n", ACTIVITY)
        match = re.search(r"TotalTime:\s+(\d+)", launched)
        if not match or "Status: ok" not in launched:
            raise RuntimeError(launched)
        result["startup_ms"].append(int(match.group(1)))
        save()
        print(f"Startup {index + 1}: {match.group(1)} ms", flush=True)
        time.sleep(4)
        require_foreground()
    sample("home_idle", lambda: None, 6)
    snapshot("home")

    # Coordinates are checked against the captured release UI at the stated display settings.
    for _ in range(3):
        expect_screen("Clocklings")
        sample("open_companions", lambda: tap(285, 341), 5)
        tap(105, 150)
        time.sleep(2)
    tap(285, 341)
    time.sleep(4)
    snapshot("companions")
    for _ in range(3):
        sample("select_cat", lambda: tap(235, 1465), 3)
        sample("select_doll", lambda: tap(100, 1465), 3)
    for _ in range(3):
        expect_screen("Doll", selected=True)
        sample("open_wardrobe", lambda: tap(540, 1660), 5)
        snapshot("wardrobe")
        tap(105, 150)
        time.sleep(2)
    result["startup_median_ms"] = statistics.median(result["startup_ms"])
    save()
    print(f"Completed {args.label}: median startup {result['startup_median_ms']} ms", flush=True)


if __name__ == "__main__":
    main()
