#!/bin/sh

# Exhaustive safety net, run once per push (not per commit): full Android+common matrix (both
# build variants, full corpus regression, lint, ktlint, checkFileSizes), the Claim Guide data tools
# and R8 gate (release APK + scripts/check_r8_guide.py, and the minifiedTest smoke
# when an Android emulator is running), the full iOS unit test
# suite (incl. ParserUtilsIosPerfTest's Native timing assertions), the native Swift XCTest suite
# (iosApp/PayslipMaxTests — nav bridge, byte marshaling, auth retry, Gemma engine cache; see
# docs/Plan/07_iOS_Native_Test_Coverage_Gap.md), a Room schema immutability check, and a gitleaks
# scan over the actual commit range being pushed. No staged-file gating — by push time the cost of
# a full run is worth paying once, unlike pre-commit's fast/scoped checks.
# What each gate runs is in scripts/gates.sh, shared with CI and pre-commit.
#
# Order: the quick checks first, so they fail fast. The pushed refs are read from stdin before anything else runs, because
# a later command (`adb shell`, in the device smoke) would swallow them, leaving nothing to scan.
# A documents-only push (scripts/push_scope.sh) stops after the quick checks. CI still runs everything on the pull request.
# The iOS tests run on their own, after everything heavy, because they assert timings.
#
# git invokes this with no args; it supplies "<local ref> <local sha1> <remote ref> <remote sha1>"
# lines on stdin, one per ref being pushed.

GATES="$(git rev-parse --show-toplevel)/scripts/gates.sh"
. "$(git rev-parse --show-toplevel)/scripts/gate_env.sh"
zero="0000000000000000000000000000000000000000"
start_time=$(date +%s)
refs=$(cat)

stage() {
    echo ""
    echo "$1"
    stage_start=$(date +%s)
}
stage_done() {
    echo "   ✅ done in $(($(date +%s) - stage_start))s"
}

echo "🚦 Running exhaustive pre-push checks..."

stage "1/7 🔒 Scanning pushed commit range for secrets (gitleaks)..."
if command -v gitleaks >/dev/null 2>&1; then
    while read -r local_ref local_sha remote_ref remote_sha; do
        if [ -z "$local_sha" ] || [ "$local_sha" = "$zero" ]; then
            # Deleting a ref — nothing to scan
            continue
        fi

        if [ "$remote_sha" = "$zero" ]; then
            # New ref on the remote — no prior remote sha to diff from, scan full history
            # reachable from local_sha instead of a range.
            range="$local_sha"
        else
            range="$remote_sha..$local_sha"
        fi

        gitleaks detect --config .gitleaks.toml --log-opts="$range" --no-banner
        if [ $? -ne 0 ]; then
            echo "❌ Push rejected: gitleaks found a potential secret in commit range $range."
            exit 1
        fi
    done <<REFS
$refs
REFS
    stage_done
else
    echo "   ⚠️  gitleaks not installed — skipping local secret scan (CI will still catch it). Install: brew install gitleaks"
fi

stage "2/7 🔐 Room schema immutability and 📚 Claim Guide data tools..."
"$GATES" schema
if [ $? -ne 0 ]; then
    echo "❌ Push rejected: a shipped Room schema JSON was modified or deleted."
    exit 1
fi
"$GATES" guide 2>&1
if [ $? -ne 0 ]; then
    echo "❌ Push rejected: rule-card data checks failed (run docs/Plan/rule_cards/tools/refresh.py and commit the result)."
    exit 1
fi
stage_done

if [ "$(echo "$refs" | "$(git rev-parse --show-toplevel)/scripts/push_scope.sh")" = "docs-only" ]; then
    echo ""
    echo "📄 Only documents changed: check, release build, iOS tests, Swift tests and the smoke are NOT run."
    echo "✅ Documents-only pre-push checks passed in $(($(date +%s) - start_time))s."
    exit 0
fi

# Keep these two as separate Gradle runs: R8 running beside lint or the iOS linker runs out of memory (plan 17 P1c).
stage "3/7 🤖 Full Android + common gate (check)..."
"$GATES" check -q 2>&1
if [ $? -ne 0 ]; then
    echo "❌ Push rejected: Android/common check failed (debug+release variants, corpus regression, lint, ktlint, checkFileSizes)."
    exit 1
fi
stage_done

stage "4/7 🧩 Release build + Claim Guide R8 gate + release manifest..."
"$GATES" assemble-release -q 2>&1 && "$GATES" check-release
if [ $? -ne 0 ]; then
    echo "❌ Push rejected: release build failed, R8 removed a Guide model or changed the bundle, or the release manifest differs from scripts/merged_manifest_baseline.json."
    exit 1
fi
stage_done

stage "5/7 🍎 Full iOS unit test suite..."
"$GATES" ios-test-all -q 2>&1
if [ $? -ne 0 ]; then
    echo "❌ Push rejected: iOS unit tests failed (incl. ParserUtilsIosPerfTest timing assertions)."
    exit 1
fi
stage_done

stage "6/7 📱 Native iOS XCTest suite (PayslipMaxTests)..."
SIM_ID=$(xcrun simctl list devices available | grep -m1 -E '^ *iPhone .*\(' | grep -oE '[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}')
if [ -z "$SIM_ID" ]; then
    echo "❌ Push rejected: no available iPhone simulator found (xcrun simctl list devices available)."
    exit 1
fi
xcodebuild test -project iosApp/iosApp.xcodeproj -scheme iosApp -destination "id=$SIM_ID" -only-testing:PayslipMaxTests -quiet
if [ $? -ne 0 ]; then
    echo "❌ Push rejected: native iOS XCTest suite failed (PayslipMaxTests)."
    exit 1
fi
stage_done

# R8 Check 2 needs a device (owner decision 2026-10-07: no CI emulator). Runs only on an emulator: see smoke_device.sh.
stage "7/7 🧩 Minified smoke on an Android emulator..."
device=$("$(git rev-parse --show-toplevel)/scripts/smoke_device.sh")
case "$device" in
    emulator-*)
        ANDROID_SERIAL="$device" scripts/run_guide_minified_smoke.sh
        if [ $? -ne 0 ]; then
            echo "❌ Push rejected: the minified Guide smoke failed on $device (see output above)."
            exit 1
        fi
        stage_done
        ;;
    phone-only)
        echo "   ⚠️  Only a phone is attached: minified Guide smoke NOT run (it never installs over your app). Start an emulator and run scripts/run_guide_minified_smoke.sh at phase exit."
        ;;
    *)
        echo "   ⚠️  No emulator running: minified Guide smoke skipped (run scripts/run_guide_minified_smoke.sh on one at phase exit)."
        ;;
esac

echo ""
echo "✅ All pre-push checks passed in $(($(date +%s) - start_time))s."
exit 0
