#!/usr/bin/env bash
# Prints the version to release from the commits since the last tag, or nothing when none of them deserves a release.
# Conventional Commits: "feat: …" is a minor version, "fix: …" and "perf: …" a patch, "feat!: …" a major one, or a minor
# one before 1.0.0. The other types release nothing. A commit that already has a tag keeps its version.
set -o errexit -o pipefail -o nounset

readonly FIRST_VERSION=0.1.0
readonly TYPES='feat|fix|perf|docs|refactor|test|ci|chore|build|style|revert'

usage() {
  echo "Usage: next-version.sh | next-version.sh --check-title <title>" >&2
}

check_title() {
  [[ "$1" =~ ^(${TYPES})(\([a-z0-9-]+\))?!?:\ .+ ]] && return 0
  echo "\"$1\" does not follow Conventional Commits, such as \"feat: add a thing\" or \"fix: repair it\"." >&2
  echo "Types: ${TYPES//|/, }" >&2
  return 1
}

# Usage: last_tag <git options>...
last_tag() {
  git describe --tags --abbrev=0 --match 'v[0-9]*.[0-9]*.[0-9]*' "$@" 2>/dev/null || true
}

# Prints major, minor, patch, or nothing, for the commits of a range.
change_level() {
  local messages
  messages="$(git log --format='%s%n%b' "$1")"
  if grep -qE "^((${TYPES})(\([a-z0-9-]+\))?!: |BREAKING CHANGE: )" <<<"${messages}"; then
    echo major
  elif grep -qE '^feat(\([a-z0-9-]+\))?: ' <<<"${messages}"; then
    echo minor
  elif grep -qE '^(fix|perf)(\([a-z0-9-]+\))?: ' <<<"${messages}"; then
    echo patch
  fi
}

next_version() {
  local current tag level major minor patch
  current="$(last_tag --exact-match HEAD)"
  if [[ -n "${current}" ]]; then
    echo "${current#v}"
    return
  fi
  tag="$(last_tag HEAD)"
  level="$(change_level "${tag:+${tag}..}HEAD")"
  [[ -n "${level}" ]] || return 0
  if [[ -z "${tag}" ]]; then
    echo "${FIRST_VERSION}"
    return
  fi
  IFS=. read -r major minor patch <<<"${tag#v}"
  if [[ "${level}" == major && "${major}" -eq 0 ]]; then level=minor; fi
  case "${level}" in
    major) echo "$((major + 1)).0.0" ;;
    minor) echo "${major}.$((minor + 1)).0" ;;
    *) echo "${major}.${minor}.$((patch + 1))" ;;
  esac
}

main() {
  case "${1:-}" in
    "") next_version ;;
    --check-title) check_title "${2:?a title is needed}" ;;
    *)
      usage
      exit 2
      ;;
  esac
}

main "$@"
