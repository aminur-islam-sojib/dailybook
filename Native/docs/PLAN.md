# Daybook — Research & Build Plan

Status: **Phase 0 built, waiting for tests on the phone** (10 Dec 2026). App name: **Daybook**.
Reference: the CoinPie screenshots and backup (`coinpie-backup-2026-12-10.json`, format version 2).
Developer: MERN background, a little React Native.

---

## 1. Goals, as numbers we can check

"Fast" and "good UI" only help if we can measure them. These are our **targets**, to be checked on a release build on the test phone: **Vivo Y11 (2019)** — Snapdragon 439, 3 GB RAM, Android 9, 720p screen. That is a slow phone, which makes it the right one to test on: if it's smooth there, it's smooth everywhere. These are goals, not promises. Spike S3 measures an empty app on this phone first, and if the 1.0 s start target turns out to be impossible even for an empty app, we adjust that one number.

| Metric | Target | How we measure |
| --- | --- | --- |
| Cold start to a usable Home screen | under 1.0 s | `adb shell am start -W`, plus a timestamp when the first screen draws |
| Tap "– Expenses" → sheet open with amount ready to type | under 150 ms, no dropped frames | Perf Monitor / screen recording |
| Tap Save → Home totals and chart updated | under 100 ms | Timestamp log |
| Scrolling a month of transactions | 60 fps, no blank rows | Perf Monitor |
| Switching month / week | under 100 ms | Timestamp log |
| Download size (Play Store AAB) | under 15 MB | Play Console / `bundletool` |
| Memory while idle | under 150 MB | Android Studio profiler |
| Adding an expense | **3 taps + amount typed** (amount → category → Save) | Count it |

---

## 2. Stack (checked against current releases)

| Layer | Choice | Notes |
| --- | --- | --- |
| Framework | **Expo SDK 58** (React Native 0.88, New Architecture, Hermes) | Latest stable, released 15 Oct 2026. Hermes compiles JS to bytecode ahead of time, which speeds startup and saves memory on low-end Android. |
| Language | TypeScript (strict) | |
| Navigation | **Expo Router** | File-based, like Next.js. Since SDK 56 it no longer depends on React Navigation. |
| Database | **expo-sqlite + Drizzle ORM** | Drizzle's `useLiveQuery` re-runs a query when its tables change, so screens update themselves after a save. |
| Settings | **react-native-mmkv** | Synchronous reads, so the theme and text size are known before the first frame and there's no flash of the wrong theme. |
| UI state | **Zustand** | Only for small things like the selected period or sheet open/closed. Data comes from SQLite, not a global store. |
| Lists | **FlashList v2** | Needs the New Architecture, which we have. Pure JS. Legend List is the backup option. |
| Animation | **Reanimated** | Runs animations on the UI thread so they don't stutter. |
| Native components | ~~@expo/ui (Jetpack Compose)~~ **removed** | Tried in spike S1; we use @gorhom/bottom-sheet instead. Removed because it adds Jetpack Compose and Material libraries (several MB) for one screen we didn't use. |
| Chart | **react-native-svg**, hand-drawn donut | No chart library. Only 2 kinds of chart (donut, bars). |
| Icons | `@expo/vector-icons` (MaterialCommunityIcons) | Only the icons we use end up in the build. |
| Font | System Roboto, with tabular (equal-width) numerals for amounts | No custom font to load, so it doesn't slow startup. Numbers stay lined up. |
| Backup | expo-file-system + expo-sharing + expo-document-picker | Imports and exports the CoinPie v2 format. |
| Build | EAS Build → AAB for the Play Store, split APKs for testing | |
| Tests | Vitest for pure logic (money, dates, importer) | The money and date code must be correct, so it gets tests. |

**Not using:** Redux, a UI kit (NativeBase/Tamagui/Paper), chart libraries, Moment.js/date-fns, or WatermelonDB. Each would add size or startup cost for little benefit at this scale.

### Phase 0 results so far

