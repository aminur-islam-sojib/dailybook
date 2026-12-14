# DayBook in Kotlin — plan

The React Native app (Expo) works, but its release APK is 35 MB (arm64 only).
DayBook is being rewritten as a native Kotlin + Jetpack Compose app in
`kotlin/`. It must look and behave exactly like the React Native app and read
the same backups. Phase 1's release APK is **under 1 MB**; phase 2's is 1.3 MB, phase 4's 1.4 MB, phase 5's 1.4 MB, phase 6's 1.5 MB; with Google Drive backup 1.74 MB.

## Decisions

| Topic | Decision |
| --- | --- |
| UI | Jetpack Compose, **foundation only** (no Material 3): our own pills, cards and chips, styled like the React Native app. Smaller, and nothing to undo. |
| Where | `kotlin/` in this repo. Never `android/` (Expo makes that folder, and AGENTS.md forbids editing it). |
| App id | `app.daybook`, name "DayBook" (phases 1–5 used `app.daybook.kt` / "DayBook K" so it installed next to the React Native app). |
| Code package | `app.daybook` (doesn't change in phase 6). |
| Android | minSdk 26 (Android 8), targetSdk 36, compileSdk 37.2. |
| Database | Android's own SQLite through `SQLiteOpenHelper`, **not Room**. Same tables, columns and indexes as `drizzle/0000` + `0001`, so the React Native SQL ports as it is. Room can't declare the partial unique indexes (`… WHERE archived_at IS NULL`), and no Room means no KSP and a smaller, faster build. Android 8/9 have SQLite 3.19/3.22: no UPSERT, no window functions. |
| JSON | kotlinx.serialization JSON *trees* (`JsonElement`), no compiler plugin, no reflection. |
| Settings | SharedPreferences, same keys and defaults as the React Native MMKV settings. |
| Icons | The same cut-down icon font (`src/icons/daybook-icons.ttf`, 19 KB), as `res/font/daybook_icons.ttf`. `ui/Glyphs.kt` is generated from `src/icons/glyphmap.json`. |
| Text | System font (Roboto), the same sizes and weights as `src/theme/tokens.ts`; tabular digits. |
| Charts | Drawn by hand with Compose Canvas (donut, bars). No chart library. |
| DI / navigation | No Hilt, no navigation library: `ui/Navigation.kt` keeps a back stack of screen names (Home at the bottom), slides screens in from the right, and Back pops one. |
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
2. **Home** ✅ — summary card, donut, Today, Recent (entries and transfers),
   Add sheet, edit and delete entries (swipe or the bin), Undo snackbar,
   menu (later screens show "Coming soon"), restore screen.
3. **Categories and Statistics** ✅ — category list and editor (icons, emoji,
   colours, reorder, archive, delete, Undo), Statistics (week/month/year/custom,
   bars, comparison with the period before), category detail.
4. **Loans** ✅ — people, gave/got, balances, loan editor.
5. **Accounts** ✅ — accounts card, account page, Set balance, Move money
   (transfers with fee), accounts setup, Menu → Accounts.
6. **Settings and finish** ✅ — settings, backup to a folder and restore,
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
phone checklist. Unzip at the repo root (it replaces `kotlin/` and this
file), commit, and push to `main`.

## Phase 1 log

- Phase 1 was checked against the React Native code on a backup made from
  real data, kept on the computer and never committed. Both apps gave the
  same monthly totals and account balances (8 periods, 2 currencies), and
  the backup text came back byte for byte.
- Known small difference until phase 6: a CoinPie file is recognised by
  `"app": "CoinPie", "version": 2`. The React Native app also checks every
  row.

## Phase 2 log

- Live data: `rememberQuery(keys) { … }` reads on the main thread, like the
  React Native app, and reads again after every database write
  (`DayBookDb.changes` goes up once per outermost `write {}`).
- The Add / Edit sheet uses the phone keyboard (numbers, `+` and `-`), like
  the React Native sheet. `lib/Keypad.kt` is ported with its tests, ready for
  an on-screen keypad later.
- Not active until their phase: tapping a category in the breakdown (done
  in phase 3), a person in Loans (done in phase 4), an account, a transfer, Move money and the accounts
  setup card (done in phase 5). The accounts card shows only with 2+ accounts, as in the
  React Native app.
- "Back up & restore" in the menu opens the phase 1 restore screen (restore,
  counts, theme, text size) until phase 6 brings backups to a folder.
- New tests: `KeypadTest` (keypad and donut taps), `EntriesTest` (entries,
  transfers' delete and Undo), `QueriesTest` (the React Native
  `queries.test.ts` data, with made-up people), and `ScreenTest` (Home light
  and dark, welcome, Add sheet with a real save and Undo snackbar, Edit
  sheet, menu, restore). 76 tests.

## Phase 3 log

- New: `lib/Period.kt` (periods, bars, comparison), `lib/CategoryIcons.kt`
  (63 icons, 67 emoji, search, first emoji, name rules), `data/Categories.kt`
  (create, edit, reorder, archive/restore, delete/undelete), and the
  statistics queries `dailyTotals`, `typeTotal`, `categoryEntries`.
- Screens: Categories, category editor, Statistics, category detail. Menu →
  Categories and Statistics now work, and a category in Home's breakdown
  opens its detail page for that month.
- Navigation routes carry arguments ("category?id=3&kind=month&start=…"), so
  the back stack still saves as plain strings.
- `firstEmoji` keeps emoji whole by hand (skin tones, ZWJ families, flags,
  keycaps) instead of the platform's grapheme breaker, which is older on
  Android 8/9.
- Same as the React Native app: in Custom the From / To chips are narrow on
  a 360 dp phone, so long dates are cut with "…".
- Tests ported: `period.test.ts`, `categoryIcons.test.ts`,
  `categories.test.ts` and the statistics part of `queries.test.ts`, plus
  screen tests for the new screens. 123 tests.

## Phase 4 log

- New: `data/Loans.kt` (people, balances per currency, history with a
  running balance, add/edit/delete with Undo, delete a person with all
  their records, settle up) and `lib/LoanWords.kt` ("Owes you ৳2,500 + $20").
- Screens: Lend & Borrow (what you'll get and give, open people, settled
  people), a person (balance per currency, Settle up, Part payment, history,
  edit name and phone, delete with Undo, tap the phone to dial), and the
  loan editor (I gave / I got, amount, Full amount, account, person search or
  add, date, note, what the balance will be after).
- Menu → Lend & Borrow works. In Home's Loans tab a person opens their page
  and "See everyone" / "Lend & Borrow" opens the list.
- `AccountChips` and the new `Avatar` moved to `ui/Shared.kt`; `TextInput`
  can now take a background, keyboard type, focus and an Enter action.
- Not ported yet: the React Native test that imports a CoinPie sample and
  merges two people with the same name. It comes with the CoinPie import in
  phase 6.
- Tests ported: `loans.test.ts` (all but the import case above) and
  `loanWords.test.ts`, plus screen tests (first loan, person + settle up +
  edit record, edit and delete a person with Undo, Home's Loans tab). 139
  tests.

## Phase 5 log

- New: `data/Accounts.kt` — accounts (create, edit, archive/restore,
  reorder, delete with Undo, quick setup with Undo, Set balance as a
  correction) and `Transfers` (moved here from `Entries.kt`; a fee is saved
  as a "Fees & charges" expense that follows the transfer when it is edited
  or deleted). `Queries.accountBalance` and `Queries.accountActivity`.
- Screens: Accounts (Reorder, Quick setup, Archived), an account page
  (period, currency, balance with money in/out, starting balance and
  corrections, day-by-day history with running balance, Set balance, Move
  money), the account editor (name, kind, icon, colour, archive, delete),
  Move money / Edit transfer (from/to with swap, fee, date, note, "will
  have" preview), and Set up your accounts (tick bKash/Nagad/Rocket/Bank/Card,
  type what each holds).
- Home: the setup card (Not now / Set up accounts), account rows open the
  account, "Move money" in the accounts card, and transfer rows in Recent
  open the transfer. Menu → Accounts works.
- Not ported: the React Native drizzle migration test (the Kotlin app has its
  own schema).
- Tests ported: `accounts.test.ts` (22 cases), plus screen tests (setup from
  Home, Menu → Accounts → Set balance, Move money from Home, transfer row
  opens its editor, new account then delete). 166 tests.

## Phase 6 log

- New: `data/CoinPie.kt` (read and check a CoinPie v2 file, summary,
  rows to import), `data/CoinPieImport.kt` (replace or merge, in one
  transaction), `data/BackupFiles.kt` (Android's file and folder pickers, no
  storage permission), and the last backup kept in `meta`.
- Screens: Settings (theme, text size with preview, main currency, links to
  backup and import), Back up & restore (back up to a remembered folder,
  restore with a preview and Undo, delete all data with Undo), Import
  CoinPie backup (preview, merge same-name people, keep or drop "Loan"
  entries, add to or replace data). They replace the phase 1 restore screen.
- The DayBook reader now spots a CoinPie file by checking every row, like
  the React Native app.
- The app is now `app.daybook` / "DayBook", version 0.1.0. It is signed with
  the build computer's debug key, so it can't install over the React Native
  app: back up, uninstall, install, restore.
- Not ported: the React Native "Developer lab" menu item (a phase 0 tool).
- Tests ported: `coinpie.test.ts`, `importBackup.test.ts`, the CoinPie and
  last-backup cases of `db/backup.test.ts`, the two-same-name-people case of
  `loans.test.ts` and `folderLabel`, all with made-up names; plus screen
  tests (settings, back up + delete + restore + Undo, CoinPie file on the
  restore card, CoinPie import). 192 tests.

## Google Drive backup (after phase 6)

- Back up & restore has a **Google Drive** card: sign in with Google, back
  up (only when tapped), restore from a list of backups (with the same
  preview and Undo), and sign out. Files go to Drive's hidden app folder, and
  the newest 10 are kept.
- `data/GoogleAuth.kt`: Google's Authorization API (play-services-auth
  22.0.0), asking only for `drive.appdata` and email. `data/Cloud.kt`: the
  Drive v3 REST calls over plain HTTPS, with no Drive client library.
  `Cloud.auth` and `Cloud.store` are swapped for fakes in tests.
- The INTERNET permission is used only for this. Settings now says "Nothing
  leaves it unless you back up to Google Drive."
- Release signing: `kotlin/keystore.properties` (never committed) points to
  your key; without it, release builds use the debug key. Setup steps,
  including Google Cloud, are in `docs/RELEASE-KEY-AND-DRIVE.md`.
- APK: 1.5 MB → 1.74 MB. Tests: Drive file parsing, keeping the newest 10,
  and a screen test (sign in, back up, renew an expired token, restore, sign
  out). 195 tests.
