#!/usr/bin/env bash
set -euo pipefail
log="$(mktemp)"
trap 'rm -f -- "$log"' EXIT
mode="$1"
apk="$2"
rc=0
bash verification/calendar/rotation.sh "$apk" >"$log" 2>&1 || rc=$?
cat "$log"
grep -Fq 'Guest isolation after smoke: verified first-rule IPv4/IPv6 non-loopback OUTPUT reject' "$log"
case "$mode" in
  RED)
    test "$rc" -eq 1
    grep -Fxq 'AssertionError: Results calendar switched back to list after Android recreation' "$log"
    echo 'LOTTE_CALENDAR_EXPECTED_BASELINE_RED'
    ;;
  GREEN)
    test "$rc" -eq 0
    grep -Fq 'LOTTE_RESULTS_CALENDAR_ROTATION_PASS' "$log"
    ;;
  *) exit 2 ;;
esac
