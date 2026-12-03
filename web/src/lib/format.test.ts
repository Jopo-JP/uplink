import { describe, expect, it } from "vitest";
import { dimensionName, formatDuration, formatGiB, formatPercent } from "./format";

describe("format", () => {
  it("formats memory, shares and durations", () => {
    expect(formatGiB(2 * 1024 ** 3 + 100 * 1024 ** 2)).toBe("2.1 GiB");
    expect(formatPercent(0.214)).toBe("21 %");
    expect(formatDuration(45)).toBe("45 s");
    expect(formatDuration(3 * 3600 + 12 * 60)).toBe("3 h 12 min");
    expect(formatDuration(2 * 86_400 + 4 * 3600)).toBe("2 d 4 h");
  });

  it("drops only the vanilla namespace from dimension ids", () => {
    expect(dimensionName("minecraft:the_nether")).toBe("the_nether");
    expect(dimensionName("twilightforest:twilight_forest")).toBe("twilightforest:twilight_forest");
  });
});
