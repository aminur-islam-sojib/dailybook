import { describe, expect, it } from 'vitest';

import { sliceIndexAt } from './donutHit';

describe('sliceIndexAt', () => {
  const values = [50, 25, 25]; // top-right half, bottom-left quarter, top-left quarter
  const r = 100;
  it('finds slices clockwise from 12 o’clock', () => {
    expect(sliceIndexAt(values, 1, -r, r, 30)).toBe(0); // just right of 12
    expect(sliceIndexAt(values, r, 0, r, 30)).toBe(0); // 3 o'clock
    expect(sliceIndexAt(values, -5, r, r, 30)).toBe(1); // just past 6
    expect(sliceIndexAt(values, -r, -5, r, 30)).toBe(2); // just past 9
  });
  it('ignores the hole, the outside and an empty chart', () => {
    expect(sliceIndexAt(values, 0, 10, r, 30)).toBe(-1);
    expect(sliceIndexAt(values, 200, 0, r, 30)).toBe(-1);
    expect(sliceIndexAt([0, 0], r, 0, r, 30)).toBe(-1);
  });
});
