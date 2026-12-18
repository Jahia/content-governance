#!/usr/bin/env bash
# Checks the contract of the active issue store: posts dev/store-contract.groovy to the provisioning API of a
# Jahia, which runs it, and prints one PASS, FAIL, SKIP, XFAIL (known defect) or XPASS (defect gone) line per check.
# Exits 1 when a check fails or a known defect is gone.
#
#   dev/store-contract.sh <base-url>    JAHIA_USER and JAHIA_PASSWORD override root / root1234
set -euo pipefail

BASE="${1:?usage: dev/store-contract.sh <base-url>}"
BASE="${BASE%/}"
SCRIPT="$(cd "$(dirname "$0")" && pwd)/store-contract.groovy"

answer=$(printf '[{"executeScript": "store-contract.groovy"}]' \
    | curl -sS -u "${JAHIA_USER:-root}:${JAHIA_PASSWORD:-root1234}" -H "Origin: $BASE" \
        -F 'script=@-;type=application/json' -F "file=@$SCRIPT;type=text/plain" "$BASE/modules/api/provisioning")
result=$(jq -r '.[0] // empty' <<<"$answer" 2>/dev/null || true)
case "$result" in
    PASS* | FAIL* | SKIP* | XFAIL* | XPASS*) echo "$result" ;;
    *) echo "The contract did not run: $answer" >&2; exit 1 ;;
esac
if grep -qE "^(FAIL|XPASS) " <<<"$result"; then
    exit 1
fi
