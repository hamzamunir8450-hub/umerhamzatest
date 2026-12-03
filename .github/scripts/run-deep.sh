#!/usr/bin/env bash
# Picks the test list: .github/deep-run.txt first line, or the phone's full plan if it says "full".
L=$(head -1 .github/deep-run.txt 2>/dev/null | tr -d '\r')
[ -n "${ONLY:-}" ] && L="$ONLY"
P=$(sed -n 2p .github/deep-run.txt 2>/dev/null | tr -d '\r')
[ -n "${ONLY:-}" ] && P="${ONLY_PHONES:-}"
if [ -n "$P" ] && [[ " $P " != *" $PHONE "* ]]; then echo "skipped on $PHONE"; exit 0; fi
if [ -z "$L" ] || [ "$L" = full ]; then L="$1"; fi
echo "Tests on this phone: $L"
bash .github/scripts/deep-tests.sh "$L"
