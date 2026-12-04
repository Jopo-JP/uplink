/**
 * Helpers for charts on the runtime axis: x values are seconds of active runtime (pauses and
 * downtime collapsed), labels show the real time of the nearest bucket.
 */

/** Index of the x value closest to {@code x}; xs must be sorted ascending and non-empty. */
export function nearestIndex(xs: readonly number[], x: number): number {
  const at = (index: number) => xs[index] ?? 0;
  let low = 0;
  let high = xs.length - 1;
  while (low < high) {
    const middle = (low + high) >> 1;
    if (at(middle) < x) low = middle + 1;
    else high = middle;
  }
  if (low > 0 && Math.abs(at(low - 1) - x) <= Math.abs(at(low) - x)) return low - 1;
  return low;
}

const clock = new Intl.DateTimeFormat(undefined, { hour: "2-digit", minute: "2-digit" });
const clockSeconds = new Intl.DateTimeFormat(undefined, {
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
});
const day = new Intl.DateTimeFormat(undefined, { month: "short", day: "numeric" });
const full = new Intl.DateTimeFormat(undefined, {
  month: "short",
  day: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
});

/**
 * Axis label for the span the data actually covers: seconds below 15 minutes (so labels never
 * repeat), clock time up to two days, the date beyond.
 */
export function axisLabel(time: Date, spanSeconds: number): string {
  if (spanSeconds > 2 * 86_400) return day.format(time);
  return spanSeconds < 15 * 60 ? clockSeconds.format(time) : clock.format(time);
}

/** Tooltip and table label: date and time to the second. */
export function fullLabel(time: Date): string {
  return full.format(time);
}

export type SeriesPoints = { runtime: number; value: number }[];

/**
 * Aligns several series on the union of their runtimes; a series without a bucket at a runtime
 * gets null there (a gap, never an invented value).
 */
export function alignSeries(series: readonly SeriesPoints[]): { xs: number[]; ys: (number | null)[][] } {
  const xs = [...new Set(series.flatMap((points) => points.map((point) => point.runtime)))].sort(
    (a, b) => a - b,
  );
  const position = new Map(xs.map((x, index) => [x, index]));
  const ys = series.map((points) => {
    const values: (number | null)[] = xs.map(() => null);
    for (const point of points) values[position.get(point.runtime) ?? 0] = point.value;
    return values;
  });
  return { xs, ys };
}
