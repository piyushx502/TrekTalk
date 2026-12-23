#!/usr/bin/env bash
# Stops a release whose values are missing or wrong. It shows only the names of the values, never what they hold.
set -euo pipefail
problems=0

stop() {
  echo "::error::$1"
  problems=1
}

for name in SUPABASE_URL SUPABASE_PUBLISHABLE_KEY; do
  value=${!name:-}
  if [ -z "$value" ]; then
    stop "The secret $name is missing. Without it the app would have no squads. See docs/google-play.md."
  elif [[ "$value" == *[[:space:]\"\\\$]* ]]; then
    stop "The secret $name holds a space, line break, quotation mark, backslash or dollar sign. Enter it again."
  fi
done

url=${SUPABASE_URL:-}
if [ -n "$url" ] && [[ "$url" != https://* ]]; then
  stop "The secret SUPABASE_URL must begin with https://"
fi

# Everybody can read the key in the app, so the secret key of Supabase must never get there.
key=${SUPABASE_PUBLISHABLE_KEY:-}
secret=false
if [[ "$key" == sb_secret_* ]]; then secret=true; fi
if [[ "$key" == eyJ*.*.* ]]; then # The older kind of key says inside what it is.
  middle=$(cut -d. -f2 <<< "$key" | tr -d '\n' | tr '_-' '/+')
  while (( ${#middle} % 4 )); do middle+="="; done
  if base64 -d <<< "$middle" 2> /dev/null | grep -c service_role > /dev/null; then secret=true; fi
fi
if [ "$secret" = true ]; then
  stop "SUPABASE_PUBLISHABLE_KEY holds the secret key. Use the publishable one, and replace the secret key in Supabase."
fi

signing=(SIGNING_KEYSTORE_BASE64 SIGNING_STORE_PASSWORD SIGNING_KEY_ALIAS SIGNING_KEY_PASSWORD)
missing=()
for name in "${signing[@]}"; do
  if [ -z "${!name:-}" ]; then missing+=("$name"); fi
done
if [ "${#missing[@]}" = "${#signing[@]}" ]; then
  echo "::warning::There is no signing key, so the files will not be signed and cannot be installed."
elif [ "${#missing[@]}" -gt 0 ]; then
  stop "Signing needs all four secrets. Missing: ${missing[*]}"
fi

exit "$problems"
