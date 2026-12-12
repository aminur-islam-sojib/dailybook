import * as SystemUI from 'expo-system-ui';
import { createContext, type ReactNode, useContext, useEffect, useMemo } from 'react';
import { type TextStyle, useColorScheme } from 'react-native';

import { useSetting } from '@/storage/settings';

import { type Colors, palette, radius, space, type TypeVariant, typeScale } from './tokens';

export type Theme = {
  dark: boolean;
  c: Colors;
  space: typeof space;
  radius: typeof radius;
  /** Text style for a variant, scaled by the user's text-size setting. */
  type: (variant: TypeVariant) => TextStyle;
};

const ThemeContext = createContext<Theme | null>(null);

export function ThemeProvider({ children }: { children: ReactNode }) {
  const system = useColorScheme();
  const [mode] = useSetting('themeMode');
  const [scale] = useSetting('textScale');
  const dark = mode === 'dark' || (mode === 'system' && system === 'dark');

  const theme = useMemo<Theme>(() => {
    const c = dark ? palette.dark : palette.light;
    const cache = new Map<TypeVariant, TextStyle>();
    return {
      dark,
      c,
      space,
      radius,
      type: (variant) => {
        let style = cache.get(variant);
        if (!style) {
          const base = typeScale[variant];
          style = {
            fontSize: Math.round(base.fontSize * scale),
            lineHeight: Math.round(base.lineHeight * scale),
            fontWeight: base.fontWeight,
            color: c.text,
            // Equal-width digits so amounts line up in lists.
            fontVariant: ['tabular-nums'],
          };
          cache.set(variant, style);
        }
        return style;
      },
    };
  }, [dark, scale]);

  useEffect(() => {
    // Colour behind the app during transitions and under the system bars.
    SystemUI.setBackgroundColorAsync(theme.c.bg).catch(() => {});
  }, [theme.c.bg]);

  return <ThemeContext.Provider value={theme}>{children}</ThemeContext.Provider>;
}

export function useTheme(): Theme {
  const t = useContext(ThemeContext);
  if (!t) throw new Error('useTheme must be used inside ThemeProvider');
  return t;
}
