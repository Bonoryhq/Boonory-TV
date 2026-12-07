# Changelog / Патчноуты

## v3.8 (2026-12-07)
**English:**
- Merged stability & QA fixes (PR #1): proper WMO weather codes, parallel download target locking, pack delete confirmation with safe Cancel focus, Android SAF local file picker, strict OTA APK verification, accessibility `contentDescription` on app cards, and media lifecycle guards.
- Added manual weather city override support (`WeatherWidget.setManualLocation`) alongside geolocation.

**Русский:**
- Влиты исправления стабильности и QA (PR #1): корректные коды погоды WMO, фиксация целевого набора при параллельных загрузках, подтверждение удаления набора с безопасным фокусом на «Отмена», импорт файлов через системный Android SAF, строгая проверка OTA APK, `contentDescription` для карточек и защита жизненного цикла видеослоя.
- Добавлена поддержка ручного выбора города для погоды без хардкода в коде.

---

## v3.7 (2026-12-07)
**English:**
- Added built-in OTA auto-updater via GitHub Releases (`Bonoryhq/Boonory-TV`) with update notifications, release notes, and one-click APK installation.
- Fixed spontaneous first-tile app launch caused by orphaned `ACTION_UP` key events when waking from sleep or closing dialogs.
- Full English & Russian localization for the Apple tvOS side panel, wallpaper packs, and weather widget.

**Русский:**
- Добавлена встроенная система обновлений через GitHub Releases (`Bonoryhq/Boonory-TV`) с уведомлением о новой версии, просмотром патчноутов и установкой APK прямо с ТВ.
- Исправлен баг со спонтанным запуском первого приложения (Lampa) от «осиротевшего» `ACTION_UP` при выходе из сна или закрытии окон.
- Полная двуязычность (RU / EN) боковой панели, наборов обоев и виджета погоды.

---

## v3.6 (2026-12-07)
- Initial **Boonory TV** release with Apple tvOS-style side panel, live video wallpapers (`MP4`/`MOV`/`WebM`), separate Home & Sleep packs, online live catalog with filters/preview/search/`18+`, audio volume & rotation controls, geolocation weather, and bundled default assets.
