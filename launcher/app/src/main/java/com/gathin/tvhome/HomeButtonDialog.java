package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.view.KeyEvent;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/** Explicit learn mode lives only in this dialog, never in the background or an accessibility service. */
final class HomeButtonDialog {
    private final Activity host;
    private final HomeButtons buttons;
    private final boolean ru;
    private final Map<String, String> labels = new HashMap<>();

    HomeButtonDialog(Activity host, Config config, boolean ru) {
        this.host = host;
        buttons = new HomeButtons(host, config);
        this.ru = ru;
    }

    private String tr(String russian, String english) { return ru ? russian : english; }

    void show(Executor executor) {
        AlertDialog loading = new AlertDialog.Builder(host)
                .setMessage(tr("Ищем приложения…", "Finding apps…"))
                .setNegativeButton(android.R.string.cancel, null).show();
        // Package queries and other apps' resources are slow on low-memory TVs.
        executor.execute(() -> {
            PackageManager pm = host.getPackageManager();
            for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
                for (ResolveInfo item : pm.queryIntentActivities(query, 0)) {
                    if (item.activityInfo == null || !item.activityInfo.exported) continue;
                    String pkg = item.activityInfo.packageName;
                    if (!buttons.allowedApp(pkg) || labels.containsKey(pkg)) continue;
                    try {
                        labels.put(pkg, item.loadLabel(pm).toString());
                    } catch (RuntimeException removed) {
                        // Package removed or updated during enumeration.
                    }
                }
            }
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed() || !loading.isShowing()) return;
                loading.dismiss();
                menu();
            });
        });
    }

    private void menu() {
        List<String> ids = new ArrayList<>(buttons.assignedIds());
        Collections.sort(ids);
        List<String> rows = new ArrayList<>();
        rows.add(tr("＋  Назначить кнопку", "＋  Assign a button"));
        rows.add(tr("Проверить кнопку", "Test a button"));
        rows.add(buttons.enabled() ? tr("Приостановить все назначения", "Pause all shortcuts")
                : tr("Включить все назначения", "Enable all shortcuts"));
        int firstBinding = rows.size();
        for (String id : ids) rows.add(summary(id));
        new AlertDialog.Builder(host)
                .setTitle(buttons.enabled() ? tr("Кнопки пульта · Главный экран", "Remote buttons · Home screen")
                        : tr("Кнопки пульта · На паузе", "Remote buttons · Paused"))
                .setItems(rows.toArray(new String[0]), (d, index) -> {
                    if (index == 0) capture();
                    else if (index == 1) testButton();
                    else if (index == 2) {
                        buttons.setEnabled(!buttons.enabled());
                        menu();
                    } else edit(ids.get(index - firstBinding));
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void testButton() {
        AlertDialog dialog = new AlertDialog.Builder(host)
                .setTitle(tr("Проверить кнопку", "Test a button"))
                .setMessage(tr("Нажмите кнопку. Если код не появился, сигнал мог не дойти до лаунчера. "
                                + "Попробуйте другую кнопку. Назад — выход.",
                        "Press a button. If no code appears, the key may not reach the launcher. "
                                + "Try another button. Back exits."))
                .setNegativeButton(android.R.string.cancel, null).create();
        dialog.setOnKeyListener((d, code, event) -> {
            boolean accepted = buttons.accepts(event);
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                String id = HomeButtons.id(code, event.getScanCode());
                String pkg = buttons.prefs.getString(id, null);
                String state;
                switch (HomeButtons.check(code, accepted, pkg,
                        pkg != null && buttons.resolve(pkg) != null, buttons.enabled())) {
                    case PROTECTED:
                        state = tr("Системная или неподдерживаемая кнопка", "System or unsupported button");
                        break;
                    case RESERVED:
                        state = tr("Занята темой или настройками пульта", "Reserved by theme or remote settings");
                        break;
                    case FREE:
                        state = tr("Свободна. Можно назначить приложение", "Available for an app");
                        break;
                    case UNAVAILABLE:
                        state = tr("Назначенное приложение недоступно", "Assigned app unavailable");
                        break;
                    case PAUSED:
                        state = tr("На паузе: ", "Paused: ") + labels.getOrDefault(pkg, pkg);
                        break;
                    default:
                        state = tr("Назначено: ", "Assigned: ") + labels.getOrDefault(pkg, pkg);
                }
                dialog.setMessage(tr("Код: ", "Key: ") + code + tr("   Скан: ", "   Scan: ") + event.getScanCode()
                        + "\n" + state + "\n\n" + tr("Нажмите другую кнопку или Назад для выхода.",
                                "Try another button or press Back to exit."));
            }
            return accepted; // Leave D-pad, Back, volume and other system buttons alone.
        });
        dialog.show();
    }

    private String summary(String id) {
        String pkg = buttons.prefs.getString(id, "");
        String name = labels.get(pkg);
        if (name == null) name = pkg + tr(" (недоступно)", " (unavailable)");
        return buttonLabel(id) + "  →  " + name;
    }

    private String buttonLabel(String id) {
        int split = id.indexOf(':');
        int code = Integer.parseInt(id.substring(0, split));
        int scan = Integer.parseInt(id.substring(split + 1));
        String name;
        switch (code) {
            case KeyEvent.KEYCODE_PROG_RED: name = tr("Красная", "Red"); break;
            case KeyEvent.KEYCODE_PROG_GREEN: name = tr("Зелёная", "Green"); break;
            case KeyEvent.KEYCODE_PROG_YELLOW: name = tr("Жёлтая", "Yellow"); break;
            case KeyEvent.KEYCODE_PROG_BLUE: name = tr("Синяя", "Blue"); break;
            default: name = KeyEvent.keyCodeToString(code).replace("KEYCODE_", "").replace('_', ' ');
        }
        if (scan != 0) name += " · " + scan;
        return buttons.available(code, scan) ? name : name + tr(" (занята)", " (reserved)");
    }

    private void capture() {
        if (labels.isEmpty()) {
            Toast.makeText(host, R.string.not_available, Toast.LENGTH_LONG).show();
            return;
        }
        HomeButtons.Press<String> press = new HomeButtons.Press<>();
        AlertDialog dialog = new AlertDialog.Builder(host)
                .setTitle(tr("Нажмите кнопку на пульте", "Press a remote button"))
                .setMessage(tr("Например, цветную кнопку или цифру. Назначение работает только на главном экране. "
                                + "Если телевизор не передаёт нажатие, попробуйте другую кнопку. Назад — отмена.",
                        "Try a colour or number key. Shortcuts work on Home only. "
                                + "If your TV keeps the key, try another one. Back cancels."))
                .setNegativeButton(android.R.string.cancel, null).create();
        dialog.setOnKeyListener((d, code, event) -> {
            if (!buttons.accepts(event)) {
                if (HomeButtons.supported(code)) {
                    if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                        Toast.makeText(host, tr("Кнопка уже занята. Попробуйте другую.",
                                "Reserved button. Try another one."), Toast.LENGTH_SHORT).show();
                    }
                }
                return false; // Back, volume, D-pad, OK and other native keys keep their behaviour.
            }
            String id = HomeButtons.id(code, event.getScanCode());
            return press.handle(event.getAction(), event.getDeviceId(), id, event.getRepeatCount(),
                    event.isCanceled(), () -> id, button -> {
                        d.dismiss();
                        if (buttons.prefs.contains(button)) edit(button);
                        else chooseApp(button);
                    });
        });
        dialog.show();
        dialog.getWindow().getDecorView().getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (!focused) press.cancel();
        });
    }

    private void edit(String id) {
        String[] parts = id.split(":");
        boolean taken = !buttons.available(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        String change = tr("Сменить приложение", "Change app");
        String clear = tr("Снять назначение", "Unassign");
        new AlertDialog.Builder(host).setTitle(summary(id))
                .setItems(taken || labels.isEmpty() ? new String[]{clear} : new String[]{change, clear},
                        (dialog, index) -> {
                            if (!taken && !labels.isEmpty() && index == 0) chooseApp(id);
                            else confirmClear(id);
                        })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void confirmClear(String id) {
        AlertDialog confirm = new AlertDialog.Builder(host)
                .setTitle(tr("Снять назначение?", "Unassign button?"))
                .setMessage(summary(id))
                .setPositiveButton(tr("Снять", "Unassign"), (d, which) -> {
                    buttons.prefs.edit().remove(id).apply();
                    menu();
                }).setNegativeButton(android.R.string.cancel, null).create();
        confirm.setOnShowListener(d -> confirm.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus());
        confirm.show();
    }

    private void chooseApp(String id) {
        List<String> packages = new ArrayList<>(labels.keySet());
        Collator sort = Collator.getInstance();
        packages.sort((a, b) -> {
            int byName = sort.compare(labels.get(a), labels.get(b));
            return byName != 0 ? byName : a.compareTo(b);
        });
        String[] names = new String[packages.size()];
        for (int i = 0; i < packages.size(); i++) {
            String name = labels.get(packages.get(i));
            boolean duplicate = (i > 0 && name.equals(labels.get(packages.get(i - 1))))
                    || (i + 1 < packages.size() && name.equals(labels.get(packages.get(i + 1))));
            names[i] = duplicate ? name + " · " + packages.get(i) : name;
        }
        new AlertDialog.Builder(host)
                .setTitle(buttonLabel(id) + tr(" · Выберите приложение", " · Choose an app"))
                .setSingleChoiceItems(names, packages.indexOf(buttons.prefs.getString(id, "")), (d, i) -> {
                    d.dismiss();
                    String pkg = packages.get(i);
                    if (buttons.resolve(pkg) == null) {
                        Toast.makeText(host, R.string.not_available, Toast.LENGTH_LONG).show();
                        return;
                    }
                    buttons.prefs.edit().putString(id, pkg).apply();
                    menu();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }
}
