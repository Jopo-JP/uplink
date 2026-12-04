import {
  ActivityIcon,
  BoxesIcon,
  LogOutIcon,
  ServerIcon,
  SettingsIcon,
  UsersIcon,
  ZapIcon,
} from "lucide-react";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Link, NavLink } from "react-router";
import { useIntegrations } from "@/api/integrations";
import { useLive } from "@/api/live";
import { type Session, useLogout } from "@/api/session";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { assessHealth } from "@/features/health/assess";
import { StatusPill } from "@/features/health/Status";
import { cn } from "@/lib/utils";

type NavItem = {
  to: string;
  key: "overview" | "players" | "dimensions" | "flux" | "server";
  icon: typeof ActivityIcon;
  integration?: string;
};

const NAV: NavItem[] = [
  { to: "/", key: "overview", icon: ActivityIcon },
  { to: "/players", key: "players", icon: UsersIcon },
  { to: "/dimensions", key: "dimensions", icon: BoxesIcon },
  // Shown only while the Flux Networks integration is active on this server.
  { to: "/flux", key: "flux", icon: ZapIcon, integration: "fluxnetworks" },
  { to: "/server", key: "server", icon: ServerIcon },
];

/**
 * Header with the overall verdict, navigation (top on wide screens, a bottom tab bar on phones) and
 * the page. Pages below render inside it.
 */
export function AppShell({ session, children }: { session: Session; children: ReactNode }) {
  const { t } = useTranslation();
  const logout = useLogout();
  const live = useLive();
  const { overall } = assessHealth(live);
  const integrations = useIntegrations().data ?? [];
  const nav = NAV.filter(
    (item) =>
      !item.integration || integrations.some((entry) => entry.id === item.integration && entry.active),
  );

  return (
    <div className="min-h-dvh pb-16 sm:pb-0">
      <header className="sticky top-0 z-10 border-b bg-background/95 backdrop-blur supports-[backdrop-filter]:bg-background/80">
        <div className="mx-auto flex max-w-6xl items-center gap-3 px-4 py-2.5">
          <span className="font-semibold tracking-tight">{t("app.name")}</span>
          <StatusPill state={live.status === "reconnecting" ? "unknown" : overall} />
          <div className="ml-auto flex items-center gap-2">
            <Link
              to="/settings"
              className="inline-flex items-center gap-1.5 rounded-md px-1.5 py-1 text-sm text-foreground hover:bg-muted focus-visible:outline-2 focus-visible:outline-ring"
              aria-label={t("settings.open")}
            >
              <SettingsIcon className="size-4 text-muted-foreground" aria-hidden />
              <span className="hidden sm:inline">{session.player.name}</span>
            </Link>
            <Badge variant={session.role === "admin" ? "default" : "secondary"}>
              {t(`session.role.${session.role}`)}
            </Badge>
            <Button variant="ghost" size="sm" onClick={() => logout.mutate()} disabled={logout.isPending}>
              <LogOutIcon />
              <span className="sr-only lg:not-sr-only">{t("session.logout")}</span>
            </Button>
          </div>
        </div>
        <nav aria-label={t("nav.label")} className="mx-auto hidden max-w-6xl gap-1 px-2 sm:flex">
          {nav.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === "/"}
              className={({ isActive }) =>
                cn(
                  "border-b-2 px-3 py-2 text-sm transition-colors hover:text-foreground focus-visible:outline-2 focus-visible:outline-ring",
                  isActive
                    ? "border-foreground font-medium text-foreground"
                    : "border-transparent text-muted-foreground",
                )
              }
            >
              {t(`nav.${item.key}`)}
            </NavLink>
          ))}
        </nav>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-5">{children}</main>

      <nav
        aria-label={t("nav.label")}
        className="fixed inset-x-0 bottom-0 z-10 grid auto-cols-fr grid-flow-col border-t bg-background pb-[env(safe-area-inset-bottom)] sm:hidden"
      >
        {nav.map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            end={item.to === "/"}
            className={({ isActive }) =>
              cn(
                "flex flex-col items-center gap-0.5 py-2 text-xs focus-visible:outline-2 focus-visible:outline-ring",
                isActive ? "font-medium text-foreground" : "text-muted-foreground",
              )
            }
          >
            <item.icon className="size-5" aria-hidden />
            {t(`nav.${item.key}`)}
          </NavLink>
        ))}
      </nav>
    </div>
  );
}
