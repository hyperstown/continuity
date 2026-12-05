#!/usr/bin/env bash
set -euo pipefail

: "${APK_KS:?Missing base64 release keystore}"
: "${APK_KS_ALIAS:?Missing release key alias}"
: "${APK_KS_PASS:?Missing release key password}"
umask 077
key_dir=$(mktemp -d)
trap 'rm -rf -- "$key_dir"' EXIT
printf '%s' "$APK_KS" | base64 -d > "$key_dir/key"
apksigner sign --ks "$key_dir/key" --ks-pass env:APK_KS_PASS --ks-key-alias "$APK_KS_ALIAS" \
    --v4-signing-enabled false --out "$1" "$2"
apksigner verify --min-sdk-version 23 "$1"
