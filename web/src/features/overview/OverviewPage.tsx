import { useTranslation } from "react-i18next";
import { Link } from "react-router";
import { useLive } from "@/api/live";
import { useServerInfo } from "@/api/server";
import { Readouts, Section } from "@/components/data/Readouts";
import { Skeleton } from "@/components/ui/skeleton";
import { assessHealth } from "@/features/health/assess";
import { HealthBoard } from "@/features/health/HealthBoard";
import { formatDecimal, formatDuration, formatGiB } from "@/lib/format";

/** "Is everything running smoothly?" answered first, then the numbers behind it. */
export function OverviewPage() {
  const { t } = useTranslation();
  const live = useLive();
  const server = useServerInfo();
  const { overall, areas } = assessHealth(live);
  const { tick, players, jvm } = live;

  return (
    <div className="space-y-8">
      <div className="space-y-1">
        <h1 className="text-2xl font-semibold tracking-tight">{t(`health.verdict.${overall}`)}</h1>
        {tick && players ? (
          <p className="text-muted-foreground tabular-nums">
            {t("overview.summary", {
              tps: formatDecimal(tick.tps10s),
              mspt: tick.msptMean10s === null ? "–" : formatDecimal(tick.msptMean10s),
              online: players.online,
              max: players.max,
            })}
          </p>
        ) : (
          <Skeleton className="h-5 w-72" />
        )}
      </div>

      <div className="grid gap-8 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <Section title={t("overview.health")}>
          {tick ? <HealthBoard areas={areas} /> : <Skeleton className="h-48 w-full" />}
        </Section>

        <Section title={t("overview.numbers")}>
          {tick && jvm ? (
            <Readouts
              items={[
                { label: t("tick.tps10s"), value: formatDecimal(tick.tps10s) },
                { label: t("tick.tps1m"), value: formatDecimal(tick.tps1m) },
                { label: t("tick.msptMean"), value: ms(tick.msptMean10s) },
                { label: t("tick.msptMax"), value: ms(tick.msptMax10s) },
                {
                  label: t("server.memory"),
                  value: formatGiB(jvm.memory.usedBytes),
                  hint: t("server.ofMax", { max: formatGiB(jvm.memory.maxBytes) }),
                },
                {
                  label: t("server.uptime"),
                  value: server.data ? formatDuration(server.data.uptimeSeconds) : "–",
                },
              ]}
            />
          ) : (
            <Skeleton className="h-40 w-full" />
          )}
        </Section>
      </div>

      <Section
        title={t("overview.online", { count: players?.online ?? 0 })}
        action={
          <Link to="/players" className="text-sm text-muted-foreground underline-offset-4 hover:underline">
            {t("overview.allPlayers")}
          </Link>
        }
      >
        {players && players.players.length > 0 ? (
          <ul className="flex flex-wrap gap-x-5 gap-y-2 text-sm">
            {players.players.slice(0, 12).map((player) => (
              <li key={player.id} className="tabular-nums">
                {player.name}{" "}
                <span className="text-muted-foreground">{t("players.ping", { ms: player.pingMs })}</span>
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-sm text-muted-foreground">{players ? t("players.none") : t("app.loading")}</p>
        )}
      </Section>
    </div>
  );

  function ms(value: number | null) {
    return value === null ? "–" : t("tick.ms", { value: formatDecimal(value) });
  }
}
