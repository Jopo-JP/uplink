import type { Schemas } from "@/api/client";

export type HealthState = "ok" | "strained" | "critical" | "paused" | "unknown";

/** One row of the health board: an area of the server, its state and why. */
export type HealthArea = {
  id: string;
  kind: "tick" | "dimension" | "memory" | "cpu";
  state: HealthState;
  /** Translation key of the reason, with its values. */
  reason: { key: HealthReason; values?: Record<string, string | number> };
};

export type HealthReason =
  | "tickSmooth"
  | "tickSlow"
  | "tickLagging"
  | "tickPaused"
  | "dimensionLight"
  | "dimensionBusy"
  | "dimensionHeavy"
  | "dimensionIdle"
  | "memoryOk"
  | "memoryHigh"
  | "memoryFull"
  | "cpuOk"
  | "cpuHigh"
  | "cpuMaxed"
  | "noData";

/**
 * Thresholds. A tick has a 50 ms budget (20 TPS); dimensions share it, so a single dimension
 * above half the budget is worth a look.
 */
export const THRESHOLDS = {
  tpsStrained: 19.5,
  tpsCritical: 15,
  dimensionStrainedMs: 25,
  dimensionCriticalMs: 40,
  memoryStrained: 0.85,
  memoryCritical: 0.95,
  cpuStrained: 0.85,
  cpuCritical: 0.95,
} as const;

const SEVERITY: Record<HealthState, number> = { ok: 0, paused: 1, unknown: 2, strained: 3, critical: 4 };

export type LiveData = {
  tick: Schemas["TickStatus"] | null;
  dimensions: Schemas["DimensionList"] | null;
  jvm: Schemas["JvmStatus"] | null;
};

export function assessHealth(data: LiveData): { overall: HealthState; areas: HealthArea[] } {
  const areas: HealthArea[] = [tickArea(data.tick)];
  for (const dimension of data.dimensions?.dimensions ?? []) {
    areas.push(dimensionArea(dimension, data.tick?.paused ?? false));
  }
  areas.push(memoryArea(data.jvm), cpuArea(data.jvm));
  return { overall: worst(areas.map((area) => area.state)), areas };
}

/** The most severe state; paused and unknown only win over ok. */
export function worst(states: HealthState[]): HealthState {
  return states.reduce<HealthState>((a, b) => (SEVERITY[b] > SEVERITY[a] ? b : a), "ok");
}

function tickArea(tick: LiveData["tick"]): HealthArea {
  const base = { id: "tick", kind: "tick" as const };
  if (!tick) return { ...base, state: "unknown", reason: { key: "noData" } };
  if (tick.paused) return { ...base, state: "paused", reason: { key: "tickPaused" } };
  const values = { tps: tick.tps10s.toFixed(1), mspt: (tick.msptMean10s ?? 0).toFixed(1) };
  if (tick.tps10s < THRESHOLDS.tpsCritical)
    return { ...base, state: "critical", reason: { key: "tickLagging", values } };
  if (tick.tps10s < THRESHOLDS.tpsStrained)
    return { ...base, state: "strained", reason: { key: "tickSlow", values } };
  return { ...base, state: "ok", reason: { key: "tickSmooth", values } };
}

function dimensionArea(dimension: Schemas["Dimension"], paused: boolean): HealthArea {
  const base = { id: dimension.id, kind: "dimension" as const };
  const ms = dimension.tickMsMean10s;
  if (paused) return { ...base, state: "paused", reason: { key: "tickPaused" } };
  if (ms === null) return { ...base, state: "ok", reason: { key: "dimensionIdle" } };
  const values = { ms: ms.toFixed(1), chunks: dimension.loadedChunks, entities: dimension.entities };
  if (ms >= THRESHOLDS.dimensionCriticalMs)
    return { ...base, state: "critical", reason: { key: "dimensionHeavy", values } };
  if (ms >= THRESHOLDS.dimensionStrainedMs)
    return { ...base, state: "strained", reason: { key: "dimensionBusy", values } };
  return { ...base, state: "ok", reason: { key: "dimensionLight", values } };
}

function memoryArea(jvm: LiveData["jvm"]): HealthArea {
  const base = { id: "memory", kind: "memory" as const };
  if (!jvm || jvm.memory.maxBytes <= 0) return { ...base, state: "unknown", reason: { key: "noData" } };
  const share = jvm.memory.usedBytes / jvm.memory.maxBytes;
  const values = { percent: Math.round(share * 100) };
  if (share >= THRESHOLDS.memoryCritical)
    return { ...base, state: "critical", reason: { key: "memoryFull", values } };
  if (share >= THRESHOLDS.memoryStrained)
    return { ...base, state: "strained", reason: { key: "memoryHigh", values } };
  return { ...base, state: "ok", reason: { key: "memoryOk", values } };
}

function cpuArea(jvm: LiveData["jvm"]): HealthArea {
  const base = { id: "cpu", kind: "cpu" as const };
  const load = jvm?.cpu.process;
  if (load === null || load === undefined) return { ...base, state: "unknown", reason: { key: "noData" } };
  const values = { percent: Math.round(load * 100) };
  if (load >= THRESHOLDS.cpuCritical)
    return { ...base, state: "critical", reason: { key: "cpuMaxed", values } };
  if (load >= THRESHOLDS.cpuStrained)
    return { ...base, state: "strained", reason: { key: "cpuHigh", values } };
  return { ...base, state: "ok", reason: { key: "cpuOk", values } };
}
