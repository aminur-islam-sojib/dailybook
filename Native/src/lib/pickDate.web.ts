import { type EpochDay, fromEpochDay, toEpochDay, today } from './date';

const iso = (d: EpochDay) => {
  const { year, month, day } = fromEpochDay(d);
  return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
};

/** Web preview stand-in for Android's date dialog: the browser's own date picker. */
export function pickDate(current: EpochDay, onPick: (day: EpochDay) => void): void {
  const input = document.createElement('input');
  input.type = 'date';
  input.value = iso(current);
  input.max = iso(today());
  Object.assign(input.style, { position: 'fixed', bottom: '0', left: '50%', opacity: '0', pointerEvents: 'none' });
  document.body.appendChild(input);
  let finished = false;
  // Removing the input also blurs it, so this can be called twice: only act once.
  const done = () => {
    if (finished) return;
    finished = true;
    input.remove();
  };
  input.addEventListener('change', () => {
    const [y, m, d] = input.value.split('-').map(Number);
    if (y && m && d) onPick(toEpochDay(y, m, d));
    done();
  });
  input.addEventListener('blur', done);
  input.addEventListener('cancel', done);
  try {
    input.showPicker();
  } catch {
    done();
  }
}
