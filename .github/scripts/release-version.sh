#!/usr/bin/env bash
# Prints the version of the app, but only if it is the wanted one: release-version.sh 0.8.0 app/build.gradle.kts
set -euo pipefail
wanted=${1#v}
file=$2

found=$(sed -nE 's/^[[:space:]]*versionName = "([^"]*)".*$/\1/p' "$file")
if [[ ! "$found" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "::error::No version such as 0.8.0 was found in $file." >&2
  exit 1
fi
if [ "$wanted" != "$found" ]; then
  # The wanted version is free text, so only the version from the file is shown.
  echo "::error::The requested version is not the version of the app, which is $found." >&2
  exit 1
fi
echo "$found"