- **Versions installed:** Expo SDK 58.1, React Native 0.88.2, React 19.3, expo-sqlite 58, drizzle-orm 0.45, react-native-mmkv 4.3, @expo/ui 58.1, @gorhom/bottom-sheet 5.2, Reanimated 4.7.
- **Android 9 is supported:** React Native 0.88 needs Android 7+ (minSdk 24).
- **JS bundle:** 4.8 MB of Hermes bytecode (before any real screens). Only one icon font is included.
- **S2 decided — our own live-query hook** (`src/db/live.ts`). Reading Drizzle's `useLiveQuery` source showed it (a) only watches the main table, so joins with categories don't refresh, (b) re-runs once per changed row, and (c) is asynchronous, so the first frame is always empty. Ours runs synchronously on first render, lists its tables, and batches change events. Speed on the Y11 is still to be measured in the Lab.
- **S1 decided: @gorhom/bottom-sheet** (works well on the Y11; @expo/ui removed to save size). **S3** still needs numbers from a release build.
- **Tests:** 34 unit tests (money, dates, keypad, colours, and the real SQL queries run against SQLite in Node). The SQL test already caught one bug (sorting by a column name Drizzle doesn't create).

### Phase 1 results

- Import: pick the backup, see counts, date range and totals, choose "Add to my data" or "Replace my data", then import in one transaction (all or nothing). Importing the same file twice with Add adds nothing.
- Your real backup checked against the screen: November income ৳22,885, expenses ৳18,385, ৳3,000 lent, balance ৳1,500. December income ৳22,000, expenses ৳4,600, ৳60 lent, ৳500 paid back, ৳1,500 carried over, balance ৳19,340. Rony shows as one person owing ৳2,500, Nafis ৳60.
- Home: month switcher (tap the month to come back), Income/Expense/Balance card with carry-over and loans, donut with top 5 categories, loans per person, recent entries by day, currency chips once a second currency has data.
- ৳ is drawn from the icon font everywhere, so it looks the same on every phone.
- The + Income / − Expenses buttons open the Phase 0 sheet as a preview; saving comes in Phase 2.
- **Tests:** 51 unit tests, including the importer (Replace, Add, Add twice, rollback on error) run against real SQLite.

### Phase 2 results

- Add sheet: Expense / Income switch, amount typed on the **phone's number keyboard** (your choice after testing on the Y11; it replaced our own keypad), categories in two rows that scroll sideways, the last-used category already picked. A normal add: open, type the amount, press ✓ on the keyboard.
- Commas count as a decimal point; `+` and `−` sums still work if the keyboard has those keys.
- Date chip opens **Android's own date picker** (weeks start Saturday, "Today" button, no future days); the chip turns dark for a back-dated entry. Replaced our in-sheet calendar, which made the sheet tall and pushed Save down. The note is typed right in its chip.
- Every save, edit and delete shows an Undo bar for 5 seconds.
- Recent list (last 7 days, each day with what was spent and the balance at its end): tap a row to edit it; swipe left to delete it. TalkBack users get a "Delete" action on each row.
- Edit sheet has a delete button; if the entry was deleted meanwhile it says so instead of showing an empty form.
- Tests: 62, including add / edit / delete / undo and the last-used category against real SQLite.
- Still to measure on the Y11: sheet open time (target 150 ms) and the note field with the phone keyboard.

### Phase 3 results

- **Categories screen** (Menu → Categories): Expense / Income tabs. Each row shows its icon, name and how many entries use it. **Reorder** mode shows up/down arrows, and the Add sheet uses the same order.
- **Archived** section (folded away): archived categories leave the Add sheet, but their entries keep their name, icon and colour on Home, in totals, the donut and the recent list. **Restore** puts a category back at the end.
- **New / Edit category:** live preview, name (up to 30 characters; names can't repeat within a type, ignoring case in any alphabet), 17 colours, and **Icons** (63, searchable by everyday words like "bus", "rent", "salary") or **Emoji** (a grid, or type/paste any emoji, including family, skin-tone and flag emoji).
- A used category can only be **archived**; an unused one can be **deleted**. Both show Undo. At least one category of each type always stays.
- Restoring from the editor saves a changed name first, so a name clash is fixed in one step.
- The editor keeps the Save button and the field you're typing in above the keyboard. Dark mode: every colour has an outline and the choice has a ring. TalkBack reads colour names ("Purple") and icon names, and hears errors and Undo bars (which stay 15 s when TalkBack is on).
- **Import (Merge) is now safe after archiving or renaming:** a backup category goes to the matching category, archived ones included, and an empty copy is never added. Importing the same backup twice still adds nothing.
- Reviewed by independent reviewers with adversarial checks; 11 confirmed issues were fixed, and a second review of those fixes caught 6 more (import duplicates, Undo after reordering, non-English name case, dark-mode swatches, keyboard covering fields, unsaved edits lost on Restore, TalkBack labels and announcements, long imported names).
- Tests: 102, including archive/restore/delete/undo, order, names and the import cases against real SQLite.
- Still to check on the Y11: the keyboard on the edit screen (search box and Save button stay visible).

### Phase 4 results

- **Statistics** (Menu → Statistics): **Week** (Saturday → Friday), **Month**, **Year** or **Custom** (From / To with Android's date picker). Arrows move to the period before or after; tap the title to come back to now. The arrow into the future is off.
- A strip with **Income, Expenses and Left over** (or Overspent). These use the same sums as Home: for December 2026 both show ৳22,000 / ৳4,600 with the CoinPie backup.
- **Expenses / Income** switch, then a card with the total, number of entries, the average ("about ৳460 a day"; a month a year in Year view) and the change from before. A period still going on is compared with **the same days** last time (1–10 Dec with 1–10 Nov), so a half month isn't measured against a whole one.
- **Bars:** 7 days for a week, each day for a month, 12 months for a year; a custom range uses days, weeks or months by length. Tap a bar to see its day and amount. A line shows the average.
- **By category:** donut and list as on Home; tap a category to open its detail.
- **Category detail** (from Statistics or from Home's list): the same period picker, total, change, bars in the category's colour, and its entries grouped by day. A pencil opens the category editor. Works for archived categories too.
- Drawn with plain views, no chart library: no app-size cost.
- Tests: 115 (period maths, bars adding up to the total, and Statistics sums equal to Home's).
- Not yet: tapping an entry in category detail to edit it (it lives in the Home sheet for now).

### Phase 5 results

- **Lend & Borrow** (Menu, or Home → Loans → a person / "See everyone"): what everyone owes you and what you owe, then **Open** people (latest first) and **Settled** people. With the CoinPie backup, **Rony is one person who owes you ৳2,500** (the two Ronys were merged at import) and Nafis owes ৳60.
- **Two buttons for everything: I gave / I got.** "I gave" is money that left you (you lent, or paid back); "I got" is money that came to you (you borrowed, or were paid back). Daybook names each record from the balance ("You lent Rony", "Rony paid you back", "You borrowed from…", "You paid … back"), so you never have to pick the right word.
- **Person screen:** the balance per currency, **Settle up** (one tap records the full amount today, with Undo), **Part payment** (form with the direction already chosen and a "Full amount" chip), and the history with the balance after each record. Tap a record to edit or delete it. The pencil renames a person, adds a phone number (tap it to call), or deletes the person with their records (with Undo).
- **Form:** amount on the phone keyboard, person picked from chips or typed (Enter picks an existing name or adds a new person; names can't repeat, ignoring case), date, note, and a line saying what the balance will be after saving.
- Loans still count in Home's balance and never in expenses (tested).
- Tests: 127 (balances per person and currency, history words and running balance, settle up, undo of delete, the merged Rony).

### Phase 6 results

- **Settings** (Menu → Settings): **Theme** System / Light / Dark, **Text size** Small / Normal / Large / Largest with a live preview row, and **Main currency** (the full list; new entries start in it and Home shows it first; saved amounts keep their own currency). All saved in MMKV, so they apply from the first frame.
- **Back up & restore** (Menu → Back up & restore, or Settings → Your data):
  - **Back up now** writes one file, `daybook-backup-YYYY-MM-DD-HHmm.json`, with every category (archived ones too), entry, person and loan record, ids included, plus your settings. On Android you pick a folder the first time (Download is a good choice); Daybook keeps permission for it, so later backups are one tap. "Save to a different folder" changes it. The screen and Settings show the last backup time, and Settings turns it orange after 30 days.
  - **Restore** reads a file, checks every row first (a damaged file is refused with the reason, and nothing changes), shows what's inside (entries, categories, people, loans, dates, currencies), and asks before replacing. It happens in one transaction, brings back the backup's settings, and offers **Undo**. A CoinPie file is recognised and sent to the CoinPie import.
  - **Delete all data** (with a confirm step) empties the database, puts the starter categories back, keeps settings, and offers **Undo**.
- **Done when "Export → wipe → import gives identical data": passed.** A test compares every row of every table, as SQLite stores it, before the backup and after wipe + restore (including an archived category, an emoji category, notes with quotes and emoji, several currencies, a negative date). In the browser with the CoinPie data: back up → delete all → restore gives the same Home and Loans numbers, and a second backup holds exactly the same data as the first.
- No new native packages: saving uses expo-file-system (already in the app) and Android's own folder picker.
- Tests: 144.

### After Phase 6: polish from the first phone build

- **Fixed headers:** every screen's top bar (back button, title, menu) stays in place while the page scrolls.
- **Add sheet:** categories are a 4-column grid that scrolls up and down (two rows plus the top of a third show), instead of a sideways strip.
- **Daybook's own identity:** a logo (orange tile, notebook with a bookmark) used for the app icon, the Android adaptive and themed icons, the splash screen and a new welcome screen. The welcome no longer mentions CoinPie; it has the logo, "Your money, day by day", four short points and a link to restore a Daybook backup. The CoinPie import stays in Menu and Settings.
- **Smaller and faster:** the icon font went from 1.3 MB (all ~7,000 icons) to 19 KB (the ~140 used), so less to load at every start; the app code went from 5.33 MB to 5.16 MB; bundled assets from 1.4 MB to 140 KB; the launcher icon file from 393 KB to 31 KB. Release builds already use R8 minify, resource shrinking and phone CPUs only.

### Second polish round

- **Add sheet:** the category grid has no fixed height any more; every category shows and the sheet grows to fit. (If a very long list plus the open keyboard is taller than the screen, close the keyboard to reach Save, or press the keyboard's ✓ key, which saves.)
- **Animated charts** (Reanimated, on the UI thread, so smooth on the Y11): bars grow up from the baseline one after another (about half a second), slide to their new height when the numbers change, and the average line fades in after them. The donut sweeps round clockwise from 12 o'clock whenever its numbers change (another month, a new entry, Expenses ↔ Income). Android's "Remove animations" setting turns them off.
- **Category detail from the Categories list:** tapping a category in Menu → Categories now opens its detail page (total, change, bars, entries by day, with week / month / year / custom). The pencil there opens the editor. Archived categories open their detail page too.

### Third polish round

- **Today card** on Home, between the month breakdown and Recent (current month only): what was spent and earned today, how many entries, and how today's spending compares with the average of the 7 days before. One SQL query covers all of it (`dayStats`: conditional sums over 8 days, using the `entries_day` index).
- **Recent shows the last 7 days** (today and the 6 days before; for a past month, its last 7 days). No row limit is needed any more, so the old "latest 60 entries" note is gone.
- **Each day in Recent shows its totals:** "Spent ৳X" in orange and "Balance ৳Y", the balance at the end of that day (loans included, the same figure as the Home Balance on the last day). `closingBalances` works it out from the balance before the 7 days plus each day's net.

### Fourth polish round

- **New logo** (the user's design): `assets/brand/daybook-logo-rounded.svg` (welcome screen, splash, favicon) and `daybook-logo-square.svg` (app icon). The adaptive icon is split into the gradient background and the white wallet mark, drawn at 2/3 size so round and squircle launchers show the whole logo; the monochrome layer gives Android 13+ themed icons. `scripts/render-brand.js` makes the PNGs; they were then re-saved with Pillow (all icons together are about 117 KB). In the app, `Logo.tsx` draws the same shapes with react-native-svg (the clasp hole is an even-odd cut, so no masks are needed).
- **Name written "DayBook"** everywhere people read it (Home title, welcome, launcher label, messages). The backup file still says `"app": "Daybook"` so older backups keep restoring.
- **Tap a donut slice** (Home and Statistics) to open that category's detail page, the same as tapping its row. The hole and the grey "other" slice do nothing. Hit-testing is a small pure function (`src/lib/donutHit.ts`) and uses screen coordinates, because the ring's SVG is rotated.

### Phase 7 — Accounts: where the money is (Cash, bKash, Bank)

**Idea.** Every place money sits is an **account** (Cash, bKash, Nagad, Bank, Card…). Every income, expense and loan record belongs to one account. Moving your own money between accounts (cash-in, cash-out, ATM) is a **transfer**: not income, not expense, so statistics stay right. Account balances are computed, never stored, and **all accounts add up to the Home Balance**.

**Decisions (agreed 12 Dec 2026)**

1. A transfer fee (e.g. bKash cash-out charge) is saved as a normal **expense** from the source account, in a "Fees & charges" category, linked to the transfer (editing/deleting the transfer updates/removes it).
2. **Set balance** corrections change the balance but are **not** income or expense.
3. The Add sheet starts on the **last-used account**; the chip row is hidden while there is only one account.
4. Accounts have **no currency of their own**: balances are per currency, like everything else (the Home currency switcher keeps working). Transfers stay within one currency.

**Data**

- `accounts`: id, name, kind (CASH / MOBILE / BANK / OTHER), icon, color, position, archivedAt, createdAt. Account 1 is Cash, made by the migration; it can be renamed but not deleted.
- `transfers`: id, fromAccountId, toAccountId, amount, currency, epochDay, note, feeEntryId (→ entries, set to null if that entry is deleted), createdAt, updatedAt.
- `adjustments`: id, accountId, amount (signed, never 0), currency, epochDay, note, createdAt. Starting balances and "Set balance" corrections.
- `entries.account_id` and `loan_entries.account_id` (existing rows → Cash).
- Account balance up to a day = income − expense − lent + got back + transfers in − transfers out + adjustments. One grouped query (UNION ALL) for all accounts.
- The overall balance (`periodSummary`, Recent's closing balances) adds adjustments; transfers cancel out; fees are already expenses.
- Backup format 2 adds accounts, transfers, adjustments and accountId on entries/loans. Format-1 files and CoinPie imports go into Cash.

**Screens**

- Add sheet and loan form: account chips under the amount (last used first; hidden with one account).
- Home: "Where your money is" card after the summary (balances at the end of the viewed month, so they add up to its Balance) with a Transfer button; tap an account for its page.
- Account page: balance, money in/out for the period, history including transfers, **Set balance**.
- Transfer sheet: from → to, amount, optional fee, date, note.
- Recent: entry rows show the account ("Food · bKash"); transfers as neutral rows, not counted in Spent (fees are).
- Menu → Accounts: add, rename, icon/colour, reorder, archive.
- One-time "Set up your accounts" card: tick Cash / bKash / Nagad / Rocket / Bank / Card and type what's in each now (saved as adjustments).
- Later: Statistics filter by account.

**Cost.** No new libraries; ~4 more glyphs in the icon font. The balance query is indexed and runs only on Home and the account page.

**Steps** (the app works after each)

1. ✅ Data (done 12 Dec 2026): schema + migration, accounts/transfers/adjustments writers, balance queries + tests, backup v2 (v1 still restores), importer and wipe aware of the new tables.
   - Migration `0001_accounts` **rebuilds** `entries` and `loan_entries` (keeping ids and the id counter) instead of `ALTER TABLE … ADD`: SQLite refuses to add a column with REFERENCES and a default while foreign keys are on, and the app turns them on before migrating. A test runs it the phone's way (foreign keys on, one transaction) on a pre-accounts database, and a browser check upgraded real data from version 6f.
   - Code: `src/db/accounts.ts` (writers), `accountBalances()` in `src/db/queries.ts`, tests in `src/db/accounts.test.ts`. Home's summary shows "Balance corrections this month" when there are any.
2. ✅ Add sheet + loans (done 12 Dec 2026): account chips (`src/components/AccountChips.tsx`) under the amount in the Add/Edit sheet and the loan form; hidden while there is only one account.
   - Start account: the one used last **for the same kind of record** (income → usually the bank, expenses → cash or bKash), then the last used for anything, then the first account (`defaultAccountId`). Switching Expense ↔ Income follows that default until the user picks an account. Editing shows the record's own account, even an archived one.
   - Recent rows read "bKash · note" once there is more than one account; the save message names the account.
   - Developer lab → Accounts → "Add bKash and Bank" adds sample accounts, so the chips can be tried before Menu → Accounts (step 5) exists.
3. ✅ Home accounts card, account page, Set balance (done 12 Dec 2026).
   - Home: "Where your money is" (`src/components/home/AccountsCard.tsx`) under the summary, shown once there is more than one account. Balances are at the end of the month shown, so they add up to that month's Balance. A negative balance is in the expense colour; an archived account is listed only while it still holds money.
   - Account page (`src/app/account/[id].tsx`): week / month / year / custom periods and currency chips like Statistics; balance at the end of the period, money in, money out, the starting balance and, separately, balance corrections (they fix the count, so they're not money in or out). History is grouped by day with each day's closing balance: entries, loans ("Given to / Got from"), transfers ("To / From"), corrections. A transfer's fee is listed right under the transfer.
   - Set balance: type what you really have; the difference is saved for today as a correction (`setBalance`), with Undo. A correction can be deleted from the history (with Undo).
   - Developer lab → Accounts → "Move 1,000 Bank → bKash (fee 18.50)" makes a sample transfer until the transfer sheet (step 4) exists.
4. ✅ Transfers (done 12 Dec 2026).
   - "Move money" screen (`src/app/transfer.tsx`): amount, From and To account chips (picking the account already on the other side swaps them; a swap button too), an optional fee, date and note. It shows what both accounts will have afterwards. Opened from the Home accounts card, from an account page (starting from that account), and by tapping a transfer to edit or delete it (with Undo).
   - A new transfer starts on the last pair used (people repeat the same move, e.g. bKash → Cash), otherwise the second account → the first (`defaultTransferPair`).
   - The fee is saved as an expense in "Fees & charges" from the From account, so it counts in Spent; the transfer itself doesn't.
   - Recent shows transfers as grey "bKash → Cash" rows without a sign, with their fee just under them; tap to edit, swipe to delete. On an account page, transfers and loans open their edit screens.
   - The lab's sample-transfer button is gone.
5. ✅ Menu → Accounts and the setup card (done 12 Dec 2026).
   - Menu → Accounts (`src/app/accounts.tsx`): every account with its kind, how many records use it and what it holds today (main currency); Reorder (up/down arrows); Archived section with Restore; "New account"; "Quick setup" while only Cash exists.
   - New / edit account (`src/app/account-edit.tsx`, the pencil on an account's page): name, kind (Cash, Mobile wallet, Bank, Other), icon, colour. An unused account can be deleted, a used one archived (records keep it); both with Undo. The archive note says if the account still holds money (it keeps counting until moved or Set balance to 0). Cash can be renamed but not removed.
   - "Set up your accounts" (`src/app/accounts-setup.tsx`): tick bKash / Nagad / Rocket / Bank / Card, type what each holds now (Cash too). Saved in one go (`setUpAccounts`) as "Starting balance" corrections, so they change the balance but aren't income; Undo removes it all.
   - Home shows a one-time card ("Keep money in bKash or a bank too?") while there is only Cash; "Not now" hides it for good (setting `accountsSetupDismissed`), and it goes away by itself once a second account exists.
   - The lab's Accounts section is gone.
6. (Later) Statistics filter by account.

### Spikes (small experiments in week 1 before committing)

- **S1 — Bottom sheet.** Compare the native `@expo/ui` `ModalBottomSheet` (via its gorhom-compatible wrapper) against `@gorhom/bottom-sheet`. Pass condition: opens in under 150 ms, the keypad/keyboard doesn't push or cover the Save button, and swipe-to-close feels native. Pick the winner.
- **S2 — Live queries.** Check that `useLiveQuery` with a changing month parameter re-runs correctly. There's an open question about this on GitHub. Fallback: a ~20-line hook built on `addDatabaseChangeListener`.
- **S3 — Cold start.** Build an empty release app on SDK 58 and measure it on the low-end phone. This gives the baseline our own code must not make much worse.

---

## 3. How we make it fast

### 3.1 Startup

1. **Keep the first screen small.** Home loads only the summary card, the donut and the category list. Statistics, Categories, Loans, Settings and the emoji grid load the first time you open them.
2. **Read settings synchronously** from MMKV, so the theme is correct on the first frame.
3. **Hide the splash screen only when Home has real data.** No loading spinner flashing in between.
4. **Open the database once** in a top-level provider. Create indexes during migration, not at startup.
5. **No network calls at all.** The app is fully offline.

### 3.2 Data

- **All totals are calculated in SQL** with `SUM … GROUP BY`, never by loading every row into JavaScript.
- **Indexes:** `entries(epoch_day)`, `entries(category_id, epoch_day)`, `loan_entries(person_id)`.
- **Money is whole numbers in paisa** (the same as the backup). Never floating-point.
- **Dates are `epochDay`** (days since 1 Jan 1970, local time). Months and weeks become simple ranges like `BETWEEN a AND b`. No time-zone bugs.
- **Carry-over is calculated** as one query (`SUM` of everything before the month starts), not stored.
- Write helper functions: `monthRange(y, m)`, `weekRange(day)` (weeks run **Saturday → Friday**; day of week = `(epochDay + 4) % 7`, where 0 = Sunday and 6 = Saturday) and `formatMoney(minor, currency)`, all covered by tests.

### 3.3 Rendering

- Each screen subscribes to **one or two queries**, and we pass simple values down to child components.
- Wrap list rows and the donut in `React.memo`. The donut redraws only when its slices change.
- FlashList for any list that can grow (transactions, loans). Use plain views for short fixed lists like the top 5 categories.
- ~~Use our own number keypad inside the Add sheet.~~ Changed after testing on the Y11: the amount now uses the phone's own number keyboard, which you preferred.
- Animate only `transform` and `opacity`, on the UI thread with Reanimated.

### 3.4 Size

- AAB for the Play Store; per-CPU APKs for testing.
- Turn on R8 / resource shrinking in release builds.
- Check what takes space with Android Studio's APK Analyzer after each phase. If something unexpected adds over 1 MB, investigate it.

---

## 4. UI and design system

### 4.1 Visual language (taken from the reference)

| Token | Light | Dark |
| --- | --- | --- |
| `bg` | `#F6F1EA` (cream) | `#121110` |
| `surface` (cards) | `#FFFCF8` | `#1C1A18` |
| `text` | `#141210` | `#F4EFE8` |
| `textMuted` | `#6E655C` | `#A39A90` |
| `primary` / expense | `#FF5A1F` (orange) | `#FF7A45` |
| `income` | `#1FA37A` (green) | `#3CC795` |
| `ink` button | `#141210` | `#F4EFE8` |
| `border` | `#E9DFD3` | `#2B2825` |

- Corner radius: cards **24**, buttons **28** (pill shape), category tiles **16**, inputs **20**.
- Spacing: steps of 4 (4 / 8 / 12 / 16 / 24 / 32).
- Text: page titles 28/700, big amounts 32/700 with tabular numerals, labels 15/500, small text 13/500.
- **Colour always comes with an icon or label** (green dot plus the word "Income"), so the app works for colour-blind users.
- Minimum touch target 48 dp. Bottom buttons sit in the thumb zone.
- No "wallpaper colours" (Material You) option: it needs Android 12+, and the test phone runs Android 9. Our own orange theme is used everywhere.

### 4.2 Motion

- The sheet slides up, about 250 ms with a spring.
- The donut sweeps in once when the screen first opens, about 400 ms. **Not** on every month change; it just morphs to the new values.
- A light vibration (haptic) on Save, and on reaching the end of a swipe.
- Respect the phone's **Reduce motion** setting: turn off sweeps and springs.

### 4.3 Accessibility and text size

- The **Text size** setting scales one base number that all type sizes come from (Small 0.9× / Default / Large 1.15× / Huge 1.3×). Layouts must still work at 1.3×, so long amounts drop to a second line instead of being cut off.
- Every icon button gets an `accessibilityLabel`. The donut gets a spoken summary ("Food 49 percent, ৳1,055…").
- Contrast: body text at least 4.5:1 against its background. Check muted grey on cream; it's the riskiest pair.

---

## 5. UX: what we keep from the reference, and what we improve

### Keep

- The two big **+ Income / – Expenses** buttons fixed at the bottom of Home.
- The month overview card (Income / Expense / Balance) and the "carried over" line.
- Donut + category list, with tabs for Expenses / Income / Loans.
- A category grid with icons in the Add sheet; icon *or* emoji plus colour for new categories.

### Improve (found in the screenshots and backup data)

| Problem in the reference | Our fix |
| --- | --- |
| Amount uses the system keyboard | Kept the phone keyboard (your choice), but it opens straight away and its ✓ key saves |
| Category has to be picked every time | Pre-select the **last-used** category; show the most-used 8 first |
| No way to fix a mistake quickly | After saving, show "Saved ৳120 Food · **Undo**" for 4 s |
| No list of individual transactions on Home | A "Recent" section under the chart, grouped by day, with daily totals |
| Tapping a category leads nowhere useful | Category detail: list of its transactions for the period + total |
| Can't edit or delete an entry easily | Tap a row to edit in the same sheet; swipe left to delete (with Undo) |
| "Rony" appears twice (two separate person records) | Pick from existing people while typing a name; on import, offer to merge people with the same name |
| A "Loan" expense category exists *and* a separate loans feature, so money can be counted twice | Loans live only in Lend & Borrow. On import, ask about entries in the "Loan" category |
| Two expense tiles with a "$" icon and no visible name | Names under tiles shorten with "…" but are never blank; the full name shows on long-press |
| Deleting a category could wipe its history | Archive instead of delete; old entries keep their icon and name |
| Empty first launch | Friendly empty state: "Add your first expense" pointing at the button, plus "Import a backup" |
| Statistics only shows a donut | Add a **bar chart of daily/monthly spending** above the donut, plus "vs last period ▲12%" |
| Notes are rarely used (2 of 113 entries in the backup) | Keep notes optional and small; suggest recent notes as you type |

### Navigation map

```
Home (index)
 ├─ Add / Edit sheet (expense | income)       ← from bottom buttons or tapping a row
 ├─ Category detail  /category/[id]?period=…
 ├─ Statistics       /stats  (Weekly | Monthly | Annual | Custom)
 ├─ Categories       /categories (Expenses | Income) → New/Edit category dialog
 ├─ Lend & Borrow    /loans → /loans/[personId] (history + "Record repayment")
 └─ Settings         /settings (Currency, Theme, Text size, Week starts on, Backup, Restore)
```

Use the same side menu (drawer) as the reference. Home is the place you always come back to.

---

## 6. Data model (matches CoinPie v2 so import is easy)

```ts
categories   (id, name, type: 'EXPENSE'|'INCOME', icon, isEmoji, color: '#RRGGBB',
              position, archivedAt?)            UNIQUE(type, name) for active ones
entries      (id, amount /*minor units*/, currency /*'BDT'*/, categoryId, epochDay, note?, createdAt, updatedAt)
people       (id, name, phone?, createdAt)
loanEntries  (id, personId, dir: 'GAVE'|'GOT', amount /*minor units*/, currency, epochDay, note?, createdAt)
meta         (key, value)                       -- schema version, import history
```

- Income or expense comes from the category (as in the backup), so it's never stored twice.
- Person balance = Σ GAVE − Σ GOT. Positive means "owes you", negative means "you owe".
- **Loans count in the balance** (your decision). Balance = income − expenses − money lent + money paid back to you. Borrowing works the other way: money you borrow raises the balance, and repaying it lowers it. The carry-over from last month uses the same formula. Loans are still **not** expenses, so they never appear in the expense donut or percentages. The Balance card shows a small line underneath, e.g. "Includes ৳60 lent this month", so the number never looks wrong.

### Several currencies

- Each entry and loan record stores its own **currency code** (ISO, e.g. `BDT`, `USD`, `INR`). Amounts are whole numbers in that currency's smallest unit, using a built-in table of decimals (BDT/USD = 2, JPY = 0).
- Settings has a **main currency** (default ৳ BDT). The Add sheet uses the main currency, with a small currency chip next to the amount to change it for one entry. It remembers the last one used.
- **Totals never mix currencies.** Home and Statistics show one currency at a time. If you have entries in more than one, a currency switcher appears at the top (৳ BDT · $ USD). People who only use one currency never see it.
- Loans: a person's balance is shown per currency ("Owes you ৳2,500 + $20").
- Converting everything into one total needs exchange rates, which means internet or typing rates by hand. That's **left out of version 1**; we can add manual rates later if you want a combined total.

### Importing the CoinPie v2 backup

| Backup | Ours | Change needed |
| --- | --- | --- |
| `categories[].color` (Android colour number, e.g. 4294924831) | `#FF5A1F` | Convert: `'#' + (n & 0xFFFFFF).toString(16).padStart(6,'0')` |
| `categories[].icon` (`restaurant`, `bus`, …) | MaterialCommunityIcons name | A lookup table (`restaurant→silverware-fork-knife`, `bus→bus`, …); unknown names get a default icon |
| `categories[].emoji` (true/false) | `isEmoji` | Rename |
| `entries[]` | `entries` | Copy, setting `currency = 'BDT'` (the backup has no currency field) |
| `people[]`, `loanEntries[]` | same | Offer to merge people with the same name; set `currency = 'BDT'` |
| `exportedAt`, `version` | `meta` | Reject versions we don't support with a clear message |

The import runs in **one database transaction**, so it either fully succeeds or changes nothing. Before importing, show a preview: "113 entries, 19 categories, 3 people, 4 loans — 2 Nov → 9 Dec 2026", and ask whether to **Replace** or **Merge**.

Our export uses the same format with `"app": "<our app>"`, so a backup always works with both apps.

---

## 7. Build phases

| Phase | What we build | Done when |
| --- | --- | --- |
| **0. Foundation** | Expo SDK 58 project, theme tokens, Drizzle schema + migrations, money/date helpers with tests, spikes S1–S3 | Spikes decided; helpers 100% tested; empty release build measured |
| **1. Import + Home** | Backup importer with preview; Home with period switcher, summary card, carry-over, donut, category list, recent list | Your real backup shows correct totals (checked by hand against the backup) |
| **2. Add / Edit** | Sheet with the phone's number keyboard, last-used category, date change, note, Undo, edit and swipe-delete | Adding an expense takes 3 taps; meets the 150 ms / 100 ms targets |
| **3. Categories** | List, reorder, archive; New/Edit dialog with Icons / Emoji tabs and colour choice | Archived categories still display correctly in history |
| **4. Statistics** | Weekly/Monthly/Annual/Custom, bars + donut, comparison with last period, category detail | Totals match Home for the same period |
| **5. Lend & Borrow** | People, give/get, repayments, balance per person, settle up | Rony shows as one person with ৳2,500 |
| **6. Settings + export** | Theme (light/dark/system), text size, main currency, backup/restore | Export → wipe → import gives identical data |
| **7. Polish + release** | Empty states, haptics, reduce motion, accessibility pass, app icon/splash, size check, Play Store AAB | Every target in section 1 met on the low-end phone |

---

## 8. Decisions (answered 10 Dec 2026)

| Question | Answer | Effect on the plan |
| --- | --- | --- |
| Platforms | **Android only** | No iOS testing. Android-only native modules are fine to use. |
| App name | Not chosen yet; shortlist below | — |
| Loans in balance | **Yes** | See section 6: balance includes lending and borrowing. Loans stay out of the expense chart. |
| Week starts on | **Saturday** | Weeks run Sat → Fri. Fixed, so no "week start" setting is needed. |
| Currencies | **Several** | Currency stored on every entry and loan; totals per currency; no conversion in v1. |
| Test phone | **Vivo Y11 (2019)** — Snapdragon 439, 3 GB RAM, Android 9 | Above the minimum (Expo SDK 57 needs Android 7+; confirm SDK 58 in Phase 0). No Material You. A slow phone, so every speed target gets tested on it. |

### App name shortlist

Before choosing, search the Play Store for the name to make sure no existing app uses it.

| Name | Meaning / feel |
| --- | --- |
| **Kori** (কড়ি) — *my pick* | The cowrie shell, used as money in old Bengal. Short, unusual, not tied to one currency, and easy to draw as a logo (an orange cowrie shell). |
| **Hisab** (হিসাব) | "Account / reckoning" — the word people already use ("hisab rakha"). Very clear, but probably used by other apps already. |
| **Hisabi** | A friendlier version of Hisab ("someone who keeps good accounts"). Less likely to be taken. |
| **Tonka** | Playful twist on *taka*. Fun, but feels Taka-only, while the app now supports several currencies. |
| **Daybook** | The English accounting term for a daily ledger. Clear to anyone, quite plain. |
| **Pennywise** | Means careful with money, but a well-known horror clown shares the name. Probably avoid. |

Avoid anything close to **Khata** (Khatabook is a large existing brand) and anything with **"Coin"** or **"Pie"** (too close to CoinPie).

## Sources

- [Expo SDK 58 changelog](https://expo.dev/changelog/sdk-58)
- [Expo SDK 56 changelog](https://expo.dev/changelog/sdk-56) / [Expo UI stable announcement](https://expo.dev/blog/expo-ui-stable-sdk-56)
- [Expo UI — Jetpack Compose components](https://docs.expo.dev/versions/v58.0.0/sdk/ui/jetpack-compose/) · [Bottom sheet](https://docs.expo.dev/versions/v58.0.0/sdk/ui/jetpack-compose/bottomsheet/) · [Gorhom-compatible bottom sheet](https://docs.expo.dev/versions/latest/sdk/ui/drop-in-replacements/bottomsheet/) · [Material colours](https://docs.expo.dev/versions/v58.0.0/sdk/ui/jetpack-compose/colors/)
- [Modern SQLite for React Native apps (Expo blog)](https://expo.dev/blog/modern-sqlite-for-react-native-apps)
- [Drizzle — Expo SQLite live queries (v0.31.1)](https://orm.drizzle.team/docs/latest-releases/drizzle-orm-v0311) · [Drizzle discussion on live-query parameters](https://github.com/drizzle-team/drizzle-orm/discussions/2447)
- [FlashList v2 (Shopify Engineering)](https://shopify.engineering/flashlist-v2) · [Best React Native list component (Expo blog)](https://expo.dev/blog/what-is-the-best-react-native-list-component)
- [Expo — Using Hermes](https://docs.expo.dev/guides/using-hermes/) · [Expo — App size](https://docs.expo.dev/distribution/app-size/)
- [OneTap finance app case study (entry flow, usability test)](https://contra.com/p/OE3bL7WE-one-tap-personal-finance-app-concept) · [MacStories — Next expense tracker review](https://www.macstories.net/reviews/how-i-track-my-expenses-next-for-iphone-and-ipad/) · [Spentt case study](https://uxplanet.org/spentt-expense-and-subscription-tracker-ui-ux-case-study-71d12735fa0)
