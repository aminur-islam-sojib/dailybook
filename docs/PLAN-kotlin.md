# DayBook in Kotlin — plan

The React Native app (Expo) works, but its release APK is 35 MB (arm64 only).
DayBook is being rewritten as a native Kotlin + Jetpack Compose app in
`kotlin/`. It must look and behave exactly like the React Native app and read
the same backups. Phase 1's release APK is **under 1 MB**.

## Decisions

| Topic | Decision |
| --- | --- |
| UI | Jetpack Compose, **foundation only** (no Material 3): our own pills, cards and chips, styled like the React Native app. Smaller, and nothing to undo. |
| Where | `kotlin/` in this repo. Never `android/` (Expo makes that folder, and AGENTS.md forbids editing it). |
| App id | `app.daybook.kt`, name "DayBook K", while in development, so it installs next to the React Native app (`app.daybook`). Phase 6 switches to `app.daybook` / "DayBook". |
| Code package | `app.daybook` (doesn't change in phase 6). |
| Android | minSdk 26 (Android 8), targetSdk 36, compileSdk 37.2. |
| Database | Android's own SQLite through `SQLiteOpenHelper`, **not Room**. Same tables, columns and indexes as `drizzle/0000` + `0001`, so the React Native SQL ports as it is. Room can't declare the partial unique indexes (`… WHERE archived_at IS NULL`), and no Room means no KSP and a smaller, faster build. Android 8/9 have SQLite 3.19/3.22: no UPSERT, no window functions. |
| JSON | kotlinx.serialization JSON *trees* (`JsonElement`), no compiler plugin, no reflection. |
| Settings | SharedPreferences, same keys and defaults as the React Native MMKV settings. |
| Icons | The same cut-down icon font (`src/icons/daybook-icons.ttf`, 19 KB), as `res/font/daybook_icons.ttf`. `ui/Glyphs.kt` is generated from `src/icons/glyphmap.json`. |
| Text | System font (Roboto), the same sizes and weights as `src/theme/tokens.ts`; tabular digits. |
| Charts | Drawn by hand with Compose Canvas (donut, bars). No chart library. |
| DI / navigation | No Hilt. Navigation decided in phase 2 (likely a small hand-made back stack). |
| Money | `Long` minor units. Same formatting and parsing as `src/lib/money.ts`. |
| Dates | Epoch days (`Int`), weeks start on Saturday. Same as `src/lib/date.ts`. |
| First goal | An exact copy of the React Native app. Improvements come after. |

## Versions

AGP 9.5.3 (built-in Kotlin), Kotlin 2.5.0, Gradle 9.9.4, Compose BOM
2026.12.00, activity-compose 1.13.0, core-ktx 1.19.1, lifecycle 2.11.1,
kotlinx-serialization-json 1.13.0, coroutines 1.11.0. Tests: JUnit 4.13.2,
Robolectric 4.18.1, androidx.test core 1.7.0. All in
`kotlin/gradle/libs.versions.toml`.

## Layout

```
kotlin/
  app/src/main/java/app/daybook/
    DayBookApp.kt        Application: one database, settings
    MainActivity.kt
    lib/                 Currency, Money, Dates (ports of src/lib)
    data/                Models, DayBookDb (schema, seed), BackupFormat,
                         BackupStore (restore/wipe), Queries, Settings
    ui/                  Theme, components, Glyphs, screens
  app/src/test/          JVM + Robolectric tests, made-up data only
```

## Phases

Every phase builds, installs and works on its own. Money logic gets tests.

1. **Foundation** ✅ — project, theme (light/dark, text size), icon font,
   app icon, database (same schema, Cash, starter categories), money/date
   utilities, backup format 1 and 2 (read, check, write), restore in one
   transaction. A check screen: restore a backup, see this month's totals,
   account balances, counts and categories, to compare with the React
   Native app.
2. **Home** — summary card, donut, Today, Recent (entries and transfers),
   Add sheet with keypad, edit and delete entries.
3. **Categories and Statistics** — category list and editor (icons, emoji,
   colours, archive), Statistics (week/month/year, bars), category detail.
4. **Loans** — people, gave/got, balances, loan editor.
5. **Accounts** — accounts card, account page, Set balance, Move money
   (transfers with fee), accounts setup, Menu → Accounts.
6. **Settings and finish** — settings, backup to a folder and restore,
   CoinPie import, polish, size check, switch to `app.daybook` / "DayBook".

## Testing

- `./gradlew testDebugUnitTest` runs every test on the computer: plain JVM for
  `lib/` and backup parsing, Robolectric (real SQLite) for the database and
  screens.
- The React Native tests are ported case by case (`money.test.ts`,
  `date.test.ts`, `backup.test.ts`, `db/backup.test.ts`, …).
- `small-backup.json` is a made-up backup written exactly like
  `JSON.stringify`. The Kotlin app must write it back character for character.
- `ScreenTest` draws screens at the test phone's size (360×760 dp). Set the
  env var `DAYBOOK_SHOTS=/some/folder` to save PNGs.
- Never put real backups in tests or in the repo.

## Delivery

Each phase comes as a zip of `kotlin/` plus this file, a ready APK, and a
phone checklist. Replace the `kotlin/` folder in the repo, commit, and push to
`dev`.

## Phase 1 log

- Phase 1 was checked against the React Native code on a backup made from
  real data, kept on the computer and never committed. Both apps gave the
  same monthly totals and account balances (8 periods, 2 currencies), and
  the backup text came back byte for byte.
- Known small difference until phase 6: a CoinPie file is recognised by
  `"app": "CoinPie", "version": 2`. The React Native app also checks every
  row.
