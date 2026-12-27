#!/usr/bin/env bash
# Check the public signing identity as well as the package metadata.
set -euo pipefail
apk=${1:?Pass a signed DropTV APK}
version=${2:?Pass the expected version name}
code=${3:?Pass the expected version code}
expected=ae53d86ea68a44573fb4fc120ed6a55f87f0608d028799e4c58787ea47d8c1ef
certs=$(apksigner verify --verbose --print-certs "$apk")
fingerprint=$(printf '%s\n' "$certs" | sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p')
if [[ "$fingerprint" != "$expected" ]]; then
    echo 'The APK does not have the original DropTV signer.' >&2
    exit 1
fi
metadata=$(aapt dump badging "$apk")
first_line=${metadata%%$'\n'*}
if [[ "$first_line" != "package: name='dev.droptv' versionCode='$code' versionName='$version'"* ]]; then
    echo 'Unexpected package ID or version.' >&2
    exit 1
fi
printf '%s\nSigner SHA-256 %s\n' "$first_line" "$fingerprint"
