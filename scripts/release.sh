#!/usr/bin/env bash
# Runs on main, once the checks have passed. Copies main to the public GitHub repository, then, when the commits deserve a
# new version, builds and signs the app, and publishes it on Gitea and on GitHub, where installed apps look for it.
#
# Needs GITEA_API, GITEA_REPOSITORY, GITEA_TOKEN, MIRROR_TOKEN (GitHub, "Contents: write" on the public repository only),
# SIGNING_KEYSTORE_BASE64, SIGNING_PASSWORD, JAVA_HOME and ANDROID_HOME. GRADLE_FLAGS is optional. Tokens never appear in a command line, that other
# jobs could read.
set -o errexit -o pipefail -o nounset

# Set to other values in tests only.
readonly MIRROR_REPOSITORY="${MIRROR_REPOSITORY:-XavierChevalier/bose-qc35-tuner}"
readonly MIRROR_URL="${MIRROR_URL:-https://github.com}"
readonly MIRROR_API="${MIRROR_API:-https://api.github.com}"
readonly MIRROR_UPLOADS="${MIRROR_UPLOADS:-https://uploads.github.com}"
readonly APK=qc35-tuner.apk

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
readonly HERE

require_secrets() {
  local name missing=()
  for name in MIRROR_TOKEN SIGNING_KEYSTORE_BASE64 SIGNING_PASSWORD; do
    [[ -n "${!name:-}" ]] || missing+=("${name}")
  done
  [[ "${#missing[@]}" -eq 0 ]] && return 0
  echo "Nothing was published. Missing in the Actions secrets of the repository: ${missing[*]}. See README.md." >&2
  return 1
}

copy_main_to_github() {
  # shellcheck disable=SC2016 # git runs it, with the token from the environment
  git -c credential.helper= -c credential.helper='!f() { echo username=x-access-token; echo "password=${MIRROR_TOKEN}"; }; f' \
    push "${MIRROR_URL}/${MIRROR_REPOSITORY}.git" HEAD:refs/heads/main
}

# The app, signed. Usage: build <version>
build() {
  (
    SIGNING_KEYSTORE="${WORK}/release.jks"
    base64 --decode <<<"${SIGNING_KEYSTORE_BASE64}" >"${SIGNING_KEYSTORE}"
    export SIGNING_KEYSTORE SIGNING_PASSWORD APP_VERSION="$1"
    # On its own, with nothing kept from another run: the key must not end up in a cache.
    read -ra flags <<<"${GRADLE_FLAGS:-}"
    "${HERE}/../gradlew" -p "${HERE}/.." "${flags[@]}" --no-configuration-cache --no-build-cache :app:assembleRelease
  )
  cp -- "${HERE}/../app/build/outputs/apk/release/app-release.apk" "${WORK}/${APK}"
}

# Usage: check <version>
check() {
  local tools badging
  tools="$(find "${ANDROID_HOME}/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -n 1)"
  # A script that looks for java there.
  PATH="${JAVA_HOME}/bin:${PATH}" "${tools}/apksigner" verify --print-certs "${WORK}/${APK}"
  badging="$("${tools}/aapt2" dump badging "${WORK}/${APK}")"
  grep -F "versionName='$1'" <<<"${badging}" >/dev/null || {
    echo "The app does not have version $1" >&2
    return 1
  }
}

# Usage: api <token> <curl options>...
api() {
  local -r token="$1"
  shift
  curl --silent --show-error --fail-with-body --max-time 300 \
    --config <(printf 'header = "Authorization: token %s"\n' "${token}") "$@"
}

notes() {
  local tag
  tag="$(git describe --tags --abbrev=0 --match 'v[0-9]*' HEAD 2>/dev/null || true)"
  git log --no-merges --format='- %s' "${tag:+${tag}..}HEAD" | grep -E '^- (feat|fix|perf)(\(.*\))?!?: ' || true
}

# A draft until the app is attached: nobody sees a release without it. A release that is already there is left alone, so
# that a failed job can run again.
# Usage: publish <api> <address for uploads> <repository> <token> <version>
publish() {
  local -r releases="$1/repos/$3/releases" uploads="$2/repos/$3/releases" token="$4" tag="v$5"
  local release
  if api "${token}" --output /dev/null "${releases}/tags/${tag}" 2>/dev/null; then
    echo "${tag} is already on $1"
    return 0
  fi
  release="$(jq -n --arg tag "${tag}" --arg commit "$(git rev-parse HEAD)" --rawfile notes "${WORK}/notes.md" \
    '{tag_name: $tag, target_commitish: $commit, name: $tag, body: $notes, draft: true}' |
    api "${token}" --header 'Content-Type: application/json' --data @- "${releases}" | jq -r .id)"
  api "${token}" --output /dev/null --header 'Content-Type: application/octet-stream' \
    --data-binary "@${WORK}/${APK}" "${uploads}/${release}/assets?name=${APK}"
  api "${token}" --request PATCH --header 'Content-Type: application/json' --data '{"draft": false}' \
    "${releases}/${release}" | jq -r '"published: \(.html_url)"'
}

main() {
  local version
  require_secrets
  copy_main_to_github
  version="$("${HERE}/next-version.sh")"
  if [[ -z "${version}" ]]; then
    echo "Nothing to release."
    return 0
  fi
  echo "Releasing ${version}"
  WORK="$(mktemp -d)"
  readonly WORK
  trap 'rm -rf -- "${WORK}"' EXIT
  notes >"${WORK}/notes.md"
  build "${version}"
  check "${version}"
  # GitHub first: the tag on Gitea marks the version as done.
  publish "${MIRROR_API}" "${MIRROR_UPLOADS}" "${MIRROR_REPOSITORY}" "${MIRROR_TOKEN}" "${version}"
  publish "${GITEA_API}" "${GITEA_API}" "${GITEA_REPOSITORY}" "${GITEA_TOKEN}" "${version}"
}

main "$@"
