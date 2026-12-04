import { useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import uPlot from "uplot";
import "uplot/dist/uPlot.min.css";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { cn } from "@/lib/utils";
import { axisLabel, fullLabel, nearestIndex } from "./runtimeAxis";

export type ChartSeries = {
  label: string;
  /** CSS variable with the series color, in fixed order: --series-1, --series-2. */
  color: "--series-1" | "--series-2";
  values: (number | null)[];
};

type Props = {
  /** Accessible name and the table caption. */
  title: string;
  /** Bucket starts in seconds of active runtime, ascending. */
  xs: number[];
  /** Real (UTC) time of each bucket, for labels. */
  times: Date[];
  series: ChartSeries[];
  format: (value: number) => string;
  /** While a newer range loads, the old frame stays at reduced opacity. */
  refreshing?: boolean;
  height?: number;
};

/** Whole-number steps (1, 2, 5 × 10^n): energy and counts never get fractional ticks. */
const WHOLE_STEPS = Array.from({ length: 16 }, (_, power) =>
  [1, 2, 5].map((step) => step * 10 ** power),
).flat();

function cssColor(name: string): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

/** Increments when the theme class on <html> changes, so canvas colors follow the theme. */
function useThemeVersion(): number {
  const [version, setVersion] = useState(0);
  useEffect(() => {
    const observer = new MutationObserver(() => setVersion((value) => value + 1));
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ["class"] });
    return () => observer.disconnect();
  }, []);
  return version;
}

/**
 * A line chart on the runtime axis (uPlot, canvas): crosshair with one tooltip for every series,
 * legend with line keys, and a table view so no value depends on hovering or on color.
 */
