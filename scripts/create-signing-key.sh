#!/usr/bin/env bash
# Creates the key that signs the releases, and gives it to GitHub Actions. To run once.
#
# Android only installs an update signed with the same key as the installed app. If the key is lost, everybody has to
# uninstall the app to get the next version: keep a copy of the folder this script creates.
#
# Needs keytool (JDK), and gh, connected to an account that administers the repository.
set -euo pipefail

repo="${1:-XavierChevalier/bose-qc35-tuner}"
folder="${2:-${HOME}/qc35-tuner-signing}"

for tool in keytool gh openssl; do
  command -v "${tool}" >/dev/null || { echo "Missing: ${tool}" >&2; exit 1; }
done
if [[ -e "${folder}" ]]; then
  echo "${folder} already exists. A new key would break the updates of installed apps." >&2
  exit 1
fi
# Also when the folder is on another computer.
if ! secrets="$(gh secret list --repo "${repo}")"; then
  echo "gh cannot read the secrets of ${repo}." >&2
  exit 1
fi
if grep -q '^SIGNING_KEYSTORE_BASE64' <<<"${secrets}"; then
  echo "${repo} already has a signing key." >&2
  exit 1
fi

umask 077
mkdir -p "${folder}"
SIGNING_PASSWORD="$(openssl rand -hex 24)"
export SIGNING_PASSWORD
printf '%s\n' "${SIGNING_PASSWORD}" >"${folder}/password.txt"
keytool -genkeypair -keystore "${folder}/release.jks" -storetype PKCS12 -storepass:env SIGNING_PASSWORD \
  -alias release -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=QC35 Tuner"

base64 <"${folder}/release.jks" | gh secret set SIGNING_KEYSTORE_BASE64 --repo "${repo}"
printf '%s' "${SIGNING_PASSWORD}" | gh secret set SIGNING_PASSWORD --repo "${repo}"

echo "Done. Keep a copy of ${folder} in a safe place, such as a password manager."
