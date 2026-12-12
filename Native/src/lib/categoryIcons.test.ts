import { describe, expect, it } from 'vitest';

import glyphMap from '@/icons/glyphmap.json';
import { categoryNameProblem, EMOJI_CHOICES, firstEmoji, ICON_CHOICES, nameKey, searchIcons } from './categoryIcons';
import { COINPIE_ICONS, FALLBACK_ICON } from './coinpie';

describe('icon choices', () => {
  it('every icon is in Daybook\'s icon font (run npm run icons if not)', () => {
    const missing = ICON_CHOICES.map((i) => i.name).filter((n) => !(n in glyphMap));
    expect(missing).toEqual([]);
  });

  it('icons used by the importer and the starter categories exist too', () => {
    const names = [...Object.values(COINPIE_ICONS), FALLBACK_ICON];
    expect(names.filter((n) => !(n in glyphMap))).toEqual([]);
  });

  it('has no duplicates', () => {
    expect(new Set(ICON_CHOICES.map((i) => i.name)).size).toBe(ICON_CHOICES.length);
    expect(new Set(EMOJI_CHOICES).size).toBe(EMOJI_CHOICES.length);
  });

  it('every icon has its own spoken label', () => {
    expect(new Set(ICON_CHOICES.map((i) => i.label.toLowerCase())).size).toBe(ICON_CHOICES.length);
  });

  it('searches by everyday words', () => {
    expect(searchIcons('').length).toBe(ICON_CHOICES.length);
    expect(searchIcons('rickshaw').map((i) => i.name)).toContain('rickshaw');
    expect(searchIcons('Petrol').map((i) => i.name)).toEqual(['gas-station']);
    expect(searchIcons('zzz')).toEqual([]);
  });
});

describe('firstEmoji', () => {
  it('keeps multi-part emoji whole', () => {
    expect(firstEmoji('👨‍👩‍👧')).toBe('👨‍👩‍👧');
    expect(firstEmoji('👍🏽 nice')).toBe('👍🏽');
    expect(firstEmoji('🇧🇩')).toBe('🇧🇩');
    expect(firstEmoji(' ☕☕ ')).toBe('☕');
  });

  it('rejects plain text', () => {
    expect(firstEmoji('')).toBeNull();
    expect(firstEmoji('abc')).toBeNull();
    expect(firstEmoji('1')).toBeNull();
  });
});

describe('categoryNameProblem', () => {
  it('needs a short, non-empty name', () => {
    expect(categoryNameProblem('  ')).not.toBeNull();
    expect(categoryNameProblem('x'.repeat(31))).not.toBeNull();
    expect(categoryNameProblem(' Food ')).toBeNull();
  });
});

describe('nameKey', () => {
  it('folds case in any alphabet and ignores outer spaces', () => {
    expect(nameKey(' Food ')).toBe(nameKey('FOOD'));
    expect(nameKey('Éducation')).toBe(nameKey('éDUCATION'));
    expect(nameKey('ПРОЧЕЕ')).toBe(nameKey('прочее'));
  });
});
