package com.gathin.tvhome;

import android.content.Context;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Remote-friendly widget editor. The preview is a schematic, not another running wallpaper player. */
final class WidgetPanel {
    private final Context context;
    private final LinearLayout preview;
    private final Runnable changed;
    private final TextView home, sleep, reset;
    private final LinearLayout rows, header, dock;
    private final View scrim;
    private final FrameLayout card;
    private final ImageView background;
    private final TextClock time, date;
    private final TextView greeting, weather;
    private final List<Switch> switches = new ArrayList<>();
    private final List<View> focusRows = new ArrayList<>();
    private final List<Switch> buttonSwitches = new ArrayList<>();
    private final TextView panelPreview;
    private ModularWidgets customPreview;
    private boolean previewSleep;
    private boolean sleepScreen, refreshing, imageLoaded;
    private WidgetVisibility[] current;

    WidgetPanel(Context context, LinearLayout controls, FrameLayout previewContainer, Runnable changed) {
        this.context = context;
        this.changed = changed;

        TextView title = label(context.getString(R.string.widgets_tab), 23, Color.WHITE);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        controls.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));

        LinearLayout selector = new LinearLayout(context);
        selector.setOrientation(LinearLayout.HORIZONTAL);
        selector.setPadding(dp(4), dp(4), dp(4), dp(4));
        selector.setBackground(round(0x22FFFFFF, 12, false));
        home = segment(R.string.widgets_screen_home);
        sleep = segment(R.string.widgets_screen_sleep);
        selector.addView(home, new LinearLayout.LayoutParams(0, dp(36), 1));
        selector.addView(sleep, new LinearLayout.LayoutParams(0, dp(36), 1));
        home.setNextFocusRightId(sleep.getId());
        sleep.setNextFocusLeftId(home.getId());
        home.setNextFocusUpId(R.id.tabWidgets);
        sleep.setNextFocusUpId(R.id.tabWidgets);
        controls.addView(selector, new LinearLayout.LayoutParams(-1, -2));

        rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = dp(12);
        controls.addView(rows, rowParams);
        reset = label(context.getString(R.string.widgets_reset), 14, 0xFFFFFFFF);
        reset.setId(View.generateViewId());
        reset.setGravity(Gravity.CENTER);
        reset.setFocusable(true);
        reset.setFocusableInTouchMode(true);
        reset.setBackground(focusBackground(0x18FFFFFF));
        reset.setOnClickListener(v -> {
            SharedPreferences.Editor edit = WidgetVisibility.prefs(context).edit();
            for (WidgetVisibility widget : current) {
                edit.remove(widget.key);
                WidgetAppearance.reset(edit, widget);
            }
            if (!sleepScreen) for (String name : WidgetAppearance.BUTTONS) edit.remove(WidgetAppearance.buttonKey(name));
            edit.apply();
            refreshSwitches();
            changed.run();
            renderPreview();
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-1, dp(42));
        resetParams.topMargin = dp(12);
        controls.addView(reset, resetParams);
        TextView saved = label(context.getString(R.string.widgets_auto_save), 12, 0x99FFFFFF);
        saved.setGravity(Gravity.CENTER);
        controls.addView(saved, new LinearLayout.LayoutParams(-1, dp(28)));

        preview = new LinearLayout(context);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setGravity(Gravity.CENTER);
        preview.setVisibility(View.GONE);
        FrameLayout.LayoutParams previewParams = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        previewContainer.addView(preview, previewParams);
        TextView caption = label(context.getString(R.string.widgets_preview), 14, 0xBFFFFFFF);
        caption.setGravity(Gravity.CENTER);
        preview.addView(caption, new LinearLayout.LayoutParams(-1, dp(36)));
        card = new FrameLayout(context);
        card.setBackground(round(0xFF203448, 16, false));
        card.setClipToOutline(true);
        preview.addView(card, new LinearLayout.LayoutParams(-1, dp(250)));
        background = new ImageView(context);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(background, new FrameLayout.LayoutParams(-1, -1));
        scrim = new View(context);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x88000000, 0x11000000, 0x99000000}));
        card.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(12), dp(18), dp(12));
        card.addView(header, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        greeting = label(context.getString(R.string.widgets_preview_greeting), 13, 0xFFFFFFFF);
        greeting.setShadowLayer(dp(2), 0, dp(1), Color.BLACK);
        time = new TextClock(context);
        time.setTextSize(39);
        time.setTextColor(Color.WHITE);
        time.setShadowLayer(dp(2), 0, dp(1), Color.BLACK);
        date = new TextClock(context);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextSize(12);
        date.setTextColor(0xE6FFFFFF);
        date.setShadowLayer(dp(2), 0, dp(1), Color.BLACK);
        header.addView(greeting);
        header.addView(time);
        header.addView(date);
        weather = label(context.getString(R.string.widgets_preview_weather), 13, Color.WHITE);
        weather.setPadding(dp(10), dp(6), dp(10), dp(6));
        weather.setBackground(round(0x55000000, 12, false));
        FrameLayout.LayoutParams weatherParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        weatherParams.setMargins(dp(12), dp(12), dp(12), dp(12));
        card.addView(weather, weatherParams);

        dock = new LinearLayout(context);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(5), dp(5), dp(5), dp(5));
        dock.setBackground(round(0x55000000, 12, false));
        FrameLayout.LayoutParams dockParams = new FrameLayout.LayoutParams(-1, dp(38), Gravity.BOTTOM);
        dockParams.setMargins(dp(18), 0, dp(18), dp(14));
        card.addView(dock, dockParams);
        int[] colors = {0xFF3E6592, 0xFFB36859, 0xFF387C75, 0xFF706AAB, 0xFF57687B};
        for (int color : colors) {
            View tile = new View(context);
            tile.setBackground(round(color, 5, false));
            LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0, -1, 1);
            tileParams.setMargins(dp(3), 0, dp(3), 0);
            dock.addView(tile, tileParams);
        }
        panelPreview = label("", 10, Color.WHITE);
        panelPreview.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        panelPreview.setPadding(dp(5), 0, dp(5), 0);
        card.addView(panelPreview, new FrameLayout.LayoutParams(-1, dp(24), Gravity.TOP));
        TextWatcher previewClock = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { updatePreviewClock(); }
            public void afterTextChanged(Editable e) {}
        };
        time.addTextChangedListener(previewClock);
        date.addTextChangedListener(previewClock);
        selectScreen(false);
    }

    int selectorId() { return (sleepScreen ? sleep : home).getId(); }

    void setVisible(boolean visible) {
        if (visible) {
            if (!imageLoaded) {
                imageLoaded = true;
                try (InputStream in = context.getAssets().open("seed/wallpapers/02_emerald_lake.jpg")) {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = 4;
                    Bitmap image = BitmapFactory.decodeStream(in, null, options);
                    background.setImageBitmap(image);
                } catch (Exception ignored) { /* the dark card remains usable */ }
            }
            refreshSwitches();
            renderPreview();
        }
        preview.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    void selectScreen(boolean sleepScreen) {
        this.sleepScreen = sleepScreen;
        current = sleepScreen ? WidgetVisibility.sleep() : WidgetVisibility.home();
        int[] labels = sleepScreen
                ? new int[]{R.string.widget_time, R.string.widget_date, R.string.widget_weather}
                : new int[]{R.string.widget_time, R.string.widget_date, R.string.widget_greeting, R.string.widget_weather};
        rows.removeAllViews();
        switches.clear();
        focusRows.clear();
        buttonSwitches.clear();
        for (int i = 0; i < current.length; i++) {
            WidgetVisibility widget = current[i];
            Switch choice = new Switch(context);
            choice.setId(View.generateViewId());
            choice.setText(labels[i]);
            choice.setTextColor(Color.WHITE);
            choice.setTextSize(16);
            choice.setGravity(Gravity.CENTER_VERTICAL);
            choice.setPadding(dp(14), 0, dp(14), 0);
            choice.setSwitchMinWidth(dp(46));
            choice.setShowText(false);
            choice.setFocusable(true);
            choice.setFocusableInTouchMode(true);
            choice.setBackground(focusBackground(0x15FFFFFF));
            choice.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
            choice.setTrackTintList(new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{0xFF35AD78, 0xFF616773}));
            choice.setChecked(widget.enabled(context, defaultGreeting()));
            choice.setOnCheckedChangeListener((button, checked) -> {
                if (refreshing) return;
                WidgetVisibility.prefs(context).edit().putBoolean(widget.key, checked).apply();
                changed.run();
                renderPreview();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(49));
            params.bottomMargin = dp(6);
            rows.addView(choice, params);
            switches.add(choice);
            focusRows.add(choice);
            TextView appearance = action(tr("Расположение, размер, прозрачность", "Position, size, opacity"));
            appearance.setContentDescription(context.getString(labels[i]) + ": " + appearance.getText());
            appearance.setOnClickListener(v -> editAppearance(widget, choice.getText().toString()));
            rows.addView(appearance, new LinearLayout.LayoutParams(-1, dp(38)));
            focusRows.add(appearance);
        }
        if (!sleepScreen) {
            TextView section = label(tr("Кнопки верхней панели", "Top bar buttons"), 17, Color.WHITE);
            section.setPadding(0, dp(12), 0, 0);
            rows.addView(section, new LinearLayout.LayoutParams(-1, dp(40)));
            String[] labelsButtons = buttonLabels();
            for (int i = 0; i < WidgetAppearance.BUTTONS.length; i++) {
                String name = WidgetAppearance.BUTTONS[i];
                Switch toggle = new Switch(context);
                toggle.setId(View.generateViewId());
                toggle.setText(labelsButtons[i]);
                toggle.setTextColor(Color.WHITE);
                toggle.setTextSize(16);
                toggle.setPadding(dp(14), 0, dp(14), 0);
                toggle.setFocusable(true);
                toggle.setFocusableInTouchMode(true);
                toggle.setBackground(focusBackground(0x15FFFFFF));
                toggle.setChecked(WidgetAppearance.button(context, name));
                toggle.setOnCheckedChangeListener((button, checked) -> {
                    if (refreshing) return;
                    WidgetVisibility.prefs(context).edit().putBoolean(WidgetAppearance.buttonKey(name), checked).apply();
                    changed.run();
                    renderPreview();
                });
                rows.addView(toggle, new LinearLayout.LayoutParams(-1, dp(46)));
                focusRows.add(toggle);
                buttonSwitches.add(toggle);
            }
            TextView note = label(tr("Настройки всегда доступны", "Settings always remains available"), 12, 0xBFFFFFFF);
            rows.addView(note, new LinearLayout.LayoutParams(-1, -2));
        }
        home.setNextFocusDownId(switches.get(0).getId());
        sleep.setNextFocusDownId(switches.get(0).getId());
        for (int i = 0; i < focusRows.size(); i++) {
            View choice = focusRows.get(i);
            choice.setNextFocusUpId(i == 0 ? (sleepScreen ? sleep : home).getId() : focusRows.get(i-1).getId());
            choice.setNextFocusDownId(i == focusRows.size()-1 ? reset.getId() : focusRows.get(i+1).getId());
            choice.setNextFocusLeftId(choice.getId());
            choice.setNextFocusRightId(choice.getId());
        }
        reset.setNextFocusUpId(focusRows.get(focusRows.size()-1).getId());
        styleSegments();
        renderPreview();
    }

    private boolean defaultGreeting() {
        return sleepScreen ? !context.getResources().getBoolean(R.bool.rtl_menu_bar) : Config.load(context).showGreeting;
    }

    private void refreshSwitches() {
        refreshing = true;
        boolean defaults = defaultGreeting();
        for (int i = 0; i < switches.size(); i++) switches.get(i).setChecked(current[i].enabled(context, defaults));
        for (int i = 0; i < buttonSwitches.size(); i++) buttonSwitches.get(i).setChecked(WidgetAppearance.button(context, WidgetAppearance.BUTTONS[i]));
        refreshing = false;
    }

    private void renderPreview() {
        boolean defaults = defaultGreeting();
        Config config = Config.load(context);
        String clockFormat = config.clockFormat;
        time.setFormat12Hour("24".equals(clockFormat) ? "HH:mm" : "h:mm a");
        time.setFormat24Hour("12".equals(clockFormat) ? "h:mm a" : "HH:mm");
        time.setVisibility((sleepScreen ? WidgetVisibility.SLEEP_TIME : WidgetVisibility.HOME_TIME)
                .enabled(context, defaults) ? View.VISIBLE : View.GONE);
        date.setVisibility((sleepScreen ? WidgetVisibility.SLEEP_DATE : WidgetVisibility.HOME_DATE)
                .enabled(context, defaults) ? View.VISIBLE : View.GONE);
        greeting.setVisibility(!sleepScreen && WidgetVisibility.HOME_GREETING.enabled(context, defaults) ? View.VISIBLE : View.GONE);
        weather.setVisibility((sleepScreen ? WidgetVisibility.SLEEP_WEATHER : WidgetVisibility.HOME_WEATHER)
                .enabled(context, defaults) ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams headerParams = (FrameLayout.LayoutParams) header.getLayoutParams();
        headerParams.gravity = (sleepScreen ? Gravity.BOTTOM : Gravity.TOP) | Gravity.START;
        headerParams.topMargin = sleepScreen ? 0 : dp(24);
        header.setLayoutParams(headerParams);
        FrameLayout.LayoutParams weatherParams = (FrameLayout.LayoutParams) weather.getLayoutParams();
        weatherParams.gravity = (sleepScreen ? Gravity.BOTTOM : Gravity.TOP) | Gravity.END;
        weatherParams.topMargin = dp(sleepScreen ? 12 : 32);
        weather.setLayoutParams(weatherParams);
        dock.setVisibility(sleepScreen ? View.GONE : View.VISIBLE);
        panelPreview.setVisibility(sleepScreen ? View.GONE : View.VISIBLE);
        StringBuilder bar = new StringBuilder();
        String[] icons = {"HDMI", "◉", "VPN", "↕", "▦", "AirPlay", "●"};
        boolean[] available = {config.showInputsPill && !config.topMenu, config.showNetworkPill && !config.topMenu,
                config.vpnPill && !config.topMenu, config.reorderButton, config.libraryButton && config.appLibrary,
                true, !config.topBarApps.isEmpty()};
        for (int i = 0; i < WidgetAppearance.BUTTONS.length; i++) {
            if (available[i] && WidgetAppearance.button(context, WidgetAppearance.BUTTONS[i])) bar.append(icons[i]).append("   ");
        }
        panelPreview.setText(bar.append("⚙").toString());
        boolean custom = WidgetAppearance.customized(context, sleepScreen);
        header.setAlpha(custom ? 0f : 1f);
        weather.setAlpha(custom ? 0f : 1f);
        if (customPreview != null && previewSleep != sleepScreen) {
            card.removeView(customPreview);
            customPreview = null;
        }
        if (custom && customPreview == null) {
            previewSleep = sleepScreen;
            customPreview = new ModularWidgets(context, sleepScreen, 0.48f);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, sleepScreen ? -1 : dp(116), Gravity.TOP);
            if (!sleepScreen) params.topMargin = dp(25);
            card.addView(customPreview, params);
        }
        if (customPreview != null) {
            customPreview.setVisibility(custom ? View.VISIBLE : View.GONE);
            customPreview.refresh();
            customPreview.set(sleepScreen ? WidgetVisibility.SLEEP_TIME : WidgetVisibility.HOME_TIME, time.getText());
            customPreview.set(sleepScreen ? WidgetVisibility.SLEEP_DATE : WidgetVisibility.HOME_DATE, date.getText());
            customPreview.set(WidgetVisibility.HOME_GREETING, greeting.getText());
            customPreview.set(sleepScreen ? WidgetVisibility.SLEEP_WEATHER : WidgetVisibility.HOME_WEATHER, weather.getText());
        }
        boolean overlays = time.getVisibility() == View.VISIBLE || date.getVisibility() == View.VISIBLE
                || greeting.getVisibility() == View.VISIBLE || weather.getVisibility() == View.VISIBLE;
        scrim.setVisibility(overlays || !sleepScreen ? View.VISIBLE : View.GONE);
    }

    private void updatePreviewClock() {
        if (customPreview == null || previewSleep != sleepScreen) return;
        customPreview.set(sleepScreen ? WidgetVisibility.SLEEP_TIME : WidgetVisibility.HOME_TIME, time.getText());
        customPreview.set(sleepScreen ? WidgetVisibility.SLEEP_DATE : WidgetVisibility.HOME_DATE, date.getText());
    }

    private String tr(String russian, String english) {
        return "ru".equals(context.getResources().getConfiguration().getLocales().get(0).getLanguage()) ? russian : english;
    }

    private String[] buttonLabels() {
        return new String[]{tr("Входы", "Inputs"), tr("Сеть", "Network"), "VPN",
                tr("Порядок", "Reorder"), tr("Приложения", "Library"), "AirPlay",
                tr("Закреплённые", "Pinned apps")};
    }

    private TextView action(String text) {
        TextView view = label(text, 12, 0xDDFFFFFF);
        view.setId(View.generateViewId());
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(dp(14), 0, dp(10), 0);
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
        view.setBackground(focusBackground(0x12FFFFFF));
        return view;
    }

    private void editAppearance(WidgetVisibility widget, String label) {
        WidgetAppearance appearance = WidgetAppearance.read(context, widget);
        String[] positions = {tr("Сверху слева", "Top left"), tr("Сверху по центру", "Top center"),
                tr("Сверху справа", "Top right"), tr("Снизу слева", "Bottom left"),
                tr("Снизу по центру", "Bottom center"), tr("Снизу справа", "Bottom right")};
        String[] choices = {
                tr("Расположение: ", "Position: ") + positions[appearance.position],
                tr("Размер: ", "Size: ") + appearance.size + "%",
                tr("Непрозрачность: ", "Opacity: ") + appearance.opacity + "%",
                tr("Исходный вид", "Original appearance")};
        new AlertDialog.Builder(context).setTitle(label).setItems(choices, (dialog, which) -> {
            if (which == 0) {
                choose(widget, "position", positions, new int[]{0,1,2,3,4,5}, appearance.position, choices[0]);
            } else if (which == 1) {
                choose(widget, "size", new String[]{"60%","80%","100%","125%","150%"},
                        new int[]{60,80,100,125,150}, appearance.size, choices[1]);
            } else if (which == 2) {
                choose(widget, "opacity", new String[]{"25%","50%","75%","100%"},
                        new int[]{25,50,75,100}, appearance.opacity, choices[2]);
            } else {
                SharedPreferences.Editor edit = WidgetVisibility.prefs(context).edit();
                WidgetAppearance.reset(edit, widget);
                edit.apply();
                changed.run();
                renderPreview();
            }
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void choose(WidgetVisibility widget, String field, String[] labels, int[] values, int current, String title) {
        int checked = -1;
        for (int i = 0; i < values.length; i++) if (values[i] == current) checked = i;
        new AlertDialog.Builder(context).setTitle(title).setSingleChoiceItems(labels, checked, (dialog, index) -> {
            WidgetVisibility.prefs(context).edit().putInt(WidgetAppearance.key(widget, field), values[index]).apply();
            changed.run();
            renderPreview();
            dialog.dismiss();
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private TextView segment(int label) {
        TextView view = label(context.getString(label), 14, Color.WHITE);
        view.setId(View.generateViewId());
        view.setGravity(Gravity.CENTER);
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
        view.setOnClickListener(v -> selectScreen(v == sleep));
        view.setOnFocusChangeListener((v, focused) -> styleSegments());
        return view;
    }

    private void styleSegments() {
        if (home == null || sleep == null) return;
        styleSegment(home, !sleepScreen);
        styleSegment(sleep, sleepScreen);
    }

    private void styleSegment(TextView v, boolean selected) {
        v.setSelected(selected);
        v.setTextColor(selected ? 0xFF122031 : Color.WHITE);
        v.setBackground(round(selected ? Color.WHITE : v.hasFocus() ? 0x33FFFFFF : Color.TRANSPARENT,
                9, v.hasFocus()));
    }

    private TextView label(String text, int sp, int color) {
        TextView v = new TextView(context);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }

    private StateListDrawable focusBackground(int color) {
        StateListDrawable drawable = new StateListDrawable();
        drawable.addState(new int[]{android.R.attr.state_focused}, round(0x33FFFFFF, 11, true));
        drawable.addState(new int[]{}, round(color, 11, false));
        return drawable;
    }

    private GradientDrawable round(int color, int radius, boolean focused) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (focused) drawable.setStroke(dp(2), Color.WHITE);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
