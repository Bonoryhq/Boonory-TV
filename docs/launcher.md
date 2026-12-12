# The launcher

[Back to the README](../README.md#the-launcher)

A small native home screen for Android TV: **about 575 KB**, plain Java, built for TVs with 1 GB of RAM.
No blur, no video, no network permission, no background services. This page has the details the
README leaves out: settings, languages, remote keys and building it yourself. Every key a theme can
set is in [`themes/README.md`](../themes/README.md#keys), and the opt-in switches with their
screenshots are in [`docs/switches.md`](switches.md).

## Which TVs

The **TV** needs Android 8.0 (API 26) or newer: `minSdk` is a compile-time floor in
[`launcher/app/build.gradle`](../launcher/app/build.gradle), and the install script asks the TV for
`ro.build.version.sdk` before it builds, so an older set is told both numbers instead of failing at
`pm install` (see [Troubleshooting](TROUBLESHOOTING.md) for what is left on such a set).

## Build it yourself

It needs JDK 17 and Android SDK platform 34. On macOS: `brew install openjdk@17 android-commandlinetools`
and `sdkmanager "platforms;android-34" "build-tools;34.0.0"`. On Linux the install script finds
`~/Android/Sdk` and the `java` on your PATH.

The build reads one project property, `launcherApplicationId`
([`launcher/app/build.gradle`](../launcher/app/build.gradle)), and answers `com.gathin.tvhome` when it is
not passed. It exists because some firmware only accepts a package name it allowlists as Home, so those
sets are built under another id - `com.ts.launcher` on China-market Xiaomi, `com.coocaa.cleanhome` on a
Coocaa. `launcher/build-and-install.sh` builds and installs the default id, and takes another one itself:
`LAUNCHER_APPLICATION_ID=com.ts.launcher launcher/build-and-install.sh` (the PowerShell twin's
`-LauncherApplicationId`) builds the APK under it and addresses it in the steps after - the start check,
the Home handover, the accessibility grants - instead of the default. It is opt-in with no detection: the
allowlist is a property of the installed launcher, so nothing tells a China set from a global one
beforehand. The classes do not follow the id, so the component reads
`com.ts.launcher/com.gathin.tvhome.MainActivity`, and the scripts spell the class out when the two names
differ. Building outside the script still works: `./gradlew assembleRelease -PlauncherApplicationId=<id>`
leaves the APK in `launcher/app/build/outputs/apk/release/app-release.apk`. The
[device notes](devices/) and [Troubleshooting](TROUBLESHOOTING.md) name the id each such set wants.

## Configure

[`config.xml`](../launcher/app/src/main/res/values/config.xml) sets:

- the dock order, hidden apps and the Live TV package;
- columns (tiles shrink from 5 up) and rows under the dock;
- an optional VPN app for the network pill;
- `reduced_motion`, for TVs whose GPU cannot keep up.

Themes set the same keys plus a background colour and a wallpaper.

## Launcher settings and the default home

Opening Home or Sleep widgets from the Settings tab moves focus to the widget controls.
Press **Back** to return to the same settings row. Opening Widgets directly keeps the usual Back behaviour.

Click **Settings** for the TV's own settings. Hold OK on it for its menu:

- **Launcher settings**. With `launcher_settings_button` a click opens those instead, and the menu
  leaves the row out.
- **Screen mirroring** opens the receiver status and connection instructions (see [Screen mirroring](boonory-screen-mirroring.md)).
- **Native settings**, where the TV ships a settings app of its own beside Android's - Xiaomi China,
  TCL/FFALCON and Fire OS are in `settings_fallback_components` - because that app holds pages
  Android's has no row for, such as Xiaomi's Account & Security with the ADB switch.
- **Module cards**, with `module_cards`.
- **Edit dock**, with `dock_row`.
- **Reorder apps**: OK picks an app up, the arrows move it, Back places it, and Back again finishes.
  With `tile_menu` (on by default since 3.3), holding OK on a tile offers **Move**, which picks that app up straight away.
- **Restart…** while `HomeKeyService` runs, which opens the system power menu (a launcher may not
  restart the TV itself).

**The tile menu.** With `tile_menu` (on by default since 3.3), holding OK on a tile - or pressing the
remote's Menu key - opens a small menu: **Add to dock** on a tile outside the dock, **Replace with
another app** on one already in it (both with `dock_row`), then **Move**, **Remove from Home** (with the
app library) and **App info** where the firmware has that page. Add to dock asks for a dock place and
swaps the app into it; Replace asks for the app instead, and the two swap places. Back goes a step back,
and from the first step it leaves the menu. An empty dock place has no menu.

**Boonory TV:** the house icon opens **Settings** in the side panel, next to **Wallpapers** and **Widgets**. Press Down to enter Settings. Changes are saved immediately.

- **Dock:** **Dock Columns** 4, 5, 6 or 7; **Rows below dock** 0 to 3; **Dock band opacity** 100%, 70%, 50% or 30%. The extra rows scroll beneath the dock. The last two controls apply to a separate dock row (`dock_row`). To move an app, hold OK on its tile and choose **Move**, even if the theme hides the other tile actions.
- **Wallpapers & Audio:** theme **Wallpaper** (selected picture, **None**, or **Theme default**), **18+ Content**, **Rotation**, **Order**, and **Video Sound**. A fixed theme picture overrides rotation until its choice is cleared.
- **Home Screen:** **Animations**, **Advanced effects** (requires animations), **Clock Format**, **Weather City**, **Home screen widgets**, and **Screensaver widgets**. The Widgets tab previews each screen independently; hiding all screensaver widgets leaves just the wallpaper.
- **System:** **Open on start** when enabled by the theme, **Choose default home**, **Screen mirroring**, **Boonory TV Update**, and **TV Settings (Android)**. **Follow theme (reset on-TV choices)** clears local dock, motion, theme wallpaper, clock-format, and startup overrides, not widgets, wallpaper packs or AirPlay settings.

**Change the default home:** Launcher settings and the optional Default-home tile
(`show_home_settings_shortcut`) open Android's home picker. Choose the original launcher to stop using
CleanYourTV as Home, or CleanYourTV to return. The original launcher must be enabled; if the install
script disabled it, run the [restore script](../README.md#restoring-your-tv) first. Some TVs provide no
home picker.

## Languages

English, German, Danish, Spanish, Latin American Spanish, Catalan, French, Russian, Serbian (Latin), Polish, Czech, Italian, Portuguese,
Turkish, Arabic, Hebrew, Simplified Chinese, Traditional Chinese (Taiwan), Thai, Finnish, Vietnamese,
Bangla, Indonesian, Norwegian Bokmål, Swedish, Dutch, Uzbek (Latin), Ukrainian, Korean, Asturian and Hungarian. The launcher follows the TV's language. Android 13+ can set it for the launcher
alone: `tools/tv.py 'cmd locale set-app-locales com.gathin.tvhome --locales ca'`.

Hebrew mirrors the layout:

- menu buttons on the left, date and clock on the right with the greeting above;
- dock and app rows starting on the right, with matching remote navigation;
- the input selector's icons and labels on the right;
- dates with the month prefix ב (for example, 19 באוקטובר).

| ![Hebrew Home: the buttons on the left, the greeting, clock and date on the right](hebrew-home.png) | ![Dock and grid: both rows start on the right](hebrew-apps.png) |
|---|---|
| ![The Inputs menu: source names and icons on the right, what is not connected on the left](hebrew-inputs.png) | ![The Clock screensaver, the date under the time, right of centre](hebrew-screensaver.png) |

The Clock screensaver right-aligns its date and time. Russian covers every screen, including race
weekends, festival greetings and the Shamsi date. Other languages keep their original layouts.

## Module cards

Any TV app can declare its own tile (label, caption, glow). The launcher asks you once per app, keeps it
hidden by default, and remembers the answer for that app's signing key and card name. Hold OK on Settings
and choose Module cards to change your mind. How to make one: [`docs/modules.md`](modules.md); the
contract: [`docs/specs/card.md`](specs/card.md). Ready-made ones are in [`addons/`](../addons/), and
[cleanyour.tv/addons](https://cleanyour.tv/addons) shows the themes, switches and add-ons together.

## Clock screensaver

Pick "Clock" in the TV's screensaver settings, or over ADB:

```bash
tools/tv.py 'settings put secure screensaver_components com.gathin.tvhome/.ClockDream; settings put secure screensaver_enabled 1'
```

## Remote keys

### Assign an app with the remote

Open **Settings → System → Remote buttons → Assign a button**. Press and release a colour,
number or supported app key, then select an installed app. Select the saved row to change or
unassign it. Back cancels without changing the existing binding.

- **Assign a hold** lets one key open a second app. Select a saved button to see both gestures
  and change or remove either independently. A press lasting at least 500 ms selects the hold
  app on release, never both. There is no timer delaying a tap. Without a hold binding a slow
  press still opens the normal app. A hold-only binding does nothing on a short press. A missing
  hold app never falls back to launching a different app.
- **Test a button** shows the key and scan codes received, reservations and both assignments.
  It never launches a mapped app or saves anything. If no code appears the TV may be keeping
  the key. System controls retain their usual behaviour.
- **Pause all shortcuts** disables Home shortcuts immediately without clearing them.
  **Enable all shortcuts** restores them, including after a restart.
- Shortcuts fire **only on the focused Home screen**, not in other apps, the library, a popup,
  a dialog or tile editing. No accessibility setup or new permissions are required.
- The TV must deliver both the press and the release. Firmware may keep branded buttons.
  Navigation, OK, Back, Home, volume, power, menu, settings and input are not assignable.
  The launched app is resolved again on the next press; unavailable or excluded apps pass through.
- A binding uses the Android key code **and** scan code. Two buttons with the same key code but
  different scan codes can launch different apps. Identical pairs on different remotes share a
  binding. The transient Android device ID is checked during a press, never stored.
- Existing theme assignments and reserved keys take priority. This on-screen list is private to
  the launcher and does **not** modify the optional helpers or `app_keys` described below.

**TV check:** Assign two keys, reopen Home and test each. Hold one, then interrupt a press by
leaving Home. Expect one launch on normal release and none on return. Reassign, restart and
unassign. Check a removed app, a reserved key, library, editor and popup; all must keep normal
behaviour. Verify that Settings remains reachable with the D-pad.

### Optional theme and system helpers

- An optional accessibility service keeps the remote's **Input** button working on Google TV
  (`INPUT_KEY_SERVICE=1` at install).
- It can bring back other buttons only the stock launcher answered, such as the **YouTube** button
  (`app_keys` and `input_key_keycodes`, in config.xml or a theme; `HOME_KEY_SERVICE=1` reads `app_keys` too).
- A `hold:` prefix on an `app_keys` entry gives that button a second app: a normal press opens the
  unprefixed app, holding for half a second opens the hold one (by keycode or `hold:scan:...`). An entry can
  name an activity (`package/.Activity`), such as an add-on's quick bar, instead of the app's launcher entry.
  A `front:` prefix sets what a tap opens while that button's own app is already in front. It needs
  `HomeKeyService` bound (`HOME_KEY_SERVICE=1`); `InputKeyService` follows it then.
- In place of an app, an `app_keys` entry can name an action: `back`, `home`, `recents`, `mute`, `sleep`
  (standby, Android 9 and later), `screensaver`, `settings`, `wifi`, `library` (Home with the App library
  open, for a remote's Apps button; needs `app_library`) or `ignore` (the button does nothing), so a spare
  colour button can mute the TV or, held, put it in standby. `action:<intent action>` starts that intent
  action, for a vendor screen that closes itself unless opened by it, such as TCL's picture panel
  (`action:android.settings.DISPLAY_SETTINGS`).
- `HOME_KEY_SERVICE=1` also fixes sticks whose Home key sends ALL_APPS, and opens Settings from the remote's
  **gear** button, even one Android does not map (scancodes or keycodes in config.xml).
- With `settings_key_panel` the gear opens a [small quick settings panel](quick-settings-panel.jpg)
  over Home or any app: TV settings, Display, Network, Apps and Launcher settings.

The full `app_keys` format is in the [`themes/README.md` keys table](../themes/README.md#keys).

## Navigation and artwork

Up and Down move one row. The top buttons never fall through to tiles, and Down from them returns to the
dock tile you came from. The last focused app is remembered, and installing or removing an app refreshes
the tiles while Home is open. App banners load at xhdpi or better, so low-density TV UIs do not downsample
them before the focus zoom.
