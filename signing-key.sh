#!/usr/bin/env bash
# Od tajne BASHGRAM_KEY (64 znaka) i javnog certifikata app/cert.pem pravi kljuc za potpisivanje.
set -euo pipefail
umask 077
key=$(printf %s "${BASHGRAM_KEY:-}" | tr -d '[:space:]' | tr 'A-F' 'a-f')
if ! [[ $key =~ ^[0-9a-f]{64}$ ]]; then
  echo "::error::Tajna BASHGRAM_KEY nedostaje ili nema 64 znaka (Settings > Secrets and variables > Actions)."
  exit 1
fi
out=$1
pass=$(openssl rand -hex 16)
echo "::add-mask::$pass"
der=$(printf '30310201010420%sa00a06082a8648ce3d030107' "$key" | sed 's/../\\x&/g')
printf "$der" | openssl pkey -inform DER -out "$out.pem"
if ! openssl pkcs12 -export -inkey "$out.pem" -in app/cert.pem -name bashgram -passout "pass:$pass" -out "$out"; then
  echo "::error::BASHGRAM_KEY ne odgovara certifikatu app/cert.pem."
  exit 1
fi
rm -f "$out.pem"
{ echo "BASHGRAM_KEYSTORE=$out"; echo "BASHGRAM_PASSWORD=$pass"; } >> "$GITHUB_ENV"
