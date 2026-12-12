/** Design tokens taken from the reference screenshots. See PLAN.md §4.1. */

export const palette = {
  light: {
    bg: '#F6F1EA',
    surface: '#FFFCF8',
    surfaceSunken: '#EDE5DA',
    text: '#141210',
    textMuted: '#6E655C',
    textFaint: '#A39A90',
    primary: '#FF5A1F',
    onPrimary: '#FFFFFF',
    income: '#1FA37A',
    expense: '#FF5A1F',
    ink: '#141210',
    onInk: '#FFFFFF',
    border: '#E9DFD3',
    scrim: 'rgba(20,18,16,0.45)',
  },
  dark: {
    bg: '#121110',
    surface: '#1C1A18',
    surfaceSunken: '#262320',
    text: '#F4EFE8',
    textMuted: '#A39A90',
    textFaint: '#6E655C',
    primary: '#FF7A45',
    onPrimary: '#141210',
    income: '#3CC795',
    expense: '#FF7A45',
    ink: '#F4EFE8',
    onInk: '#141210',
    border: '#2B2825',
    scrim: 'rgba(0,0,0,0.6)',
  },
} as const;

export type Colors = { [K in keyof (typeof palette)['light']]: string };

export const space = { xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32 } as const;

export const radius = { tile: 16, input: 20, card: 24, pill: 28, full: 999 } as const;

/** Base sizes before the user's text-size setting is applied. */
export const typeScale = {
  title: { fontSize: 28, fontWeight: '700', lineHeight: 34 },
  amountXL: { fontSize: 32, fontWeight: '700', lineHeight: 38 },
  amount: { fontSize: 20, fontWeight: '700', lineHeight: 26 },
  heading: { fontSize: 18, fontWeight: '700', lineHeight: 24 },
  body: { fontSize: 16, fontWeight: '500', lineHeight: 22 },
  label: { fontSize: 15, fontWeight: '500', lineHeight: 20 },
  small: { fontSize: 13, fontWeight: '500', lineHeight: 18 },
} as const;

export type TypeVariant = keyof typeof typeScale;

/** Colours offered when creating a category. */
export const categoryColors = [
  '#FF5A1F', '#FF8A4C', '#C2410C', '#141210', '#4A4540', '#6E655C',
  '#E5484D', '#D6336C', '#9B5DE5', '#2F80ED', '#1E3A8A', '#12A4B7',
  '#1FA37A', '#0F766E', '#65A30D', '#F2B705', '#A0522D',
] as const;

/** Names TalkBack reads for the palette (a hex code means nothing when heard). */
export const categoryColorNames: Record<(typeof categoryColors)[number], string> = {
  '#FF5A1F': 'Orange',
  '#FF8A4C': 'Light orange',
  '#C2410C': 'Burnt orange',
  '#141210': 'Black',
  '#4A4540': 'Dark grey',
  '#6E655C': 'Grey',
  '#E5484D': 'Red',
  '#D6336C': 'Pink',
  '#9B5DE5': 'Purple',
  '#2F80ED': 'Blue',
  '#1E3A8A': 'Navy',
  '#12A4B7': 'Cyan',
  '#1FA37A': 'Green',
  '#0F766E': 'Teal',
  '#65A30D': 'Lime',
  '#F2B705': 'Yellow',
  '#A0522D': 'Brown',
};
