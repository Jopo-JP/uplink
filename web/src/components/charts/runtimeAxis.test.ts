import { describe, expect, it } from "vitest";
import { alignSeries, nearestIndex } from "./runtimeAxis";

describe("runtime axis", () => {
  it("finds the nearest x", () => {
    const xs = [0, 60, 120, 180];
    expect(nearestIndex(xs, -5)).toBe(0);
    expect(nearestIndex(xs, 29)).toBe(0);
    expect(nearestIndex(xs, 31)).toBe(1);
    expect(nearestIndex(xs, 500)).toBe(3);
    expect(nearestIndex([42], 0)).toBe(0);
  });

  it("aligns series on the union of their runtimes with gaps as null", () => {
    const { xs, ys } = alignSeries([
      [
        { runtime: 0, value: 1 },
        { runtime: 60, value: 2 },
      ],
      [
        { runtime: 60, value: 5 },
        { runtime: 120, value: 6 },
      ],
    ]);
    expect(xs).toEqual([0, 60, 120]);
    expect(ys).toEqual([
      [1, 2, null],
      [null, 5, 6],
    ]);
  });
});
