import { useTranslation } from "react-i18next";
import { useLive } from "@/api/live";
import { Section } from "@/components/data/Readouts";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

export function PlayersPage() {
  const { t } = useTranslation();
  const { players } = useLive();

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold tracking-tight">{t("nav.players")}</h1>
      <Section
        title={players ? t("players.count", { online: players.online, max: players.max }) : t("app.loading")}
      >
        {!players ? (
          <Skeleton className="h-32 w-full" />
        ) : players.players.length === 0 ? (
          <p className="text-sm text-muted-foreground">{t("players.none")}</p>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t("players.name")}</TableHead>
                <TableHead className="text-right">{t("players.pingHeader")}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {players.players.map((player) => (
                <TableRow key={player.id}>
                  <TableCell className="font-medium">{player.name}</TableCell>
                  <TableCell className="text-right tabular-nums">
                    {t("players.ping", { ms: player.pingMs })}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Section>
      <p className="text-xs text-muted-foreground">{t("players.privacy")}</p>
    </div>
  );
}
