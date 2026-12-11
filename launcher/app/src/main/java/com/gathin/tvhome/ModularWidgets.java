package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.EnumMap;

/** Shared six-zone renderer for Home, Sleep and the schematic preview.
 *  Widgets in the same zone stack instead of covering each other. No independent timers or network requests. */
final class ModularWidgets extends LinearLayout {
    private final LinearLayout[] zones = new LinearLayout[6];
    private final EnumMap<WidgetVisibility, TextView> widgets = new EnumMap<>(WidgetVisibility.class);
    private final boolean sleep;
    private final float previewScale;

    ModularWidgets(Context context, boolean sleep, float previewScale) {
        super(context);
        this.sleep = sleep;
        this.previewScale = previewScale;
        setOrientation(VERTICAL);
        setFocusable(false);
        setClipChildren(true);
        int pad = dp(previewScale < 1 ? 8 : 24);
        setPadding(pad, pad, pad, pad);
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(context);
            line.setOrientation(HORIZONTAL);
            addView(line, new LayoutParams(-1, 0, 1));
            for (int col = 0; col < 3; col++) {
                LinearLayout zone = new LinearLayout(context);
                zone.setOrientation(VERTICAL);
                int horizontal = col == 0 ? Gravity.LEFT : col == 1 ? Gravity.CENTER_HORIZONTAL : Gravity.RIGHT;
                zone.setGravity(horizontal | (row == 0 ? Gravity.TOP : Gravity.BOTTOM));
                zone.setPadding(dp(3), 0, dp(3), 0);
                zones[row * 3 + col] = zone;
                line.addView(zone, new LayoutParams(0, -1, 1));
            }
        }
        for (WidgetVisibility widget : sleep ? WidgetVisibility.sleep() : WidgetVisibility.home()) {
            TextView text = new TextView(context);
            text.setTextColor(Color.WHITE);
            text.setShadowLayer(dp(3), 0, dp(1), Color.BLACK);
            text.setMaxLines(2);
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setFocusable(false);
            widgets.put(widget, text);
        }
        refresh();
    }

    void refresh() {
        for (LinearLayout zone : zones) zone.removeAllViews();
        boolean defaults = sleep ? !getResources().getBoolean(R.bool.rtl_menu_bar) : Config.load(getContext()).showGreeting;
        for (WidgetVisibility widget : sleep ? WidgetVisibility.sleep() : WidgetVisibility.home()) {
            TextView text = widgets.get(widget);
            WidgetAppearance appearance = WidgetAppearance.read(getContext(), widget);
            text.setVisibility(widget.enabled(getContext(), defaults) ? VISIBLE : GONE);
            text.setAlpha(appearance.opacity / 100f);
            float base = widget == WidgetVisibility.HOME_TIME ? 42 :
                    widget == WidgetVisibility.SLEEP_TIME ? 64 : 17;
            int minimum = previewScale < 1 ? 4 : 8;
            int maximum = Math.max(minimum + 1, Math.round(base * appearance.size / 100f * previewScale));
            text.setAutoSizeTextTypeUniformWithConfiguration(minimum, maximum, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            text.setGravity(appearance.position % 3 == 0 ? Gravity.LEFT :
                    appearance.position % 3 == 1 ? Gravity.CENTER_HORIZONTAL : Gravity.RIGHT);
            text.setGravity(text.getGravity() | (appearance.position < 3 ? Gravity.TOP : Gravity.BOTTOM));
            zones[appearance.position].addView(text, new LayoutParams(-1, 0, 1));
        }
    }

    void set(WidgetVisibility widget, CharSequence value) {
        TextView view = widgets.get(widget);
        if (view != null && !TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    /** Mirror the existing clocks/date formatting rather than introducing a second clock. */
    void bind(WidgetVisibility widget, TextView... sources) {
        Runnable update = () -> {
            StringBuilder value = new StringBuilder();
            for (TextView source : sources) {
                if (source.getVisibility() != VISIBLE || source.getText().length() == 0) continue;
                if (value.length() > 0) value.append("  ");
                value.append(source.getText());
            }
            set(widget, value);
        };
        for (TextView source : sources) {
            source.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                public void onTextChanged(CharSequence s, int start, int before, int count) { update.run(); }
                public void afterTextChanged(Editable e) {}
            });
        }
        update.run();
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
