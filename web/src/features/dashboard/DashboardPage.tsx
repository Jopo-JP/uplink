import { LogOutIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { type Session, useLogout } from "@/api/session";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardAction, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { type StreamStatus, type TickStatus, useServerTick } from "@/features/live/useServerTick";

const oneDecimal = new Intl.NumberFormat("en", { minimumFractionDigits: 1, maximumFractionDigits: 1 });

export function DashboardPage({ session }: { session: Session }) {
  const { t } = useTranslation();
  const logout = useLogout();
  const { tick, status } = useServerTick();

  return (
    <div className="min-h-dvh">
      <header className="border-b">
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-4 px-4 py-3">
          <span className="font-semibold tracking-tight">{t("app.name")}</span>
          <div className="flex items-center gap-3">
            <span className="text-sm">{session.player.name}</span>
            <Badge variant={session.role === "admin" ? "default" : "secondary"}>
              {t(`session.role.${session.role}`)}
            </Badge>
            <Button variant="ghost" size="sm" onClick={() => logout.mutate()} disabled={logout.isPending}>
              <LogOutIcon />
              <span className="sr-only sm:not-sr-only">{t("session.logout")}</span>
            </Button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-5xl px-4 py-6">
        <Card>
          <CardHeader>
            <CardTitle>{t("tick.title")}</CardTitle>
            <CardAction>
              <StatusBadge status={tick?.paused ? "paused" : status} />
            </CardAction>
          </CardHeader>
          <CardContent>{tick ? <TickStats tick={tick} /> : <Skeleton className="h-20 w-full" />}</CardContent>
        </Card>
      </main>
    </div>
  );
}

function StatusBadge({ status }: { status: StreamStatus | "paused" }) {
  const { t } = useTranslation();
  return (
    <Badge variant={status === "live" ? "outline" : "secondary"} aria-live="polite">
      {t(`tick.status.${status}`)}
    </Badge>
  );
}

function TickStats({ tick }: { tick: TickStatus }) {
  const { t } = useTranslation();
  const ms = (value: number | null) =>
    value === null ? "–" : t("tick.ms", { value: oneDecimal.format(value) });
  return (
    <dl className="grid grid-cols-2 gap-x-6 gap-y-4 sm:grid-cols-4">
      <Stat label={`${t("tick.tps")} · ${t("tick.tps10s")}`} value={oneDecimal.format(tick.tps10s)} primary />
      <Stat label={`${t("tick.tps")} · ${t("tick.tps1m")}`} value={oneDecimal.format(tick.tps1m)} />
      <Stat label={`${t("tick.mspt")} · ${t("tick.msptMean")}`} value={ms(tick.msptMean10s)} />
      <Stat label={`${t("tick.mspt")} · ${t("tick.msptMax")}`} value={ms(tick.msptMax10s)} />
      {tick.paused && <p className="col-span-full text-sm text-muted-foreground">{t("tick.pausedHint")}</p>}
      {!tick.paused && tick.msptMean10s === null && (
        <p className="col-span-full text-sm text-muted-foreground">{t("tick.noTicks")}</p>
      )}
    </dl>
  );
}

function Stat({ label, value, primary = false }: { label: string; value: string; primary?: boolean }) {
  return (
    <div>
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className={primary ? "text-3xl font-semibold tabular-nums" : "text-xl font-medium tabular-nums"}>
        {value}
      </dd>
    </div>
  );
}
