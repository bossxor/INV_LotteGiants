#!/usr/bin/env bash
set -euo pipefail
mode="${1:?control or candidate}"
apk="${2:?APK}"
case "$mode" in control) rounds=1;; candidate) rounds=2;; *) exit 2;; esac
first=1
if [[ -n "${3:-}" ]]; then
  [[ "$mode" == candidate && "$3" =~ ^[12]$ ]] || exit 2
  first="$3"; rounds="$3"
fi
for ((round=first;round<=rounds;round++)); do
  export JIP_PASS="$mode-$round"
  log=$(mktemp); rc=0
  bash "$(dirname "$0")/compact.sh" "$apk" >"$log" 2>&1 || rc=$?
  cat "$log"
  grep -Fq 'Guest isolation after smoke: verified first-rule IPv4/IPv6 non-loopback OUTPUT reject' "$log"
  if [[ "$mode" == control ]]; then
    test "$rc" -eq 1
    grep -Fxq 'AssertionError: Calendar agenda retry unreachable after scrolling month' "$log"
    echo "CONTROL_CALENDAR_AGENDA_UNREACHABLE"
  else
    test "$rc" -eq 0
    grep -Fxq 'CALENDAR_COMPACT_AGENDA_RETRY_VISIBLE_AND_TAPPED' "$log"
    grep -Fxq 'CALENDAR_COMPACT_SCROLL_ROUNDTRIP' "$log"
    echo "COMPACT_CALENDAR_PASS=$round"
  fi
done
