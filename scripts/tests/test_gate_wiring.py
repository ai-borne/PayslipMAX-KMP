"""CI and the git hooks share scripts/gates.sh (plan 17 P1c). These fail if the pre-push order, a gate or the CI cache rule is broken."""

import os
import re
import unittest

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))


def read(*parts):
    with open(os.path.join(ROOT, *parts), encoding="utf-8") as fh:
        return fh.read()


UNIT_TASKS = {"unit-debug": "testDebugUnitTest", "unit-release": "testReleaseUnitTest"}


def gate_body(name):
    gates = read("scripts", "gates.sh")
    start = gates.index(f"    {name})")
    return gates[start : gates.index(";;", start)]


class CheckIsSplitWithoutLossTest(unittest.TestCase):
    """CI runs `check` as `lint` plus the two unit gates: everything `lint` leaves out must be run by another gate."""

    def test_lint_is_check_without_exactly_the_tasks_the_unit_gates_run(self):
        excluded = re.search(r'^NO_UNIT_TESTS="(.*)"$', read("scripts", "gates.sh"), re.M).group(1)
        self.assertEqual(excluded.split(), [word for task in UNIT_TASKS.values() for word in ("-x", task)])
        self.assertIn("./gradlew check $NO_IOS_TESTS $NO_UNIT_TESTS", gate_body("lint"))
        for gate, task in UNIT_TASKS.items():
            self.assertIn(f"./gradlew {task} ", gate_body(gate))

    def test_ci_runs_each_gate(self):
        ci = read(".github", "workflows", "ci.yml")
        for gate in ("tool-tests", "audit", "schema", "guide", "lint", "unit-debug", "unit-release",
                     "assemble-release", "check-release", "ios-link", "ios-test"):
            self.assertRegex(ci, rf"(?m)^        run: scripts/gates\.sh {gate}( -q)?$", gate)


class PrePushTest(unittest.TestCase):
    def setUp(self):
        self.push = read("scripts", "git-pre-push.sh")

    def test_the_secret_scan_reads_the_pushed_refs_before_anything_can_swallow_them(self):
        read_refs = self.push.index("\nrefs=$(cat)\n")
        self.assertLess(read_refs, self.push.index('"$GATES"'))
        scan = self.push.index("while read -r local_ref")
        for later in ('"$GATES"', "xcodebuild test", "smoke_device.sh\")", "scripts/run_guide_minified_smoke.sh\n        if"):
            self.assertLess(scan, self.push.index(later), later)

    def test_a_documents_only_push_still_scans_for_secrets_and_runs_the_quick_checks(self):
        early_exit = self.push.index('= "docs-only" ]; then')
        for before in ("gitleaks detect", '"$GATES" schema', '"$GATES" guide'):
            self.assertLess(self.push.index(before), early_exit, before)
        self.assertLess(early_exit, self.push.index('"$GATES" check -q'))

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
