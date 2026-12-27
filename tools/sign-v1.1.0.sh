#!/usr/bin/env bash
# Run in the original signing environment. The private folder stays outside the checkout.
set -euo pipefail
umask 077
private=${1:?Pass the directory containing droptv.p12 and password.txt}
unsigned=${2:?Pass the unsigned v1.1.0 release APK}
root=$(cd "$(dirname "$0")/.." && pwd)
out=DropTV-v1.1.0.apk
test -r "$private/droptv.p12" && test -r "$private/password.txt" && test -r "$unsigned" || exit 1
if [[ -e "$out" || -e "$out.sha256" ]]; then
    echo 'Use a clean output directory.' >&2
    exit 1
fi
work=$(mktemp -d .droptv-sign.XXXXXXXX)
trap 'rm -f "$work/app.apk" "$work/aligned.apk"; rmdir "$work"' EXIT
zipalign -f -p 4 "$unsigned" "$work/aligned.apk"
apksigner sign --ks "$private/droptv.p12" --ks-type PKCS12 --ks-key-alias droptv \
    --ks-pass "file:$private/password.txt" --key-pass "file:$private/password.txt" \
    --v4-signing-enabled false --out "$work/app.apk" "$work/aligned.apk"
bash "$root/tools/verify-update.sh" "$work/app.apk" 1.1.0 2
mv "$work/app.apk" "$out"
sha256sum "$out" > "$out.sha256"
sha256sum -c "$out.sha256"
