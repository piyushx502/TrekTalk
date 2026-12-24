#!/usr/bin/env bash
# Signs the finished files if there is a key, and names them so that nobody confuses signed and unsigned ones:
# sign-release.sh 0.8.0 folder-with-the-build folder-for-the-result
# Gradle never sees the key, so no build tool or library can take it, and local builds work as before.
set -euo pipefail
version=$1
from=$2
to=$3
mkdir -p "$to"

if [ -n "${SIGNING_KEYSTORE_BASE64:-}" ]; then
  build_tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -name '[0-9]*' | sort -V | tail -n 1)
  folder=$(mktemp -d)
  trap 'rm -rf "$folder"' EXIT
  key="$folder/release.jks"
  (umask 077 && base64 -d <<< "$SIGNING_KEYSTORE_BASE64" > "$key")

  apk="$to/TrekTalk-$version.apk"
  "$build_tools/apksigner" sign --ks "$key" --ks-key-alias "$SIGNING_KEY_ALIAS" --ks-pass env:SIGNING_STORE_PASSWORD \
    --key-pass env:SIGNING_KEY_PASSWORD --v4-signing-enabled false --out "$apk" "$from/app-release-unsigned.apk"
  "$build_tools/apksigner" verify "$apk"

  bundle="$to/TrekTalk-$version.aab"
  jarsigner -keystore "$key" -storepass:env SIGNING_STORE_PASSWORD -keypass:env SIGNING_KEY_PASSWORD \
    -sigalg SHA256withRSA -digestalg SHA-256 -signedjar "$bundle" "$from/app-release.aab" "$SIGNING_KEY_ALIAS" > /dev/null
  # "jarsigner -verify" also succeeds for a file without a signature, so its text decides.
  jarsigner -verify "$bundle" | grep -c '^jar verified' > /dev/null
  note="These files are signed."
else
  cp "$from/app-release-unsigned.apk" "$to/TrekTalk-$version-UNSIGNED-not-installable.apk"
  cp "$from/app-release.aab" "$to/TrekTalk-$version-UNSIGNED-not-for-Google-Play.aab"
  note="**These files are not signed.** They cannot be installed or uploaded to Google Play. They only show that the \
release can be built."
fi
# Needed to read a crash report, because shrinking replaces the names in the code.
gzip -c "$from/mapping.txt" > "$to/TrekTalk-$version-mapping.txt.gz"
(cd "$to" && sha256sum -- TrekTalk-"$version"* > SHA256SUMS.txt)

cat > "$to/NOTES.md" << EOF
TrekTalk $version

$note

- The \`.apk\` file is for phones, the \`.aab\` file for Google Play.
- **Never uninstall TrekTalk to install this version: that deletes all treks.** Phones with a test version have a \
different signature, so Android refuses the update. Export the treks first.
- \`SHA256SUMS.txt\` lets you check that a download is complete.
- The automatic checks passed. That does not replace the tests in \`docs/phone-tests.md\`.
EOF
