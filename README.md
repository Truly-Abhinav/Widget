# Glass Time — liquid-glass screen-time widget (4×3) + analytics dashboard

Native Android (Kotlin). Widget = RemoteViews, dashboard = Jetpack Compose, data = UsageStatsManager/UsageEvents → Room, scheduling = WorkManager.
Target: realme 15 Lite 5G (Android 15). minSdk 29.

## Get the APK
**A. Android Studio:** open this folder → let Gradle sync → Build ▸ Build APK(s) → `app/build/outputs/apk/debug/app-debug.apk`.
**B. No PC setup (GitHub):** push this folder to a new GitHub repo → Actions ▸ "Build APK" → download artifact `GlassTime-apk`.
Install the APK (allow "install unknown apps").

## First run
1. Open Glass Time → *Allow usage access* → enable it.
2. Dashboard ▸ *Add widget to home screen* (or long-press home ▸ Widgets ▸ Glass Time, 4×3).
3. realme: allow background activity + lock the app in Recents so updates keep running.

## How tracking works
- Foreground sessions from `ACTIVITY_RESUMED`/`ACTIVITY_PAUSED`; sessions end on screen-off/shutdown; launcher + SystemUI excluded.
- Sessions are clipped to the day and split across hour boundaries (unit-tested: `SplitIntoHoursTest`).
- App "open" = arriving at an app from another app, the launcher or after screen-off.
- Today + yesterday are recomputed every 15 min (WorkManager, skipped on low battery), on midnight (exact-delay work), boot, app update and clock/timezone changes.
- Android only keeps ~7–10 days of events; older history exists only for days this app has recorded. Days with no recorded data are shown as "No data", never as zero usage.
- "vs yesterday" compares today so far with yesterday up to the same time of day.
- Widget blur: home-screen widgets cannot blur the wallpaper behind them; the glass look is layered translucency, highlights and edge strokes.
