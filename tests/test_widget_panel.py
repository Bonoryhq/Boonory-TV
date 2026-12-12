"""Structural regression checks for the Boonory widget tab and persisted screen choices."""
import re
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

BASE = Path(__file__).resolve().parents[1] / "launcher/app/src/main"
JAVA = BASE / "java/com/gathin/tvhome"
ANDROID = "{http://schemas.android.com/apk/res/android}"

class WidgetPanelTest(unittest.TestCase):
    def test_tab_is_between_wallpapers_and_settings(self):
        root = ET.parse(BASE / "res/layout/activity_wallpaper_hub.xml").getroot()
        ids = [n.get(ANDROID + "id", "") for n in root.iter()]
        indexes = [ids.index("@+id/" + tab) for tab in ("tabScenes", "tabWidgets", "tabSettings")]
        self.assertEqual(indexes, sorted(indexes))
        self.assertIn("@+id/widgetsPage", ids)
        self.assertIn("@+id/widgetControls", ids)

    def test_widget_preferences_remain_shared_and_preview_has_no_network(self):
        panel = (JAVA / "WidgetPanel.java").read_text()
        self.assertIn("WidgetVisibility.sleep() : WidgetVisibility.home()", panel)
        self.assertIn("WidgetVisibility.prefs(context).edit().putBoolean(widget.key, checked).apply()", panel)
        reset = panel.split("reset.setOnClickListener", 1)[1].split("LinearLayout.LayoutParams resetParams", 1)[0]
        self.assertRegex(reset, r"for \(WidgetVisibility widget : current\)\s*\{\s*edit\.remove\(widget\.key\);\s*WidgetAppearance\.reset\(edit, widget\);")
        self.assertIn("if (!sleepScreen)", reset)
        self.assertNotIn("WeatherWidget.fetchAsync", panel)
        self.assertNotIn("LiveVideoLayer", panel)

    def test_both_locales_have_labels(self):
        names = set()
        for locale in ("values", "values-ru"):
            root = ET.parse(BASE / "res" / locale / "strings.xml").getroot()
            current = {n.get("name") for n in root if n.tag == "string"}
            self.assertTrue({"widgets_tab", "widgets_screen_home", "widgets_screen_sleep",
                             "widgets_preview", "widgets_auto_save"} <= current)

if __name__ == "__main__":
    unittest.main()
