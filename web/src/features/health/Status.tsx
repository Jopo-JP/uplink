import { useTranslation } from "react-i18next";
import { cn } from "@/lib/utils";
import type { HealthState } from "./assess";

/** Text and fill colour per state; only these classes know about status colours. */
const TONE: Record<HealthState, { dot: string; soft: string }> = {
  ok: { dot: "bg-status-ok", soft: "bg-status-ok/10 text-foreground" },
  strained: { dot: "bg-status-strained", soft: "bg-status-strained/15 text-foreground" },
  critical: { dot: "bg-status-critical", soft: "bg-status-critical/15 text-foreground" },
  paused: { dot: "bg-status-paused", soft: "bg-status-paused/15 text-foreground" },
  unknown: { dot: "bg-status-unknown", soft: "bg-muted text-muted-foreground" },
};

/** The lamp: a small filled square in the state's colour. Decorative; the label carries meaning. */
export function StatusLamp({ state, className }: { state: HealthState; className?: string }) {
  return (
    <span
      aria-hidden
      className={cn("inline-block size-2.5 shrink-0 rounded-[2px]", TONE[state].dot, className)}
    />
  );
}

/** Lamp plus the state's word, e.g. "Running smoothly". */
export function StatusPill({ state, className }: { state: HealthState; className?: string }) {
  const { t } = useTranslation();
  return (
    <span
      className={cn(
        "inline-flex items-center gap-2 whitespace-nowrap rounded-md px-2.5 py-1 text-sm font-medium",
        TONE[state].soft,
        className,
      )}
    >
      <StatusLamp state={state} />
      {t(`health.state.${state}`)}
    </span>
  );
}

export function rowTone(state: HealthState): string {
  return state === "ok" ? "" : TONE[state].soft;
}
