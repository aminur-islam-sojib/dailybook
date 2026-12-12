/** Android stores colours as one 32-bit ARGB number (e.g. 4294924831). */
export function argbToHex(argb: number): string {
  return '#' + (argb & 0xffffff).toString(16).padStart(6, '0').toUpperCase();
}

/** "#FF5A1F" + 0.15 -> "#FF5A1F26" (8-digit hex with alpha), for tinted tiles. */
export function withAlpha(hex: string, alpha: number): string {
  const a = Math.round(Math.min(1, Math.max(0, alpha)) * 255);
  return hex.slice(0, 7) + a.toString(16).padStart(2, '0').toUpperCase();
}

/** Relative luminance (WCAG) of "#RRGGBB", from 0 (black) to 1 (white). */
export function luminance(hex: string): number {
  const channel = (i: number) => {
    const v = parseInt(hex.slice(i, i + 2), 16) / 255;
    return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  };
  return 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5);
}

/**
 * Colour for a check mark or icon drawn on top of `hex`: white, as in the rest
 * of the app, unless the background is so light that white nearly disappears
 * (yellow, light orange), then near-black. 2.5:1 is enough for these large,
 * bold glyphs.
 */
export function readableOn(hex: string): '#FFFFFF' | '#141210' {
  return 1.05 / (luminance(hex) + 0.05) >= 2.5 ? '#FFFFFF' : '#141210';
}
