import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useLive } from "@/api/live";
import { useMods, useServerInfo } from "@/api/server";
import type { Session } from "@/api/session";
import { Readouts, Section } from "@/components/data/Readouts";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { formatDuration, formatGiB, formatPercent } from "@/lib/format";
import { TokensSection } from "./TokensSection";

export function ServerPage({ session }: { session: Session }) {
  const { t } = useTranslation();
  const server = useServerInfo();
  const { jvm } = useLive();
  const admin = session.role === "admin";

  return (
    <div className="space-y-8">
      <h1 className="text-2xl font-semibold tracking-tight">{t("nav.server")}</h1>

      <div className="grid gap-8 md:grid-cols-2">
        <Section title={t("server.minecraft")}>
          {server.data ? (
            <Readouts
              items={[
                { label: t("server.version"), value: server.data.minecraftVersion },
                {
                  label: t("server.loader"),
                  value: `${server.data.loader.name} ${server.data.loader.version}`,
                },
                { label: t("server.uplink"), value: server.data.uplinkVersion },
                { label: t("server.uptime"), value: formatDuration(server.data.uptimeSeconds) },
                {
                  label: t("server.kind"),
                  value: t(server.data.singleplayer ? "server.singleplayer" : "server.dedicated"),
                },
              ]}
            />
          ) : (
            <Skeleton className="h-32 w-full" />
          )}
        </Section>

        <Section title={t("server.java")}>
          {jvm ? (
            <Readouts
              items={[
                {
                  label: t("server.memory"),
                  value: formatGiB(jvm.memory.usedBytes),
                  hint: t("server.ofMax", { max: formatGiB(jvm.memory.maxBytes) }),
                },
                { label: t("server.committed"), value: formatGiB(jvm.memory.committedBytes) },
                {
                  label: t("server.cpuProcess"),
                  value: jvm.cpu.process === null ? "–" : formatPercent(jvm.cpu.process),
                },
                {
                  label: t("server.cpuSystem"),
                  value: jvm.cpu.system === null ? "–" : formatPercent(jvm.cpu.system),
                },
                { label: t("server.javaVersion"), value: jvm.javaVersion },
                { label: t("server.processors"), value: String(jvm.availableProcessors) },
              ]}
            />
          ) : (
            <Skeleton className="h-32 w-full" />
          )}
        </Section>
      </div>

      {admin && <TokensSection />}
      {admin && <ModList />}
    </div>
  );
}

function ModList() {
  const { t } = useTranslation();
  const mods = useMods(true);
  const [filter, setFilter] = useState("");
  const shown = (mods.data ?? []).filter((mod) =>
    `${mod.id} ${mod.name}`.toLowerCase().includes(filter.trim().toLowerCase()),
  );

  return (
    <Section
      title={mods.data ? t("server.mods", { count: mods.data.length }) : t("server.modsLoading")}
      action={
        <input
          type="search"
          value={filter}
          onChange={(event) => setFilter(event.target.value)}
          placeholder={t("server.filterMods")}
          aria-label={t("server.filterMods")}
          className="h-8 w-48 rounded-md border bg-background px-2.5 text-sm outline-none focus-visible:ring-2 focus-visible:ring-ring"
        />
      }
    >
      {!mods.data ? (
        <Skeleton className="h-40 w-full" />
      ) : shown.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t("server.noMods")}</p>
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t("server.modName")}</TableHead>
              <TableHead>{t("server.modId")}</TableHead>
              <TableHead className="text-right">{t("server.modVersion")}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {shown.map((mod) => (
              <TableRow key={mod.id}>
                <TableCell className="font-medium">{mod.name}</TableCell>
                <TableCell className="text-muted-foreground">{mod.id}</TableCell>
                <TableCell className="text-right tabular-nums">{mod.version}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      <p className="text-xs text-muted-foreground">{t("server.modsAdminOnly")}</p>
    </Section>
  );
}
