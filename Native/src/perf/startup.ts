/**
 * Startup timing (spike S3). This module must be imported first in the root
 * layout so T0 is as close as possible to the moment JS starts running.
 *
 * In-app numbers cover "JS start → first screen drawn". The native part
 * before JS (process start, loading Hermes bytecode) is measured with:
 *   adb shell am start -W -n app.daybook/.MainActivity   → TotalTime
 */
const T0 = performance.now();
const marks: { name: string; at: number }[] = [];
let firstFrameMs: number | null = null;

export function mark(name: string): void {
  marks.push({ name, at: performance.now() - T0 });
}

/** Call from the first screen's onLayout. Measured on the next frame. */
export function markFirstFrame(): void {
  if (firstFrameMs !== null) return;
  requestAnimationFrame(() => {
    if (firstFrameMs === null) firstFrameMs = performance.now() - T0;
  });
}

export function getStartupReport(): { firstFrameMs: number | null; marks: readonly { name: string; at: number }[] } {
  return { firstFrameMs, marks };
}
