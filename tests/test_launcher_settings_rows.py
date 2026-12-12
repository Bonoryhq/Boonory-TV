"""Source-level settings checks; D-pad behaviour still needs device QA."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "launcher/app/src/main/java/com/gathin/tvhome"
hub = (JAVA / "WallpaperHubActivity.java").read_text(encoding="utf-8")
legacy = (JAVA / "LauncherSettingsActivity.java").read_text(encoding="utf-8")
main = (JAVA / "MainActivity.java").read_text(encoding="utf-8")
adapter = (JAVA / "AppAdapter.java").read_text(encoding="utf-8")
config = (JAVA / "Config.java").read_text(encoding="utf-8")
tab = hub.split("private void buildSettingsTab()", 1)[1].split("private void showWidgetSettings", 1)[0]


class LauncherSettingsTest(unittest.TestCase):
    def test_settings_routes_share_one_tab(self):
        self.assertNotIn("LauncherSettingsActivity.class", main)
        self.assertEqual(main.count("WallpaperHubActivity.settingsIntent(this)"), 4)
        self.assertIn("WallpaperHubActivity.settingsIntent(this)", legacy)
        self.assertIn("FLAG_ACTIVITY_FORWARD_RESULT", legacy)
        self.assertNotIn("setContentView", legacy)
        self.assertRegex(hub, r"getBooleanExtra\(EXTRA_SETTINGS, false\)\)\s*\{\s*switchTab\(Page.SETTINGS\)")

    def test_dock_choices_preserve_existing_keys_and_save(self):
        self.assertRegex(tab, r"Config\.ROWS_BELOW_DOCK_KEY,\s*new int\[\]\{0, 1, 2, 3\}, c -> c\.rowsBelowDock")
        self.assertRegex(tab, r"Config\.DOCK_OPACITY_KEY,\s*DOCK_OPACITIES, c -> c\.dockOpacity")
        self.assertIn("{100, 70, 50, 30}", hub)
        self.assertIn('ROWS_BELOW_DOCK_KEY = "rows_below_dock"', config)
        self.assertIn('DOCK_OPACITY_KEY = "dock_opacity"', config)
        self.assertRegex(hub, r"putInt\(key, values\[index\]\)\.apply\(\);\s*markLayoutChanged\(\);")

    def test_hold_ok_still_moves_tiles(self):
        self.assertNotIn("Reorder Apps", tab)
        self.assertNotIn("Переставить приложения", tab)
        hold = main.split("private boolean holdOk(", 1)[1].split("private void cancelHoldOk", 1)[0]
        self.assertNotIn("!tileMenuEnabled || !isOkKey", hold)
        self.assertIn("holdOkPosition >= adapter.movableCount()", hold)
        self.assertIn("position < adapter.movableCount()) addSettingsMenuRow(rows, popup, R.string.tile_move", main)
        self.assertIn("pos != RecyclerView.NO_POSITION && pos < movableCount()", adapter)

    def test_legacy_controls_and_focus_are_present(self):
        for label in ("advanced_effects", "wallpaper_label", "open_on_start_label",
                      "follow_theme", "home_settings", "widgets_home", "widgets_sleep",
                      "screen_mirroring"):
            self.assertIn("R.string." + label, tab)
        self.assertIn("if (cfg.openOnStartChoice)", tab)
        self.assertIn("linkSettingsFocus();", tab)
        self.assertIn("previous.setNextFocusDownId(row.getId());", hub)
        self.assertIn("row.setNextFocusUpId(previous.getId());", hub)

    def test_widget_shortcuts_return_to_the_invoking_row(self):
        for sleep in ("false", "true"):
            self.assertIn(f"val -> showWidgetSettings({sleep}, (View) val.getParent())", tab)
        shortcut = hub.split("private void showWidgetSettings(", 1)[1].split("private String onOff", 1)[0]
        self.assertRegex(shortcut, r"switchTab\(Page.WIDGETS\);\s*widgetSettingsReturnRow = returnRow;")
        self.assertIn("selector.requestFocus()", shortcut)
        tab_switch = hub.split("private void switchTab(", 1)[1].split("private void togglePacksManager", 1)[0]
        self.assertIn("widgetSettingsReturnRow = null;", tab_switch)
        back = hub.split("public void onBackPressed()", 1)[1].split("private void markWallpaperChanged", 1)[0]
        self.assertRegex(back, r"page == Page.WIDGETS && widgetSettingsReturnRow != null")
        self.assertRegex(back, r"switchTab\(Page.SETTINGS\);\s*returnRow.requestFocus\(\);\s*return;")
