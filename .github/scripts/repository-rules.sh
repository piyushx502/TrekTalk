#!/usr/bin/env bash
# Finds mistakes that would make the repository unsafe. Run it in the project folder.
set -euo pipefail
problems=0

report() {
  echo "::error::$1"
  problems=1
}

# A version name can be moved to other code later. A full commit number cannot.
while IFS= read -r line; do
  report "Not pinned to a full commit number: $line"
done < <(grep -rnE '^[[:space:]]*(-[[:space:]]+)?uses:' .github/workflows .github/actions |
  grep -vE 'uses:[[:space:]]+["'"'"']?(\./|[A-Za-z0-9_./-]+@[0-9a-f]{40}["'"'"']? # v[0-9])' || true)

# This trigger would give a stranger's change access to the secrets.
while IFS= read -r line; do
  report "This trigger is not allowed: $line"
done < <(grep -rnE '^[^#]*pull_request_target' .github/workflows .github/actions || true)

while IFS= read -r file; do
  report "This file may hold a secret and must not be in Git: $file"
done < <(git ls-files -- local.properties '*.jks' '*.keystore' '*.p12' '*keystore.properties' '*signing.properties' \
  '*google-services.json' '.env' '*/.env')

exit "$problems"
