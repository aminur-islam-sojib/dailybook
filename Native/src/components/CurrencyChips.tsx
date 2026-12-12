import { useCallback, useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { useLiveQuery } from '@/db/live';
import { currenciesInUse } from '@/db/queries';
import { getCurrency } from '@/lib/currency';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

/**
 * Which currency a screen shows: `initial` (e.g. passed from Home) or the
 * main one, until the user picks another that has data.
 */
export function useCurrencyChoice(initial?: string) {
  const [mainCurrency] = useSetting('mainCurrency');
  const load = useCallback(() => currenciesInUse(mainCurrency), [mainCurrency]);
  const currencies = useLiveQuery(['entries', 'loan_entries', 'transfers', 'adjustments'], load);
  const [picked, setPicked] = useState<string | null>(initial ?? null);
  const currency = picked && currencies.includes(picked) ? picked : mainCurrency;
  return { currency, currencies, setCurrency: setPicked };
}

/** A row of currency chips; nothing when only one currency has data. */
export function CurrencyChips({ currencies, value, onChange }: { currencies: string[]; value: string; onChange: (code: string) => void }) {
  const t = useTheme();
  if (currencies.length < 2) return null;
  return (
    <View style={styles.chips}>
      {currencies.map((code) => {
        const active = code === value;
        return (
          <Pressable
            key={code}
            onPress={() => onChange(code)}
            accessibilityRole="button"
            accessibilityState={{ selected: active }}
            hitSlop={6}
            style={[styles.chip, { borderRadius: t.radius.full, backgroundColor: active ? t.c.ink : t.c.surface }]}
          >
            <AppText variant="small" color={active ? t.c.onInk : t.c.text}>
              {getCurrency(code).symbol} {code}
            </AppText>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  chips: { flexDirection: 'row', gap: 8, flexWrap: 'wrap' },
  chip: { paddingHorizontal: 14, height: 36, justifyContent: 'center' },
});
