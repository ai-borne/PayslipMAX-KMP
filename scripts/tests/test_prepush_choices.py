"""The two decisions the pre-push hook makes before running things (plan 17 P1c): which device the smoke may use."""

import os
import stat
import subprocess
import tempfile
import unittest

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))


def script(name):
    return os.path.join(ROOT, "scripts", name)


class SmokeDeviceTest(unittest.TestCase):
    """The smoke installs a test build, so it may only ever target an emulator, never a phone with real payslips."""

    def pick(self, *devices):
        with tempfile.TemporaryDirectory() as tmp:
            adb = os.path.join(tmp, "adb")
            lines = "".join(f"{serial}\\t{state}\\n" for serial, state in devices)
            with open(adb, "w", encoding="utf-8") as fh:
                fh.write(f"#!/bin/sh\nprintf 'List of devices attached\\n{lines}\\n'\n")
            os.chmod(adb, stat.S_IRWXU)
            env = dict(os.environ, PATH=tmp + os.pathsep + os.environ["PATH"])
            out = subprocess.run(["sh", script("smoke_device.sh")], env=env, check=True, capture_output=True, text=True)
        return out.stdout.strip()

    def test_a_phone_alone_is_never_chosen(self):
        self.assertEqual(self.pick(("39051FDJH00ABC", "device")), "phone-only")

    def test_the_emulator_is_chosen_even_beside_a_phone(self):
        self.assertEqual(self.pick(("39051FDJH00ABC", "device"), ("emulator-5554", "device")), "emulator-5554")

    def test_an_emulator_that_is_not_ready_is_not_chosen(self):
        self.assertEqual(self.pick(("emulator-5554", "offline")), "none")

    def test_nothing_attached(self):
        self.assertEqual(self.pick(), "none")


if __name__ == "__main__":
    unittest.main()
