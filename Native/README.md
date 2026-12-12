# Daybook

A fast, offline daily expense and income tracker for Android.
Built with Expo SDK 58 (React Native 0.88), SQLite + Drizzle, MMKV.

The full plan is in [`docs/PLAN.md`](docs/PLAN.md).

## Project layout

```
src/
  entry.ts        app start (entry.web.ts: browser version)
  app/            screens (Expo Router: every file is a route)
    _layout.tsx   root: theme, database startup, splash screen
    index.tsx     Home: month switcher, summary, Expenses/Income/Loans, recent entries
    import.tsx    import a CoinPie backup (preview, then Add or Replace)
    menu.tsx      menu
    categories.tsx     category list: reorder, archived ones, restore
    category-edit.tsx  new / edit category: name, colour, icon or emoji, archive or delete
    stats.tsx          Statistics: week / month / year / custom, totals, bars, by category
    category/[id].tsx  one category's entries, total and bars for a period
    loans/index.tsx    Lend & Borrow: what you'll get / give, open and settled people
    loans/[id].tsx     one person: balance, settle up, part payment, history
    loan-edit.tsx      add / edit a loan record (I gave / I got, person, amount, date, note)
    settings.tsx       theme, text size, main currency, links to backup and import
    backup.tsx         back up to a file, restore from one (with Undo), delete all data
    lab.tsx       developer lab for the Phase 0 tests (removed before release)
  components/     shared UI (AppText, Money, Donut, CategoryIcon, Snackbar, PillButton, …)
    entry/        the Add / Edit sheet
    home/         the Home screen's cards
    stats/        bar chart, period picker, trend card (Statistics and category detail)
  db/             schema, connection, live queries, queries, entries, categories, loans, backup + restore, CoinPie import, seed data
    testing/      runs the real queries on Node's SQLite for the tests
  lib/            pure logic with tests: money, currency, dates, keypad, colour, category icons, periods, CoinPie backups, the Daybook backup format
    testing/      a made-up sample backup used by the tests
  icons/          Daybook's icon font: only the icons the app uses (made by `npm run icons`)
  storage/        settings (MMKV)
  theme/          colours, spacing, text sizes, ThemeProvider
  perf/           startup timing
drizzle/          generated SQL migrations (don't edit by hand)
scripts/          build-icons.mjs: makes src/icons from the names used in src/
assets/brand/     the Daybook logo as SVG (app icon, splash and welcome screen use it)
```

## Icons

Icons come from MaterialCommunityIcons, cut down to the ~140 the app uses
(1.3 MB font → 19 KB). Using a new icon name gives a TypeScript error until
you rebuild the font (needs `pip install fonttools` once):

```bash
npm run icons
```

## Everyday commands

```bash
npm test               # unit tests (money, dates, keypad, real SQL queries, backup import, add/edit/delete)
npm run typecheck      # TypeScript
npx expo lint          # lint
npm run db:generate    # after changing src/db/schema.ts: creates a new migration
```

## Preview in your browser (quickest)

```bash
npm run web
```

It opens in your browser. To see it at phone size, open Chrome DevTools
(F12), click the phone/tablet icon and choose a phone size (360 × 772 is
close to the Vivo Y11). Saved code changes appear instantly.

- Use it for **layout, colours, text and dark mode**. Not for speed, and not
  for Android-only parts (the native bottom sheet, vibration).
- Data is saved in that browser, separate from your phone.
- Empty screen? Use **Lab → +5,000 test rows** to fill it with sample data.
- Use **Chrome or Edge**. The browser version of SQLite needs a modern browser.

## Running it on your phone

This app uses native modules (MMKV, SQLite), so the **Expo Go app won't
work**. You need your own build. Two ways:

### Option A: cloud build with EAS (no Android Studio needed)

1. Create a free account at expo.dev.
2. Log in and build an installable APK:
   ```bash
   npx eas-cli@latest login
   ```
   ```bash
   npx eas-cli@latest build -p android --profile development
   ```
3. Open the link it prints on the phone and install the APK.
4. Start the dev server on your computer (phone on the same Wi-Fi) and open the app:
   ```bash
   npx expo start --dev-client
   ```

For **speed measurements** use a release build instead, because development builds are several times slower:
```bash
npx eas-cli@latest build -p android --profile preview
```

### Option B: local build (Android Studio installed, phone connected by USB)

Turn on USB debugging on the phone (Settings → About phone → tap "Software
version" 7 times → Developer options → USB debugging), then:
```bash
npx expo run:android
```
Release build for measurements:
```bash
npx expo run:android --variant release
```

## Phase 0 tests on the Vivo Y11

Open the flask button on Home → **Lab**, using a **release** build.

| Test | What to do | Write down |
|---|---|---|
| S3 Startup | Force-stop the app, open it, open Lab. Also run `adb shell am start -W -n app.daybook/.MainActivity` (TotalTime). Repeat 3×. | "JS start → Home drawn", TotalTime |
| S2 Database | Tap **+5,000 test rows**, then **Time month query**, then **Delete test rows**. | Insert time, "Write → screen updated", query avg |
| Theme | Try dark mode and 1.3× text. | Anything cut off or hard to read |
