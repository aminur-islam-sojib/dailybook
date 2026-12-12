import { BottomSheetBackdrop, type BottomSheetBackdropProps, BottomSheetModal, BottomSheetView } from '@gorhom/bottom-sheet';
import { router } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { useCallback, useMemo, useRef, useState } from 'react';
import { Keyboard, Pressable, StyleSheet, View } from 'react-native';
import { ScrollView } from 'react-native-gesture-handler';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { EntrySheet, type EntrySheetRequest } from '@/components/entry/EntrySheet';
import { BOTTOM_ACTIONS_HEIGHT, BottomActions } from '@/components/home/BottomActions';
import { AccountsCard } from '@/components/home/AccountsCard';
import { AccountsSetupCard } from '@/components/home/AccountsSetupCard';
import { BreakdownCard } from '@/components/home/BreakdownCard';
import { PeriodSwitcher } from '@/components/home/PeriodSwitcher';
import { RecentList } from '@/components/home/RecentList';
import { SummaryCard } from '@/components/home/SummaryCard';
import { TodayCard } from '@/components/home/TodayCard';
import { WelcomeCard } from '@/components/home/WelcomeCard';
import { IconButton } from '@/components/IconButton';
import { useLiveQuery } from '@/db/live';
import { currenciesInUse, hasAnyData, periodSummary } from '@/db/queries';
import { getCurrency } from '@/lib/currency';
import { addMonths, fromEpochDay, MONTHS_LONG, monthRange, today } from '@/lib/date';
import { markFirstFrame } from '@/perf/startup';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

export default function Home() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const [mainCurrency] = useSetting('mainCurrency');

  // Which month is shown.
  const todayDay = today();
  const now = fromEpochDay(todayDay);
  const [ym, setYm] = useState({ year: now.year, month: now.month });
  const isCurrent = ym.year === now.year && ym.month === now.month;
  const range = useMemo(() => monthRange(ym.year, ym.month), [ym.year, ym.month]);
  const monthName = MONTHS_LONG[ym.month - 1]!;
  const prevMonthName = MONTHS_LONG[addMonths(ym.year, ym.month, -1).month - 1]!;

  // Which currency is shown (a switcher appears once a second currency has data).
  const loadCurrencies = useCallback(() => currenciesInUse(mainCurrency), [mainCurrency]);
  const currencies = useLiveQuery(['entries', 'loan_entries', 'transfers', 'adjustments'], loadCurrencies);
  const [picked, setPicked] = useState<string | null>(null);
  const currency = picked && currencies.includes(picked) ? picked : mainCurrency;

  const anyData = useLiveQuery(['entries', 'loan_entries', 'transfers', 'adjustments'], hasAnyData);
  const loadSummary = useCallback(() => periodSummary(currency, range), [currency, range]);
  const summary = useLiveQuery(['entries', 'categories', 'loan_entries', 'adjustments'], loadSummary);

  // Add / Edit sheet. `opened` remounts the form each time so it starts fresh.
  const sheet = useRef<BottomSheetModal>(null);
  const [request, setRequest] = useState<{ opened: number; value: EntrySheetRequest } | null>(null);
  const openSheet = useCallback((value: EntrySheetRequest) => {
    setRequest((p) => ({ opened: (p?.opened ?? 0) + 1, value }));
    sheet.current?.present();
  }, []);
  const closeSheet = useCallback(() => sheet.current?.dismiss(), []);
  const onEdit = useCallback((id: number) => openSheet({ mode: 'edit', id }), [openSheet]);
  const renderBackdrop = useCallback(
    (p: BottomSheetBackdropProps) => <BottomSheetBackdrop {...p} appearsOnIndex={0} disappearsOnIndex={-1} />,
    [],
  );

  const onLayout = useCallback(() => {
    markFirstFrame();
    SplashScreen.hide();
  }, []);

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]} onLayout={onLayout}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        {/* The welcome screen shows the name large, so the bar keeps only the menu. */}
        {anyData ? (
          <AppText variant="title" accessibilityRole="header">
            Day<AppText variant="title" color={t.c.primary}>Book</AppText>
          </AppText>
        ) : (
          <View />
        )}
        <IconButton icon="menu" label="Menu" onPress={() => router.push('/menu')} />
      </View>
      <ScrollView
        contentContainerStyle={[
          styles.content,
          { paddingTop: 4, paddingBottom: insets.bottom + BOTTOM_ACTIONS_HEIGHT + 16 },
        ]}
      >
        {!anyData ? (
          <WelcomeCard />
        ) : (
          <>
            <PeriodSwitcher
              year={ym.year}
              month={ym.month}
              isCurrent={isCurrent}
              onPrev={() => setYm((p) => addMonths(p.year, p.month, -1))}
              onNext={() => setYm((p) => addMonths(p.year, p.month, 1))}
              onToday={() => setYm({ year: now.year, month: now.month })}
            />

            {currencies.length > 1 ? (
              <View style={styles.chips}>
                {currencies.map((code) => {
                  const active = code === currency;
                  return (
                    <Pressable
                      key={code}
                      onPress={() => setPicked(code)}
                      accessibilityRole="button"
                      accessibilityState={{ selected: active }}
                      style={[styles.chip, { borderRadius: t.radius.full, backgroundColor: active ? t.c.ink : t.c.surface }]}
                    >
                      <AppText variant="small" color={active ? t.c.onInk : t.c.text}>
                        {getCurrency(code).symbol} {code}
                      </AppText>
                    </Pressable>
                  );
                })}
              </View>
            ) : null}

            <SummaryCard summary={summary} currency={currency} previousMonthName={prevMonthName} />
          
           
            <BreakdownCard currency={currency} range={range} monthName={monthName} />
            {isCurrent ? <TodayCard currency={currency} day={todayDay} /> : null}
            <AccountsSetupCard />
            <AccountsCard currency={currency} range={range} />
            {/* A past month shows its own last 7 days. */}
            <RecentList currency={currency} end={Math.min(todayDay, range.end)} today={todayDay} onEdit={onEdit} />
          </>
        )}
      </ScrollView>

      <BottomActions
        onIncome={() => openSheet({ mode: 'add', type: 'INCOME', currency })}
        onExpense={() => openSheet({ mode: 'add', type: 'EXPENSE', currency })}
      />

      <BottomSheetModal
        ref={sheet}
        enableDynamicSizing
        backdropComponent={renderBackdrop}
        backgroundStyle={{ backgroundColor: t.c.bg }}
        handleIndicatorStyle={{ backgroundColor: t.c.textFaint }}
        // The sheet rides above the phone keyboard, but never under the status bar.
        topInset={insets.top}
        keyboardBehavior="interactive"
        keyboardBlurBehavior="restore"
        android_keyboardInputMode="adjustResize"
        onDismiss={() => {
          Keyboard.dismiss();
          setRequest(null);
        }}
      >
        {/* Grows with the content; scrolls only if it's taller than the space above the keyboard. */}
        <BottomSheetView style={{ paddingBottom: insets.bottom + 12 }}>
          {request ? <EntrySheet key={request.opened} request={request.value} onClose={closeSheet} /> : null}
        </BottomSheetView>
      </BottomSheetModal>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  chips: { flexDirection: 'row', gap: 8, flexWrap: 'wrap' },
  chip: { paddingHorizontal: 14, height: 36, justifyContent: 'center' },
});
