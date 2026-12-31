#!/bin/sh
# Which device the pre-push hook may run the minified smoke on. Prints an emulator's serial, "phone-only" or "none".
# Only an emulator: the smoke installs a test build, which must never go over the real app on a phone (owner decision, plan 17 P1c).
ready=$(adb devices 2>/dev/null </dev/null | awk '$2 == "device" { print $1 }')
emulator=$(echo "$ready" | grep -m1 '^emulator-')
if [ -n "$emulator" ]; then
    echo "$emulator"
elif [ -n "$ready" ]; then
    echo "phone-only"
else
    echo "none"
fi
