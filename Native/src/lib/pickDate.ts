import { DateTimePickerAndroid } from '@react-native-community/datetimepicker';

import { type EpochDay, fromEpochDay, toEpochDay, today, WEEK_START } from './date';

/**
 * Opens Android's own date picker dialog (the one every Android app uses).
 * Weeks start on Saturday; future days can't be picked; "Today" jumps back.
 */
export function pickDate(current: EpochDay, onPick: (day: EpochDay) => void): void {
  const { year, month, day } = fromEpochDay(current);
  DateTimePickerAndroid.open({
    mode: 'date',
    value: new Date(year, month - 1, day),
    maximumDate: new Date(),
    firstDayOfWeek: WEEK_START as 6,
    neutralButton: { label: 'Today' },
    onChange: (event, date) => {
      if (event.type === 'neutralButtonPressed') onPick(today());
      else if (event.type === 'set' && date) onPick(toEpochDay(date.getFullYear(), date.getMonth() + 1, date.getDate()));
    },
  });
}
