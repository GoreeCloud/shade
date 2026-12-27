# SPDX-License-Identifier: Apache-2.0
import re
import unittest

from check_apk import LIST, P, PACKAGE, problems

LISTED = set(re.findall(r'<permission name="([^"]+)"', LIST.read_text(encoding="utf-8")))
A = "        A: http://schemas.android.com/apk/res/android:"


def tree(permissions=(), door="", application=""):
    lines = ["E: manifest (line=1)", f'  A: package="{PACKAGE}" (Raw: "{PACKAGE}")']
    for name in sorted(LISTED | set(permissions)):
        lines += ["    E: uses-permission (line=2)", f'{A}name(0x01010003)="{name}" (Raw: "{name}")']
    lines += ["    E: application (line=3)", f"{A}usesCleartextTraffic(0x010104ec)=false", f"{A}allowBackup(0x01010280)=false", application, door]
    return "\n".join(lines)


def service(name, permission):
    return "\n".join(["      E: service (line=4)", f'{A}name(0x01010003)="{name}"', f'{A}permission(0x01010006)="{permission}"', f"{A}exported(0x01010010)=true"])


class Check(unittest.TestCase):
    def test_a_good_file(self):
        self.assertEqual(problems(tree(door=service(PACKAGE + ".ShadeService", P + "BIND_ACCESSIBILITY_SERVICE")), LISTED), [])

    def test_internet_is_refused(self):
        self.assertIn("Permission that Shade must not have: android.permission.INTERNET", problems(tree([P + "INTERNET"]), LISTED))

    def test_test_parts_are_refused_in_a_release(self):
        door = service(PACKAGE + ".Samples", P + "DUMP")
        self.assertEqual(problems(tree(door=door), LISTED), [f"Other apps can open {PACKAGE}.Samples"])
        self.assertEqual(problems(tree(door=door, application=f"{A}debuggable(0x0101000f)=true"), LISTED), [])

    def test_a_door_without_its_guard_is_refused(self):
        self.assertEqual(problems(tree(door=service(PACKAGE + ".NotificationReader", "none")), LISTED), [f"The protection of {PACKAGE}.NotificationReader changed"])

    def test_the_system_list_must_fit(self):
        self.assertIn(f"Listed for the system but not asked for: {P}REBOOT", problems(tree(), LISTED | {P + "REBOOT"}))
        self.assertIn("Without STATUS_BAR in the system list two shades would open", problems(tree(), LISTED - {P + "STATUS_BAR"}))


if __name__ == "__main__":
    unittest.main()
