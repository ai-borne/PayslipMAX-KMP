"""The two decisions the pre-push hook makes before running things (plan 17 P1c): which device the smoke may use, and whether only documents changed."""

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


class SmokeScriptGuardTest(unittest.TestCase):
    """The smoke script itself refuses a phone too: started by hand it used to install over whatever was attached."""

    def run_with(self, listed, serial=None):
        with tempfile.TemporaryDirectory() as tmp:
            calls = os.path.join(tmp, "calls")
            adb = os.path.join(tmp, "adb")
            with open(adb, "w", encoding="utf-8") as fh:
                fh.write(f"#!/bin/sh\necho \"$@\" >> '{calls}'\nprintf 'List of devices attached\\n{listed}\\tdevice\\n'\n")
            os.chmod(adb, stat.S_IRWXU)
            env = dict(os.environ, PATH=tmp + os.pathsep + os.environ["PATH"])
            env.pop("ANDROID_SERIAL", None)
            if serial:
                env["ANDROID_SERIAL"] = serial
            out = subprocess.run(["sh", script("run_guide_minified_smoke.sh")], env=env, check=False, capture_output=True, text=True, timeout=30)
            made = open(calls, encoding="utf-8").read() if os.path.exists(calls) else ""
        return out, made

    def test_a_phone_is_refused_before_anything_is_built_or_installed(self):
        for serial in (None, "39051FDJH00ABC"):
            out, calls = self.run_with("39051FDJH00ABC", serial)
            self.assertEqual(out.returncode, 1)
            self.assertIn("never on a phone", out.stdout)
            self.assertNotIn("install", calls)


class PushScopeTest(unittest.TestCase):
    """A documents-only push skips the builds and tests, so anything else, or any doubt, must say `full`."""

    ZERO = "0" * 40

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.env = dict(os.environ, GIT_AUTHOR_NAME="t", GIT_AUTHOR_EMAIL="t@t", GIT_COMMITTER_NAME="t",
                        GIT_COMMITTER_EMAIL="t@t", GIT_CONFIG_GLOBAL=os.devnull, GIT_CONFIG_NOSYSTEM="1")
        self.git("init", "-q")
        self.base = self.commit("shared/A.kt", "docs/Plan/a.md")

    def git(self, *args):
        return subprocess.run(["git", *args], cwd=self.tmp.name, env=self.env, check=True, capture_output=True, text=True).stdout.strip()

    def commit(self, *paths):
        for path in paths:
            full = os.path.join(self.tmp.name, path)
            os.makedirs(os.path.dirname(full) or self.tmp.name, exist_ok=True)
            with open(full, "a", encoding="utf-8") as fh:
                fh.write("x\n")
        self.git("add", "-A")
        self.git("commit", "-qm", "c")
        return self.git("rev-parse", "HEAD")

    def scope(self, *refs):
        stdin = "".join(f"refs/heads/x {local} refs/heads/x {remote}\n" for local, remote in refs)
        out = subprocess.run(["sh", script("push_scope.sh")], cwd=self.tmp.name, env=self.env, input=stdin,
                             check=True, capture_output=True, text=True)
        return out.stdout.strip()

    def test_documents_and_claude_md_are_documents_only(self):
        head = self.commit("docs/Plan/a.md", "docs/AI.md", "docs/Launch/deep/b.md", "CLAUDE.md")
        self.assertEqual(self.scope((head, self.base)), "docs-only")

    def test_anything_else_is_full(self):
        for path in ("shared/A.kt", "docs/Plan/rule_cards/README.md", "docs/Plan/rule_cards/tools/t.py", "docs/Plan/data.json",
                     "README.md", "shared/notes.md", "scripts/gates.sh", ".github/workflows/ci.yml"):
            before = self.git("rev-parse", "HEAD")
            head = self.commit(path, "docs/Plan/a.md")
            self.assertEqual(self.scope((head, before)), "full", path)

    def test_code_in_an_earlier_commit_of_the_push_is_full(self):
        self.commit("shared/A.kt")
        head = self.commit("docs/Plan/a.md")
        self.assertEqual(self.scope((head, self.base)), "full")

    def test_code_moved_into_docs_is_full(self):
        os.makedirs(os.path.join(self.tmp.name, "docs"), exist_ok=True)
        self.git("mv", "shared/A.kt", "docs/A.md")
        head = self.commit()
        self.assertEqual(self.scope((head, self.base)), "full")

    def test_a_new_branch_an_unknown_remote_or_a_rewrite_is_full(self):
        head = self.commit("docs/Plan/a.md")
        self.assertEqual(self.scope((head, self.ZERO)), "full")
        self.assertEqual(self.scope((head, "1" * 40)), "full")
        self.assertEqual(self.scope((self.base, head)), "full")

    def test_one_full_ref_makes_the_whole_push_full(self):
        head = self.commit("docs/Plan/a.md")
        self.assertEqual(self.scope((head, self.base), (head, self.ZERO)), "full")

    def test_no_refs_or_only_a_deletion_is_full(self):
        self.assertEqual(self.scope(), "full")
        self.assertEqual(self.scope((self.ZERO, self.base)), "full")


if __name__ == "__main__":
    unittest.main()