export function RuntimeChart({ title, xs, times, series, format, refreshing, height = 220 }: Props) {
  const { t } = useTranslation();
  const container = useRef<HTMLDivElement>(null);
  const plot = useRef<uPlot | null>(null);
  const [hover, setHover] = useState<{ index: number; left: number } | null>(null);
  const theme = useThemeVersion();
  const data = useMemo(() => [xs, ...series.map((entry) => entry.values)] as uPlot.AlignedData, [xs, series]);
  const latest = useRef({ xs, times, format });
  latest.current = { xs, times, format };
  const seriesKey = series.map((entry) => `${entry.label}|${entry.color}`).join(",");

  // biome-ignore lint/correctness/useExhaustiveDependencies: rebuilt only when the series set or the theme changes; data updates go through setData below.
  useEffect(() => {
    const element = container.current;
    if (!element) return;
    const axisInk = cssColor("--muted-foreground");
    const grid = cssColor("--border");
    const axis: uPlot.Axis = {
      stroke: axisInk,
      grid: { stroke: grid, width: 1 },
      ticks: { show: false },
      font: "12px Geist Variable, sans-serif",
    };
    const instance = new uPlot(
      {
        width: element.clientWidth,
        height,
        legend: { show: false },
        // Room on the right so the last time label is not cut off on narrow screens.
        padding: [8, 28, 0, 0],
        cursor: {
          y: false,
          drag: { x: false, y: false },
          points: { size: 8, width: 2 },
        },
        scales: {
          x: { time: false },
          // Magnitudes start at zero, so a flat line near its maximum does not look like a swing.
          y: {
            range: (_, min, max) => {
              const low = Math.min(0, min ?? 0);
              const high = Math.max(max ?? 0, low + 1);
              return [low, high + (high - low) * 0.08];
            },
          },
        },
        axes: [
          {
            ...axis,
            // Labels with seconds (short spans) need more room than clock times.
            space: () => {
              const { times: currentTimes } = latest.current;
              const span =
                ((currentTimes[currentTimes.length - 1]?.getTime() ?? 0) -
                  (currentTimes[0]?.getTime() ?? 0)) /
                1000;
              return span < 15 * 60 ? 110 : 80;
            },
            values: (_, splits) =>
              splits.map((split) => {
                const { xs: currentXs, times: currentTimes } = latest.current;
                if (currentXs.length === 0) return "";
                const first = currentTimes[0]?.getTime() ?? 0;
                const last = currentTimes[currentTimes.length - 1]?.getTime() ?? 0;
                return axisLabel(
                  currentTimes[nearestIndex(currentXs, split)] ?? new Date(0),
                  (last - first) / 1000,
                );
              }),
          },
          {
            ...axis,
            size: 64,
            incrs: WHOLE_STEPS,
            values: (_, splits) => splits.map((split) => latest.current.format(split)),
          },
        ],
        series: [
          {},
          ...series.map((entry) => ({
            label: entry.label,
            stroke: cssColor(entry.color),
            width: 2,
            points: { show: false },
          })),
        ],
        hooks: {
          setCursor: [
            (u) => {
              const index = u.cursor.idx;
              setHover(index == null ? null : { index, left: u.cursor.left ?? 0 });
            },
          ],
        },
      },
      data,
      element,
    );
    plot.current = instance;
    const resize = new ResizeObserver(() => instance.setSize({ width: element.clientWidth, height }));
    resize.observe(element);
    return () => {
      resize.disconnect();
      instance.destroy();
      plot.current = null;
    };
  }, [seriesKey, theme, height]);

  useEffect(() => {
    plot.current?.setData(data);
  }, [data]);

  const hovered = hover && hover.index < xs.length ? hover : null;

  return (
    <figure className="space-y-2">
      <figcaption className="flex flex-wrap items-baseline gap-x-4 gap-y-1 text-sm">
        <span className="font-medium">{title}</span>
        {/* One series: the title names it. Two or more: a legend, so identity never rests on color. */}
        {series.length > 1 &&
          series.map((entry) => (
            <span key={entry.label} className="inline-flex items-center gap-1.5 text-muted-foreground">
              <span
                aria-hidden
                className="h-0.5 w-4 self-center rounded-full"
                style={{ background: `var(${entry.color})` }}
              />
              {entry.label}
            </span>
          ))}
      </figcaption>
      <div className="relative">
        <div
          ref={container}
          aria-hidden
          className={cn("w-full transition-opacity", refreshing && "opacity-60")}
          style={{ height }}
        />
        {xs.length === 0 && (
          <p className="absolute inset-0 flex items-center justify-center text-sm text-muted-foreground">
            {t("charts.empty")}
          </p>
        )}
        {hovered && (
          <div
            className="pointer-events-none absolute top-1 z-10 min-w-36 -translate-x-1/2 rounded-md border bg-popover px-2.5 py-1.5 text-xs shadow-md"
            style={{ left: `clamp(4.5rem, ${hovered.left + 64}px, calc(100% - 4.5rem))` }}
          >
            <div className="mb-1 text-muted-foreground">{fullLabel(times[hovered.index] ?? new Date(0))}</div>
            {series.map((entry) => {
              const value = entry.values[hovered.index];
              return (
                <div key={entry.label} className="flex items-center gap-2">
                  <span
                    aria-hidden
                    className="h-0.5 w-3 rounded-full"
                    style={{ background: `var(${entry.color})` }}
                  />
                  <span className="font-medium tabular-nums">{value == null ? "–" : format(value)}</span>
                  <span className="text-muted-foreground">{entry.label}</span>
                </div>
              );
            })}
          </div>
        )}
      </div>
      <details className="text-sm">
        <summary className="cursor-pointer text-muted-foreground hover:text-foreground">
          {t("charts.table")}
        </summary>
        <div className="mt-2 max-h-72 overflow-auto">
          <Table>
            <caption className="sr-only">{title}</caption>
            <TableHeader>
              <TableRow>
                <TableHead>{t("charts.time")}</TableHead>
                {series.map((entry) => (
                  <TableHead key={entry.label} className="text-right">
                    {entry.label}
                  </TableHead>
                ))}
              </TableRow>
            </TableHeader>
            <TableBody>
              {xs
                .map((x, index) => ({ x, index }))
                .reverse()
                .map(({ x, index }) => (
                  <TableRow key={x}>
                    <TableCell className="tabular-nums">{fullLabel(times[index] ?? new Date(0))}</TableCell>
                    {series.map((entry) => {
                      const value = entry.values[index];
                      return (
                        <TableCell key={entry.label} className="text-right tabular-nums">
                          {value == null ? "–" : format(value)}
                        </TableCell>
                      );
                    })}
                  </TableRow>
                ))}
            </TableBody>
          </Table>
        </div>
      </details>
    </figure>
  );
}
