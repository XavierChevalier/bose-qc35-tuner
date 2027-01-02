#!/usr/bin/env bash
# Installs the JDK and the Android SDK in the home of the user, once, and prints the variables that Gradle needs.
# The home of the runner is kept from one job to the next. Everything is pinned: change a version and its checksum together.
set -o errexit -o pipefail -o nounset

readonly JDK_VERSION=21.0.13.1+2
readonly JDK_SHA256=bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e
# 20.0, the last ones whose sdkmanager does the work itself instead of downloading another tool.
readonly SDK_TOOLS_VERSION=14742923
readonly SDK_TOOLS_SHA256=04453066b540409d975c676d781da1477479dde3761310f1a7eb92a1dfb15af7
readonly SDK_PACKAGES=("platforms;android-37.2" "build-tools;36.0.0")

readonly ROOT="${HOME}/.cache/qc35-tuner"
readonly JDK="${ROOT}/jdk-${JDK_VERSION}"
readonly SDK="${ROOT}/android-sdk"
readonly SDK_TOOLS="${ROOT}/sdk-tools-${SDK_TOOLS_VERSION}"

# Usage: download <url> <sha256> <file>
download() {
  curl --fail --silent --show-error --location --retry 5 --max-time 600 --output "$3" "$1"
  echo "$2  $3" | sha256sum --check --quiet -
}

# Each is unpacked elsewhere, then renamed: a job stopped halfway leaves nothing that looks finished.
install_jdk() {
  [[ ! -d "${JDK}" ]] || return 0
  download "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-${JDK_VERSION/+/%2B}/OpenJDK21U-jdk_x64_linux_hotspot_${JDK_VERSION/+/_}.tar.gz" \
    "${JDK_SHA256}" "${WORK}/jdk.tar.gz"
  mkdir "${WORK}/jdk"
  tar -xzf "${WORK}/jdk.tar.gz" -C "${WORK}/jdk" --strip-components=1
  mv "${WORK}/jdk" "${JDK}"
}

install_sdk_tools() {
  [[ ! -d "${SDK_TOOLS}" ]] || return 0
  download "https://dl.google.com/android/repository/commandlinetools-linux-${SDK_TOOLS_VERSION}_latest.zip" \
    "${SDK_TOOLS_SHA256}" "${WORK}/tools.zip"
  # The runner has no unzip, and Python loses the execution rights.
  python3 -m zipfile -e "${WORK}/tools.zip" "${WORK}/tools"
  chmod +x "${WORK}/tools/cmdline-tools/bin/"*
  mv "${WORK}/tools/cmdline-tools" "${SDK_TOOLS}"
}

install_sdk() {
  local package missing=()
  for package in "${SDK_PACKAGES[@]}"; do
    [[ -f "${SDK}/${package/;//}/package.xml" ]] || missing+=("${package}")
  done
  [[ "${#missing[@]}" -gt 0 ]] || return 0
  # `yes` is killed when sdkmanager has read enough: not a failure.
  { yes || true; } | JAVA_HOME="${JDK}" "${SDK_TOOLS}/bin/sdkmanager" --sdk_root="${SDK}" "${missing[@]}" >/dev/null
}

main() {
  mkdir -p "${ROOT}"
  WORK="$(mktemp -d "${ROOT}/install.XXXXXX")"
  readonly WORK
  trap 'rm -rf -- "${WORK}"' EXIT
  {
    install_jdk
    install_sdk_tools
    install_sdk
  } >&2
  echo "JAVA_HOME=${JDK}"
  echo "ANDROID_HOME=${SDK}"
}

main "$@"
