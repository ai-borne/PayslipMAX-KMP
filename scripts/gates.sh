#!/bin/sh
# The one place that says what each gate runs. CI (.github/workflows/ci.yml) and both git hooks call it.
# Usage: scripts/gates.sh <gate> [extra Gradle arguments]
cd "$(dirname "$0")/.." || exit 1

. scripts/gate_env.sh

gate=$1
[ $# -gt 0 ] && shift

PLACEHOLDER_MODEL="-PallowPlaceholderGemmaModel=true"
NO_IOS_TESTS="-x iosX64Test -x iosSimulatorArm64Test"
# `lint` plus `unit-debug` plus `unit-release` is exactly `check`. A task newly added to `check` lands in `lint`.
NO_UNIT_TESTS="-x testDebugUnitTest -x testReleaseUnitTest"

case "$gate" in
    tool-tests) python3 -m unittest discover -s scripts/tests ;;
    audit) python3 scripts/check_tech_debt_limits.py --strict ;;
    schema) python3 scripts/check_schema_immutability.py ;;
    guide) python3 docs/Plan/rule_cards/tools/refresh.py --check --allow-no-sources ;;
    ktlint) ./gradlew ktlintCheck "$@" ;;
    check) ./gradlew check $NO_IOS_TESTS "$@" ;;
    lint) ./gradlew check $NO_IOS_TESTS $NO_UNIT_TESTS "$@" ;;
    unit-debug) ./gradlew testDebugUnitTest "$@" ;;
    unit-release) ./gradlew testReleaseUnitTest "$@" ;;
    unit-shared-debug) ./gradlew :shared:testDebugUnitTest "$@" ;;
    unit-compose-debug) ./gradlew :composeApp:testDebugUnitTest "$@" ;;
    # assembleRelease, not just the R8 task: the Guide bundle is an asset, which only lands in the APK.
    assemble-release) ./gradlew :composeApp:assembleRelease $PLACEHOLDER_MODEL "$@" ;;
    check-release) python3 scripts/check_r8_guide.py && python3 scripts/check_merged_manifest.py ;;
    ios-link) ./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64 "$@" ;;
    # The iOS tests assert timings, so nothing may run beside them: build every test program first, then one task at a time.
    # --max-workers=1, not --no-parallel: with the configuration cache, Gradle still runs tasks side by side.
    ios-test)
        ./gradlew linkDebugTestIosSimulatorArm64 "$@" &&
            ./gradlew iosSimulatorArm64Test "$@" --max-workers=1 ;;
    ios-test-all)
        ./gradlew linkDebugTestIosX64 linkDebugTestIosSimulatorArm64 "$@" &&
            ./gradlew iosX64Test iosSimulatorArm64Test "$@" --max-workers=1 ;;
    *)
        echo "Unknown gate: '$gate' (see scripts/gates.sh)" >&2
        exit 2
        ;;
esac
