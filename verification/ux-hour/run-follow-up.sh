#!/usr/bin/env bash
set -euo pipefail
mode="$1"
apk="$2"
case "$mode" in RED|GREEN) ;; *) exit 2;; esac
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
bash verification/ux-hour/regular.sh "$apk"
run_scenario() {
  local script="$1" expected="$2" pass="$3"
  local log="$work/$script.txt"
  local status=0
  bash "verification/ux-hour/$script.sh" "$apk" >"$log" 2>&1 || status=$?
  cat "$log"
  grep -Fq 'Guest isolation after smoke: verified first-rule IPv4/IPv6 non-loopback OUTPUT reject' "$log"
  if [[ "$mode" = RED ]]; then
    if [[ "$status" -ne 1 ]] || ! grep -Fxq "AssertionError: $expected" "$log"; then
      echo "Did not reproduce the specified ordinary user-flow defect: $script" >&2
      return 1
    fi
    echo "EXPECTED_BASELINE_RED: $script"
  else
    if [[ "$status" -ne 0 ]] || ! grep -Fq "$pass" "$log"; then
      echo "Did not verify the user flow: $script" >&2
      return 1
    fi
    echo "VERIFIED_CANDIDATE_GREEN: $script"
  fi
}
run_scenario team-picker 'Team picker has no scroll action in the 320dp short viewport at font scale 2' LOTTE_TEAM_PICKER_PASS
run_scenario widget-back 'Timed out: 06-one-back-reaches-live' LOTTE_HISTORICAL_TO_STANDINGS_BACK_PASS
