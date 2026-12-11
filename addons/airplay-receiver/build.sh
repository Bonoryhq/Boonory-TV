#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
# Use a clean checkout of the exact reviewed upstream commit with recursive submodules.
root="$(cd "$(dirname "$0")" && pwd)"
upstream="$(cd "$1" && pwd)"
test "$(git -C "$upstream" rev-parse HEAD)" = a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea
python3 "$root/adapt.py" "$upstream"
cp "$root/BoonoryAirPlayPanel.kt" "$upstream/app/src/main/kotlin/io/github/jqssun/airplay/ui/"
python3 - "$upstream" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1]) / "app/src/main/res"
for lang, hint, close in [
    ("values", "On your Mac, iPhone or iPad, select Boonory TV in Screen Mirroring. Enter the PIN once; paired devices are remembered.", "Close"),
    ("values-ru", "На Mac, iPhone или iPad выберите Boonory TV в повторе экрана. Введите PIN один раз; сопряжённые устройства сохраняются.", "Закрыть")
]:
    p = root / lang / "boonory_airplay.xml"
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(f'<resources><string name="boonory_airplay_hint">{hint}</string><string name="boonory_airplay_close">{close}</string></resources>\n')
PY
if [ "${2:-}" = prepare ]; then exit 0; fi
cd "$upstream"
# Keep this newer Gradle distribution independent of the launcher Gradle init scripts/cache.
export GRADLE_USER_HOME="${RUNNER_TEMP:-$HOME}/boonory-airplay-gradle"
chmod +x gradlew
./gradlew --no-daemon --stacktrace "${2:-assembleDebug}"
