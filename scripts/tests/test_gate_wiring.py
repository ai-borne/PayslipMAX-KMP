"""CI and the git hooks share scripts/gates.sh (plan 17 P1c). These fail if the pre-push order, a gate or the CI cache rule is broken."""

import os
import unittest

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))


def read(*parts):
    with open(os.path.join(ROOT, *parts), encoding="utf-8") as fh:
        return fh.read()


class PrePushTest(unittest.TestCase):
    def setUp(self):
        self.push = read("scripts", "git-pre-push.sh")

    def test_the_secret_scan_reads_the_pushed_refs_before_anything_can_swallow_them(self):
        scan = self.push.index("while read -r local_ref")
        for later in ('"$GATES"', "xcodebuild test", "adb devices", "    scripts/run_guide_minified_smoke.sh"):
            self.assertLess(scan, self.push.index(later), later)

    def test_ios_timing_tests_run_after_the_heavy_builds_and_never_beside_them(self):
        order = [self.push.index(f'"$GATES" {gate}') for gate in ("check -q", "assemble-release", "ios-test-all")]
        self.assertEqual(order, sorted(order))
        self.assertNotIn(" &\n", self.push)


class CiCacheTest(unittest.TestCase):
    def test_only_main_may_write_a_build_cache(self):
        action = read(".github", "actions", "setup-kmp", "action.yml")
        self.assertIn("cache-read-only: ${{ github.ref != 'refs/heads/main' }}", action)
        self.assertRegex(action, r"github\.ref == 'refs/heads/main'\n      uses: actions/cache@[0-9a-f]{40} ")
        self.assertRegex(action, r"github\.ref != 'refs/heads/main'\n      uses: actions/cache/restore@[0-9a-f]{40} ")


if __name__ == "__main__":
    unittest.main()
