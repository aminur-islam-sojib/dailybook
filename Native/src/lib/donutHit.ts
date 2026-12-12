/**
 * Which slice of a ring chart is at a point. `dx`/`dy` are measured from the
 * centre; slices run clockwise from 12 o'clock. Points off the ring (the hole,
 * the corners) give -1. `slop` widens the ring a little for fingers.
 */
export function sliceIndexAt(values: number[], dx: number, dy: number, radius: number, thickness: number, slop = 12): number {
  const total = values.reduce((s, v) => s + v, 0);
  if (total <= 0 || Math.abs(Math.hypot(dx, dy) - radius) > thickness / 2 + slop) return -1;
  const turn = (Math.atan2(dx, -dy) + 2 * Math.PI) % (2 * Math.PI);
  let at = (turn / (2 * Math.PI)) * total;
  for (let i = 0; i < values.length; i++) if ((at -= values[i]!) < 0) return i;
  return values.length - 1;
}
