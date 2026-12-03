import { describe, expect, it } from "vitest";
import { assessHealth, type LiveData, worst } from "./assess";

const tick = (tps10s: number, paused = false): NonNullable<LiveData["tick"]> => ({
  tps10s,
  tps1m: tps10s,
  msptMean10s: 12,
  msptMax10s: 30,
  targetTps: 20,
  ticks: 1000,
  paused,
});
const jvm = (used: number, cpu: number | null): NonNullable<LiveData["jvm"]> => ({
  javaVersion: "17",
  availableProcessors: 8,
  memory: { usedBytes: used, committedBytes: used, maxBytes: 100 },
  cpu: { process: cpu, system: cpu },
});
const dimension = (id: string, ms: number | null) => ({
  id,
  loadedChunks: 400,
  entities: 300,
  tickMsMean10s: ms,
  tickMsMax10s: ms,
});

describe("assessHealth", () => {
  it("is ok when everything runs smoothly", () => {
    const result = assessHealth({
      tick: tick(20),
      dimensions: { dimensions: [dimension("minecraft:overworld", 8)] },
      jvm: jvm(40, 0.2),
    });

    expect(result.overall).toBe("ok");
    expect(result.areas.map((area) => area.id)).toEqual(["tick", "minecraft:overworld", "memory", "cpu"]);
  });

  it("names the area that strains the server", () => {
    const result = assessHealth({
      tick: tick(18),
      dimensions: {
        dimensions: [dimension("minecraft:overworld", 30), dimension("minecraft:the_end", null)],
      },
      jvm: jvm(96, 0.4),
    });

    expect(result.overall).toBe("critical");
    expect(result.areas.find((area) => area.id === "tick")?.state).toBe("strained");
    expect(result.areas.find((area) => area.id === "minecraft:overworld")?.state).toBe("strained");
    expect(result.areas.find((area) => area.id === "minecraft:the_end")?.reason.key).toBe("dimensionIdle");
    expect(result.areas.find((area) => area.id === "memory")?.state).toBe("critical");
  });

  it("reports a paused server as paused, not as lag", () => {
    const result = assessHealth({
      tick: tick(3, true),
      dimensions: { dimensions: [dimension("minecraft:overworld", 8)] },
      jvm: jvm(40, 0.1),
    });

    expect(result.overall).toBe("paused");
  });

  it("is unknown without data", () => {
    expect(assessHealth({ tick: null, dimensions: null, jvm: null }).overall).toBe("unknown");
  });
});

describe("worst", () => {
  it("orders critical over strained over unknown over paused over ok", () => {
    expect(worst(["ok", "paused"])).toBe("paused");
    expect(worst(["paused", "unknown"])).toBe("unknown");
    expect(worst(["unknown", "strained", "ok"])).toBe("strained");
    expect(worst(["strained", "critical"])).toBe("critical");
  });
});
