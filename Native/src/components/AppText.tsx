import { Text, type TextProps } from 'react-native';

import { useTheme } from '@/theme/ThemeProvider';
import type { TypeVariant } from '@/theme/tokens';

type Props = TextProps & { variant?: TypeVariant; color?: string };

/** All text goes through here so the text-size setting applies everywhere. */
export function AppText({ variant = 'body', color, style, ...rest }: Props) {
  const t = useTheme();
  return <Text {...rest} style={[t.type(variant), color ? { color } : null, style]} />;
}
