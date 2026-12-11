# Rebuild Boonory TV Full

The matching source archive is a prepared multi-module Gradle project,
including original MIT launcher sources and the modified GPL receiver,
native submodules and the OpenSSL source archive. See FULL-LICENSES.md
and LICENSE-FULL for the terms. The pinned UxPlay patches are already applied.

Requirements: JDK 21, Android SDK compile API 37 (target 34), NDK
27.0.12077973, CMake, Python 3, Perl, make, patch, git, Maven repositories
used by the included Gradle catalog. Run in the extracted airplay-upstream:

    ./gradlew --no-daemon :launcher-core:testDebugUnitTest :app:assembleRelease

Output: app/build/outputs/apk/release/app-release.apk. Without signing
environment variables the build uses the local Android debug signing key.
You may supply your own signing key (RELEASE_STORE_FILE,
RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD), subject
to Android's normal installation rules. It is not possible to install a
different signing key over the production package without Android accepting
that key. For testing without disturbing the installed launcher, use
boonory-build-scripts/qa-full.py to change the package and remove HOME and
system hooks before building. Do not uninstall an existing app merely to test.

To generate the prepared source from the Boonory TV repo, recursively check
out jqssun/android-airplay-server at the pinned revision
a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea and run:

    bash addons/airplay-receiver/build-full.sh /path/to/upstream :app:assembleRelease

The script applies the PIN and UI adaptation, incorporates launcher as a
library, downloads and verifies OpenSSL's release source archive, and
builds both parts into one APK. No companion APK is required.
