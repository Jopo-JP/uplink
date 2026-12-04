const oneDecimal = new Intl.NumberFormat("en", { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const integer = new Intl.NumberFormat("en");

export function formatDecimal(value: number): string {
  return oneDecimal.format(value);
}

export function formatInteger(value: number): string {
  return integer.format(value);
}

/** Bytes as GiB with one decimal, e.g. "2.1 GiB". */
export function formatGiB(bytes: number): string {
  return `${oneDecimal.format(bytes / 1024 ** 3)} GiB`;
}

/** A 0..1 share as a whole percentage, e.g. "21 %". */
export function formatPercent(share: number): string {
  return `${Math.round(share * 100)} %`;
}

/** Seconds as the two largest units, e.g. "2 d 4 h", "3 h 12 min", "45 s". */
export function formatDuration(seconds: number): string {
  const days = Math.floor(seconds / 86_400);
  const hours = Math.floor((seconds % 86_400) / 3_600);
  const minutes = Math.floor((seconds % 3_600) / 60);
  if (days > 0) return `${days} d ${hours} h`;
  if (hours > 0) return `${hours} h ${minutes} min`;
  if (minutes > 0) return `${minutes} min`;
  return `${Math.max(0, Math.floor(seconds))} s`;
}

/** `minecraft:the_nether` → `the_nether`; other namespaces stay visible. */
export function dimensionName(id: string): string {
  return id.startsWith("minecraft:") ? id.slice("minecraft:".length) : id;
}

const compact = new Intl.NumberFormat("en", { maximumFractionDigits: 1 });
const SI = [
  { factor: 1e12, suffix: "T" },
  { factor: 1e9, suffix: "G" },
  { factor: 1e6, suffix: "M" },
  { factor: 1e3, suffix: "k" },
] as const;

/** Energy with an SI prefix and one decimal at most, e.g. "250 MFE", "1.2 kFE/t", "0 FE". */
export function formatEnergy(value: number, unit: "FE" | "FE/t" = "FE"): string {
  const magnitude = Math.abs(value);
  const step = SI.find((candidate) => magnitude >= candidate.factor);
  return step
    ? `${compact.format(value / step.factor)} ${step.suffix}${unit}`
    : `${compact.format(value)} ${unit}`;
}
