# Boonory TV: wallpaper sources and collection migration

Audit: 2026-12-08. The app downloads selected assets directly to the TV; no Bonory VPS, proxy, new permission or remote storage.

## Existing sources

| Source | Current integration | Audio / rights |
|---|---|---|
| AerialViews tvos26 / fireos8 | JSON feeds, Apple / Fire TV original URLs | Do not infer audio or redistribution rights from the feed; unknown until a local file can be inspected |
| AerialViews comm1 / comm2 | Community JSON feeds | Per-asset audio and rights vary |
| adiambassador/wallpapers | GitHub tree + raw files, supplied previews | Audio unknown until inspected; GitHub hosting does not establish rights to underlying artwork |
| usman-369/wallpapers | GitHub tree, animated/ | Same caveat |
| Wallhaven / Konachan | Inactive code paths, not live-video providers | Not counted as working video sources |

Live endpoint check: all six catalog endpoints returned HTTP 200. Feed asset counts: tvos26 139, fireos8 112, comm1 20, comm2 18. GitHub API trees were not truncated: 138 video paths in adiambassador/wallpapers and 66 under animated/ in usman-369/wallpapers, before age/content filtering. Counts are not guarantees of individual file playability or licensing.

Existing IDs and filenames remain unchanged, including aliases needed to address previously downloaded files.

## Added direct sources

Original files were downloaded temporarily and examined using ffprobe (actual stream metadata, not guesses):

| Asset and original attribution | Video | Audio |
|---|---|---|
| [Fire burning](https://commons.wikimedia.org/wiki/File:Fire_burning.webm), Gpkp, CC BY-SA 4.0 | VP9 1080p | Opus |
| [Waves of the sea](https://commons.wikimedia.org/wiki/File:Waves_of_the_sea_(Video).webm), Amada44, CC BY-SA 4.0 | VP8 1080p | Vorbis |
| [Overhead view of waves on the shore](https://commons.wikimedia.org/wiki/File:Overhead_view_of_waves_on_the_shore.webm), MGA Photography, CC BY 3.0 | VP8 | No audio track |
| [TIME LAPSE KASAULI](https://commons.wikimedia.org/wiki/File:TIME_LAPSE_KASAULI.webm), Niyati Sharma 1505, CC BY-SA 4.0 | VP9 1080p | No audio track |
| [Spinning Earth](https://svs.gsfc.nasa.gov/5570/), Kel Elkins / NASA SVS | H.264 1080p60 | No audio track |

Licenses: [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), [NASA SVS usage](https://svs.gsfc.nasa.gov/help/). Downloads use unaltered original files. The app shows attribution in preview metadata. Actual device decoder compatibility and playback are not established by ffprobe.

No new adult-content source is enabled: classification, age assurance and licensing have not been independently established. Existing toggle is not a robust age-assurance system.

## Migration and filters

- Existing Home pack and volume seed new shared preferences once, with mute as the fresh-install default. Existing Sleep pack (if populated) and all custom packs retain their original directories and files. Sleep selection is no longer a separate destination; select the saved collection manually. Legacy preference keys are not deleted.
- Home and clock screensaver use the same active collection, volume, rotation order, interval and current filename/timestamp; the clock and weather remain.
- Filters: any, verified audio track, verified no audio track. Unknown tracks and photos are not included in either specific audio filter. Android MediaExtractor checks downloaded/local video files. A track can contain silence; its presence is not a guarantee of audible sound. Remote entries without verified metadata are unknown until downloaded.
- New files are only stored on the TV, as in the previous pack system. Direct source availability and decoder support depend on the provider/device.
- QA: test upgrade with populated Home/Sleep/custom, switch pack, verify existing downloads, rotation across Home/clock, volume, D-pad focus, local and online sound filters, unsupported codec failure and clock/weather. Do not merge before real-TV validation.
