"""CI and the git hooks share scripts/gates.sh (plan 17 P1c). These fail if the pre-push order, a gate or the CI cache rule is broken."""

import os
import re
import shutil
import stat
import subprocess
import tempfile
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


class IosGatesTest(unittest.TestCase):
    """The iOS tests assert timings. On CI's 3-processor Mac, composeApp's link beside the index PDF test took it from about 1.5 s up to
    3 s, and run #457 failed. So each iOS gate builds every test program first, then runs the tests one at a time. Runs gates.sh itself,
    with a fake gradlew that records what it was asked to do."""

    GATES = {"ios-test": ["iosSimulatorArm64"], "ios-test-all": ["iosX64", "iosSimulatorArm64"]}

    def run_gate(self, gate, *args, failing_call=0):
        with tempfile.TemporaryDirectory() as tmp:
            os.mkdir(os.path.join(tmp, "scripts"))
            for name in ("gates.sh", "gate_env.sh"):
                shutil.copy(os.path.join(ROOT, "scripts", name), os.path.join(tmp, "scripts", name))
            gradlew = os.path.join(tmp, "gradlew")
            with open(gradlew, "w", encoding="utf-8") as fh:
                fh.write(f'#!/bin/sh\necho "$*" >> calls\n[ "$(wc -l < calls)" -ne {failing_call} ] || exit 7\n')
            os.chmod(gradlew, stat.S_IRWXU)
            # CI=true keeps gate_env.sh from looking for a JDK, so this runs the same on Linux and on a Mac.
            done = subprocess.run(["sh", os.path.join(tmp, "scripts", "gates.sh"), gate, *args], env=dict(os.environ, CI="true"))
            return done.returncode, [line.split() for line in read(tmp, "calls").splitlines()]

    def test_every_test_program_is_linked_before_any_test_runs_and_tests_run_one_at_a_time(self):
        for gate, targets in self.GATES.items():
            with self.subTest(gate):
                status, calls = self.run_gate(gate)
                self.assertEqual(status, 0)
                link = [f"linkDebugTest{target[0].upper()}{target[1:]}" for target in targets]
                # --max-workers=1: one task at a time. --no-parallel is not enough once the configuration cache is on.
                self.assertEqual(calls, [link, [f"{target}Test" for target in targets] + ["--max-workers=1"]])

    def test_extra_arguments_reach_both_parts(self):
        for gate in self.GATES:
            with self.subTest(gate):
                _, calls = self.run_gate(gate, "-q")
                self.assertEqual(["-q" in call for call in calls], [True, True], calls)

    def test_a_failure_in_either_part_fails_the_gate_and_a_failed_build_runs_no_test(self):
        for gate in self.GATES:
            for part in (1, 2):
                with self.subTest(gate=gate, failing_part=part):
                    status, calls = self.run_gate(gate, failing_call=part)
                    self.assertEqual((status, len(calls)), (7, part))


class CiCacheTest(unittest.TestCase):
    def test_only_main_may_write_a_build_cache(self):
        action = read(".github", "actions", "setup-kmp", "action.yml")
        self.assertIn("cache-read-only: ${{ github.ref != 'refs/heads/main' }}", action)
        self.assertRegex(action, r"github\.ref == 'refs/heads/main'\n      uses: actions/cache@[0-9a-f]{40} ")
        self.assertRegex(action, r"github\.ref != 'refs/heads/main'\n      uses: actions/cache/restore@[0-9a-f]{40} ")
        self.assertEqual(action.count("uses: actions/cache@"), 1, "a cache step without the rule that only main writes")
        keep = read(".github", "actions", "keep-robolectric", "action.yml")
        self.assertEqual(keep.count("uses: actions/cache"), 1)
        self.assertRegex(keep, r"github\.ref == 'refs/heads/main' && steps\.held\.outputs\.key != ''\n      uses: actions/cache/save@[0-9a-f]{40} ")

    def test_the_unit_test_jobs_keep_robolectrics_android_files(self):
        """Robolectric downloads them while the tests run. On 2027-01-02 Maven Central refused (HTTP 429) and 808 tests failed on main."""
        jobs = re.split(r"(?m)^  (?=[a-z0-9-]+:$)", read(".github", "workflows", "ci.yml"))
        for gate in UNIT_TASKS:
            (job,) = [j for j in jobs if f"run: scripts/gates.sh {gate}\n" in j]
            restored = job.index("uses: ./.github/actions/setup-kmp\n        with:\n          robolectric: 'true'\n")
            self.assertLess(restored, job.index(f"run: scripts/gates.sh {gate}\n"), gate)
            self.assertLess(job.index(f"run: scripts/gates.sh {gate}\n"), job.index("uses: ./.github/actions/keep-robolectric\n"), gate)

    def test_robolectrics_files_are_saved_only_when_a_run_fetched_something_new(self):
        """Tests that Gradle takes from its cache download nothing, so a run may hold half a set. That set must be completed by a later run, not stay for good."""
        keep = read(".github", "actions", "keep-robolectric", "action.yml")
        script = re.search(r"(?s)run: \|\n(.*?)\n\n", keep).group(1)

        def key(*held, restored="", run="1"):
            with tempfile.TemporaryDirectory() as home:
                for version in held:
                    os.makedirs(os.path.join(home, ".m2/repository/org/robolectric/android-all-instrumented", version))
                out = os.path.join(home, "out")
                open(out, "w", encoding="utf-8").close()
                env = {**os.environ, "HOME": home, "GITHUB_OUTPUT": out, "RUNNER_OS": "Linux", "ROBOLECTRIC_RESTORED": restored,
                       "GITHUB_RUN_ID": run, "GITHUB_RUN_ATTEMPT": "1", "GITHUB_JOB": "unit"}
                subprocess.run(["bash", "-eo", "pipefail", "-c", script], env=env, check=True)
                with open(out, encoding="utf-8") as fh:
                    return fh.read().strip().removeprefix("key=")

        self.assertEqual(key(), "", "nothing was downloaded, so nothing may be saved")
        half, full = key("14-a"), key("13-b", "14-a")
        self.assertTrue(half.startswith("robolectric-Linux-"), "setup-kmp looks for this beginning")
        self.assertEqual(key("14-a", restored=half), "", "nothing new")
        self.assertEqual(key("14-a", "13-b", restored=full), "", "nothing new")
        # Two jobs of one run save side by side: the full set may be followed by half a set, which is then the newest.
        self.assertNotIn(key("13-b", "14-a", restored=half, run="2"), ("", full))


if __name__ == "__main__":
    unittest.main()
