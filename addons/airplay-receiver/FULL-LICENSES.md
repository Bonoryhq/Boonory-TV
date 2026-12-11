# Boonory TV Full — license and source notice

Boonory TV Full, the combined Android application, is distributed under GNU
GPL version 3 (see LICENSE-FULL / GPL-3.0.txt). The original MIT launcher
copyright and permission notice remain intact (LICENSE); the standalone
launcher source may still be used under MIT. The modified receiver and its
build adaptations are GPL-3.0-only. No additional restrictions are imposed.
Corresponding source is provided for each Full release alongside the APK:
https://github.com/Bonoryhq/Boonory-TV/releases

Components:
- CleanYourTV/Boonory launcher: MIT, original copyright Gathin, plus contributors.
- android-airplay-server (jqssun), pinned revision a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea:
  GPL-3.0; modified at build time by adapt.py and full.py.
- UxPlay and its bundled PlayFair / llhttp: original notices and licenses
  in the corresponding UxPlay source tree.
- FFmpeg: LGPL-2.1-or-later, compiled statically with ALAC/AAC decoders only,
  without --enable-gpl or --enable-nonfree. Full source and exact build
  configuration are in the matching source archive (BuildFFmpeg.cmake).
- libplist: original LGPL notices in the source tree.
- openssl-cmake / OpenSSL 3.4.4: upstream licenses; OpenSSL is Apache-2.0.
- Oboe, AndroidX, Media3, Compose, Hilt and Kotlin/coroutines: Apache-2.0
  and their included dependency notices; exact versions in Gradle catalogs.
- Outfit: SIL Open Font License 1.1, launcher/FONT-LICENSE-OFL.txt.

AirPlay is a trademark of Apple Inc.; this is an independent implementation,
not an Apple-certified receiver. Protected streams are not promised.
