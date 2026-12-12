import createIconSet from '@expo/vector-icons/createIconSet';

import glyphMap from '@/icons/glyphmap.json';

/**
 * Daybook's icons: MaterialCommunityIcons cut down to the glyphs the app uses
 * (scripts/build-icons.mjs). A name that isn't in the font is a type error:
 * run `npm run icons` after using a new one.
 */
export type IconName = keyof typeof glyphMap;

export const ICON_FONT_FAMILY = 'daybook-icons';

export const Icon = createIconSet(glyphMap, ICON_FONT_FAMILY, require('@/icons/daybook-icons.ttf'));

export function isIconName(name: string): name is IconName {
  return Object.hasOwn(glyphMap, name);
}

/** For names that come from data (categories): unknown ones get a plain shape. */
export function safeIconName(name: string): IconName {
  return isIconName(name) ? name : 'shape-outline';
}

export function glyphChar(name: IconName): string {
  return String.fromCodePoint(glyphMap[name]);
}
