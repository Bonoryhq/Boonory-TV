#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$root/../.." && pwd)"
upstream="$(cd "$1" && pwd)"
test "$(git -C "$upstream" rev-parse HEAD)" = a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea
# Only prepare the existing adaptation; no separate APK is assembled.
bash "$root/build.sh" "$upstream" prepare
python3 "$root/full.py" "$repo" "$upstream" "${3:-}"
cd "$upstream"
# Use a single exact OpenSSL source archive for all ABI builds and source distribution.
openssl="app/src/main/cpp/third_party/openssl-cmake/openssl-3.4.4.tar.gz"
url="https://github.com/openssl/openssl/releases/download/openssl-3.4.4/openssl-3.4.4.tar.gz"
curl --fail --location --retry 3 "$url" --output "$openssl"
curl --fail --location --retry 3 "$url.sha256" --output "$openssl.sha256"
sha="$(grep -Eo '[0-9a-fA-F]{64}' "$openssl.sha256" | head -1)"
[[ "$sha" =~ ^[0-9a-fA-F]{64}$ ]]
printf '%s  %s\n' "$sha" "$openssl" | sha256sum --check
tar -xOf "$openssl" openssl-3.4.4/LICENSE.txt > app/src/main/assets/licenses/OpenSSL-LICENSE.txt
export GRADLE_USER_HOME="${RUNNER_TEMP:-$HOME}/boonory-airplay-gradle"
chmod +x gradlew
./gradlew --no-daemon --stacktrace :launcher-core:testDebugUnitTest "${2:-:app:assembleDebug}"
