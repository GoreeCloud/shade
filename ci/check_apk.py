#!/usr/bin/env python3
"""Checks the finished app file, not the source: what it may do on the phone and what other apps can reach.

Usage: check_apk.py AAPT2 APK
"""
# SPDX-License-Identifier: Apache-2.0
import pathlib
import re
import subprocess
import sys

PACKAGE = "com.goreecloud.shade"
P = "android.permission."
LIST = pathlib.Path(__file__).resolve().parent.parent / "system" / f"privapp-permissions-{PACKAGE}.xml"
ALLOWED = {P + name for name in (
    "STATUS_BAR", "DUMP", "SUBSCRIBE_TO_KEYGUARD_LOCKED_STATE", "ACCESS_NETWORK_STATE", "ACCESS_WIFI_STATE", "CHANGE_WIFI_STATE", "BLUETOOTH_CONNECT", "BLUETOOTH_PRIVILEGED", "MODIFY_PHONE_STATE",
    "READ_PRIVILEGED_PHONE_STATE", "WRITE_SETTINGS", "WRITE_SECURE_SETTINGS", "MODIFY_DAY_NIGHT_MODE", "START_ACTIVITIES_FROM_BACKGROUND",
)} | {PACKAGE + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
OPEN = {
    PACKAGE + ".ShadeService": P + "BIND_ACCESSIBILITY_SERVICE",
    PACKAGE + ".NotificationReader": P + "BIND_NOTIFICATION_LISTENER_SERVICE",
    "androidx.profileinstaller.ProfileInstallReceiver": P + "DUMP",
}
ONLY_IN_TESTS = {PACKAGE + ".Samples": P + "DUMP", PACKAGE + ".SamplePage": P + "DUMP"}


def problems(tree: str, listed: set[str]) -> list[str]:
    """Reads the text form of a manifest and lists everything that breaks a rule."""
    found, parts = [], []
    for line in tree.splitlines():
        element = re.match(r"\s*E: ([\w-]+)", line)
        if element:
            parts.append((element[1], {}))
            continue
        value = re.match(r'\s*A: (?:http://schemas\.android\.com/apk/res/android:)?([\w.]+)(?:\(0x[0-9a-f]+\))?=(?:"([^"]*)"|(\S+))', line)
        if value and parts:
            parts[-1][1][value[1]] = value[2] if value[2] is not None else value[3]
    if not parts or parts[0][1].get("package") != PACKAGE:
        found.append("This is not Shade")
    test = any(kind == "application" and a.get("debuggable") == "true" for kind, a in parts)
    allowed = ALLOWED | ({P + "POST_NOTIFICATIONS"} if test else set())
    doors = OPEN | (ONLY_IN_TESTS if test else {})
    asked = {a.get("name", "") for kind, a in parts if kind.startswith("uses-permission")}
    found += [f"Permission that Shade must not have: {name}" for name in sorted(asked - allowed)]
    found += [f"Listed for the system but not asked for: {name}" for name in sorted(listed - asked)]
    if P + "STATUS_BAR" not in listed:
        found.append("Without STATUS_BAR in the system list two shades would open")
    for kind, a in parts:
        name = a.get("name", "")
        if kind in ("activity", "activity-alias", "service", "receiver", "provider") and a.get("exported") == "true":
            if name not in doors:
                found.append(f"Other apps can open {name}")
            elif a.get("permission") != doors[name]:
                found.append(f"The protection of {name} changed")
        if kind == "application" and a.get("usesCleartextTraffic") != "false":
            found.append("Plain web traffic is not switched off")
        if kind == "application" and a.get("allowBackup") != "false":
            found.append("Backups are not switched off")
    return found


def main() -> int:
    aapt2, apk = sys.argv[1:3]
    tree = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk], check=True, capture_output=True, text=True).stdout
    found = problems(tree, set(re.findall(r'<permission name="([^"]+)"', LIST.read_text(encoding="utf-8"))))
    print("\n".join(found) if found else "The app file keeps its promises: no internet permission, and nothing unexpected is open.")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
