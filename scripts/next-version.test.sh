#!/usr/bin/env bash
# next-version.sh, on throwaway repositories. Run with: bashx test scripts
set -o errexit -o pipefail -o nounset

SCRIPT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/next-version.sh"

# shellcheck source=/dev/null
source "${BASHX_LIB:-$(bashx lib)}/bashx.sh"

# Usage: version_after <tag or ""> <commit message>...: what would be released.
version_after() {
  local -r tag="$1"
  shift
  local repo message
  repo="$(mktemp -d)"
  cd "${repo}"
  git init --quiet
  git config user.name test
  git config user.email test@example.com
  git config commit.gpgsign false
  git commit --quiet --allow-empty -m "feat: what came before"
  if [[ -n "${tag}" ]]; then git tag "${tag}"; fi
  for message in "$@"; do git commit --quiet --allow-empty -m "${message}"; done
  "${SCRIPT}"
}

test_should_start_at_the_first_version() {
  assert "$(version_after "")" == "0.1.0"
}

test_should_compute_the_version_from_the_type_of_the_commits() {
  assert "$(version_after v1.2.3 "fix: a")" == "1.2.4"
  assert "$(version_after v1.2.3 "perf(widget): a")" == "1.2.4"
  assert "$(version_after v1.2.3 "fix: a" "feat: b" "docs: c")" == "1.3.0"
  assert "$(version_after v1.2.3 "feat!: a" "fix: b")" == "2.0.0"
}

test_should_stay_below_one_until_somebody_decides_otherwise() {
  assert "$(version_after v0.9.3 "feat!: a")" == "0.10.0"
}

test_should_release_nothing_for_the_user_to_see() {
  assert "$(version_after v1.2.3)" == "1.2.3"
  assert "$(version_after v1.2.3 "docs: a" "ci: b" "Merge pull request 'x' (#1)")" == ""
}

test_should_read_the_body_of_a_merge() {
  assert "$(version_after v1.2.3 "$(printf "Merge pull request 'x' (#1)\n\nfix: a")")" == "1.2.4"
}

test_should_only_accept_conventional_titles() {
  "${SCRIPT}" --check-title "feat(widget): move the pill"
  local title
  for title in "Move the pill" "feature: move the pill" "feat:move the pill"; do
    if "${SCRIPT}" --check-title "${title}" 2>/dev/null; then
      echo "accepted: ${title}" >&2
      return 1
    fi
  done
}

test::main
