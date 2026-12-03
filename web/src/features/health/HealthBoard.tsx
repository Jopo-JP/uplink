import { useTranslation } from "react-i18next";
import { dimensionName } from "@/lib/format";
import { cn } from "@/lib/utils";
import type { HealthArea } from "./assess";
import { rowTone, StatusLamp } from "./Status";

/**
 * The health board: one lane per area (tick, each dimension, memory, CPU), each with a lamp, its
 * name and the reason in words. Lanes that need attention are tinted; ok lanes stay quiet.
 */
export function HealthBoard({ areas }: { areas: HealthArea[] }) {
  const { t } = useTranslation();
  return (
    <ul className="divide-y overflow-hidden rounded-lg border">
      {areas.map((area) => (
        <li
          key={area.id}
          className={cn(
            "grid grid-cols-[auto_1fr] items-baseline gap-x-3 px-3 py-2.5 sm:grid-cols-[auto_12rem_1fr]",
            rowTone(area.state),
          )}
        >
          <StatusLamp state={area.state} className="translate-y-px" />
          <span className="text-sm font-medium">
            {area.kind === "dimension" ? dimensionName(area.id) : t(`health.area.${area.kind}`)}
            <span className="sr-only">: {t(`health.state.${area.state}`)}</span>
          </span>
          <span className="col-start-2 text-sm text-muted-foreground tabular-nums sm:col-start-auto">
            {t(`health.reason.${area.reason.key}`, area.reason.values ?? {})}
          </span>
        </li>
      ))}
    </ul>
  );
}
