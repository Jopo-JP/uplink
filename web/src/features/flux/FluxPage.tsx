import { GlobeIcon, KeyRoundIcon, LockIcon } from "lucide-react";
import { useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router";
import {
  type FluxNetwork,
  type HistoryResponse,
  useFluxNetworks,
  useHistory,
  useHistorySeries,
} from "@/api/integrations";
import { type ChartSeries, RuntimeChart } from "@/components/charts/RuntimeChart";
import { alignSeries } from "@/components/charts/runtimeAxis";
import { Section } from "@/components/data/Readouts";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { formatEnergy, formatInteger } from "@/lib/format";
import { cn } from "@/lib/utils";

const SECURITY_ICON = { public: GlobeIcon, encrypted: KeyRoundIcon, private: LockIcon } as const;

/** Range presets in seconds of active runtime. */
const RANGES = [
  { key: "hour", seconds: 3_600 },
  { key: "day", seconds: 86_400 },
  { key: "week", seconds: 7 * 86_400 },
  { key: "month", seconds: 30 * 86_400 },
] as const;

function devices(network: FluxNetwork): number {
  const { plugs, points, controllers, storages } = network.statistics;
  return plugs + points + controllers + storages;
}

/** Flux networks the player may see, with live energy and the selected network's history. */
export function FluxPage() {
  const { t } = useTranslation();
  const networks = useFluxNetworks();
  const [params, setParams] = useSearchParams();
  const list = networks.data ?? [];
  const selected = list.find((network) => String(network.id) === params.get("network")) ?? list[0];

  return (
    <div className="space-y-6">
      <div className="space-y-1">
        <h1 className="text-2xl font-semibold tracking-tight">{t("nav.flux")}</h1>
        <p className="max-w-prose text-sm text-muted-foreground">{t("flux.explain")}</p>
      </div>
      {networks.isPending ? (
        <Skeleton className="h-40 w-full" />
      ) : networks.isError ? (
        <Alert variant="destructive">
          <AlertDescription>{t("flux.error")}</AlertDescription>
        </Alert>
      ) : list.length === 0 ? (
        <p className="max-w-prose rounded-md border border-dashed p-4 text-sm text-muted-foreground">
          {t("flux.empty")}
        </p>
      ) : (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t("flux.network")}</TableHead>
                <TableHead className="hidden md:table-cell">{t("flux.access")}</TableHead>
                <TableHead className="text-right">{t("flux.input")}</TableHead>
                <TableHead className="text-right">{t("flux.output")}</TableHead>
                <TableHead className="hidden text-right sm:table-cell">{t("flux.stored")}</TableHead>
                <TableHead className="hidden text-right lg:table-cell">{t("flux.devices")}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {list.map((network) => {
                const isSelected = network.id === selected?.id;
                const SecurityIcon = SECURITY_ICON[network.security];
                return (
                  <TableRow key={network.id} data-state={isSelected ? "selected" : undefined}>
                    <TableCell className="font-medium">
                      <button
                        type="button"
                        className="inline-flex items-center gap-2 rounded-sm text-left hover:underline focus-visible:outline-2 focus-visible:outline-ring"
                        aria-pressed={isSelected}
                        onClick={() => setParams({ network: String(network.id) }, { replace: true })}
                      >
                        <span
                          aria-hidden
                          className="size-3 shrink-0 rounded-sm ring-1 ring-foreground/15"
                          style={{ background: network.color }}
                        />
                        {network.name}
                      </button>
                      <div className="mt-0.5 text-xs font-normal text-muted-foreground md:hidden">
                        {t(`flux.yourAccess.${network.yourAccess}`)} ·{" "}
                        {t(`flux.security.${network.security}`)}
                      </div>
                    </TableCell>
                    <TableCell className="hidden md:table-cell">
                      <span className="inline-flex items-center gap-1.5">
                        <SecurityIcon className="size-3.5 text-muted-foreground" aria-hidden />
                        {t(`flux.security.${network.security}`)}
                        <span className="text-muted-foreground">
                          · {t(`flux.yourAccess.${network.yourAccess}`)}
                        </span>
                      </span>
                      {network.owner.name && network.yourAccess !== "owner" && (
                        <div className="text-xs text-muted-foreground">
                          {t("flux.ownedBy", { name: network.owner.name })}
                        </div>
                      )}
                    </TableCell>
                    <TableCell className="text-right tabular-nums">
                      {formatEnergy(network.statistics.energyInputPerTick, "FE/t")}
                    </TableCell>
                    <TableCell className="text-right tabular-nums">
                      {formatEnergy(network.statistics.energyOutputPerTick, "FE/t")}
                    </TableCell>
                    <TableCell className="hidden text-right tabular-nums sm:table-cell">
                      {formatEnergy(network.statistics.storedFe)}
                    </TableCell>
                    <TableCell className="hidden text-right tabular-nums lg:table-cell">
                      {formatInteger(devices(network))}
                    </TableCell>
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
          {selected && <NetworkHistory network={selected} />}
        </>
      )}
    </div>
  );
}

function points(history: HistoryResponse | undefined) {
  return (history?.points ?? []).map((point) => ({
    runtime: point.runtime,
    value: point.mean ?? 0,
    time: point.time,
  }));
}

function NetworkHistory({ network }: { network: FluxNetwork }) {
  const { t } = useTranslation();
  const [range, setRange] = useState<(typeof RANGES)[number]>(RANGES[0]);
  const runtime = useHistorySeries().data?.runtimeSeconds;
  const labels = { network: String(network.id) };
  const input = useHistory("flux.energy.input", labels, range.seconds, runtime);
  const output = useHistory("flux.energy.output", labels, range.seconds, runtime);
  const stored = useHistory("flux.energy.stored", labels, range.seconds, runtime);

  const flow = useMemo(() => {
    const inPoints = points(input.data);
    const outPoints = points(output.data);
    const { xs, ys } = alignSeries([inPoints, outPoints]);
    const timeOf = new Map([...inPoints, ...outPoints].map((point) => [point.runtime, new Date(point.time)]));
    const series: ChartSeries[] = [
      { label: t("flux.input"), color: "--series-1", values: ys[0] ?? [] },
      { label: t("flux.output"), color: "--series-2", values: ys[1] ?? [] },
    ];
    return { xs, times: xs.map((x) => timeOf.get(x) ?? new Date(0)), series };
  }, [input.data, output.data, t]);

  const storage = useMemo(() => {
    const storedPoints = points(stored.data);
    const series: ChartSeries[] = [
      { label: t("flux.stored"), color: "--series-1", values: storedPoints.map((point) => point.value) },
    ];
    return {
      xs: storedPoints.map((point) => point.runtime),
      times: storedPoints.map((point) => new Date(point.time)),
      series,
    };
  }, [stored.data, t]);

  return (
    <Section title={t("flux.history", { name: network.name })}>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
        <fieldset className="inline-flex rounded-md border p-0.5">
          <legend className="sr-only">{t("charts.range")}</legend>
          {RANGES.map((option) => (
            <Button
              key={option.key}
              size="sm"
              variant="ghost"
              aria-pressed={option.key === range.key}
              className={cn("h-7 px-2.5", option.key === range.key && "bg-muted font-medium")}
              onClick={() => setRange(option)}
            >
              {t(`charts.ranges.${option.key}`)}
            </Button>
          ))}
        </fieldset>
        <span className="text-xs text-muted-foreground">{t("charts.runtimeAxis")}</span>
      </div>
      {input.isError || output.isError || stored.isError ? (
        <Alert variant="destructive">
          <AlertDescription>{t("charts.error")}</AlertDescription>
        </Alert>
      ) : (
        <div className="grid gap-8 lg:grid-cols-2">
          <RuntimeChart
            title={t("flux.flowChart")}
            xs={flow.xs}
            times={flow.times}
            series={flow.series}
            format={(value) => formatEnergy(value, "FE/t")}
            refreshing={input.isPlaceholderData || output.isPlaceholderData}
          />
          <RuntimeChart
            title={t("flux.storedChart")}
            xs={storage.xs}
            times={storage.times}
            series={storage.series}
            format={(value) => formatEnergy(value)}
            refreshing={stored.isPlaceholderData}
          />
        </div>
      )}
    </Section>
  );
}
