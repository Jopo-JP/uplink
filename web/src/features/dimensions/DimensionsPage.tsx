import { useTranslation } from "react-i18next";
import { useLive } from "@/api/live";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { assessHealth } from "@/features/health/assess";
import { StatusLamp } from "@/features/health/Status";
import { dimensionName, formatDecimal, formatInteger } from "@/lib/format";

/** Every dimension with its own tick time, sorted by how much of the tick budget it uses. */
export function DimensionsPage() {
  const { t } = useTranslation();
  const live = useLive();
  const { areas } = assessHealth(live);
  const dimensions = [...(live.dimensions?.dimensions ?? [])].sort(
    (a, b) => (b.tickMsMean10s ?? -1) - (a.tickMsMean10s ?? -1),
  );
  const ms = (value: number | null) => (value === null ? "–" : formatDecimal(value));

  return (
    <div className="space-y-6">
      <div className="space-y-1">
        <h1 className="text-2xl font-semibold tracking-tight">{t("nav.dimensions")}</h1>
        <p className="max-w-prose text-sm text-muted-foreground">{t("dimensions.explain")}</p>
      </div>
      {!live.dimensions ? (
        <Skeleton className="h-40 w-full" />
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t("dimensions.name")}</TableHead>
              <TableHead className="text-right">{t("dimensions.tickMean")}</TableHead>
              <TableHead className="text-right">{t("dimensions.tickMax")}</TableHead>
              <TableHead className="text-right">{t("dimensions.chunks")}</TableHead>
              <TableHead className="text-right">{t("dimensions.entities")}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {dimensions.map((dimension) => {
              const state = areas.find((area) => area.id === dimension.id)?.state ?? "unknown";
              return (
                <TableRow key={dimension.id}>
                  <TableCell className="font-medium">
                    <span className="inline-flex items-center gap-2">
                      <StatusLamp state={state} />
                      {dimensionName(dimension.id)}
                      <span className="sr-only">{t(`health.state.${state}`)}</span>
                    </span>
                  </TableCell>
                  <TableCell className="text-right tabular-nums">{ms(dimension.tickMsMean10s)}</TableCell>
                  <TableCell className="text-right tabular-nums">{ms(dimension.tickMsMax10s)}</TableCell>
                  <TableCell className="text-right tabular-nums">
                    {formatInteger(dimension.loadedChunks)}
                  </TableCell>
                  <TableCell className="text-right tabular-nums">
                    {formatInteger(dimension.entities)}
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      )}
    </div>
  );
}
