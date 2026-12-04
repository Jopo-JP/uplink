import { useEffect, useRef } from "react";
import { useTranslation } from "react-i18next";
import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate } from "react-router";
import { LiveProvider } from "@/api/live";
import { useSession } from "@/api/session";
import { useMySettings } from "@/api/settings";
import { AppShell } from "@/components/layout/AppShell";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { DimensionsPage } from "@/features/dimensions/DimensionsPage";
import { FluxPage } from "@/features/flux/FluxPage";
import { LoginPage } from "@/features/login/LoginPage";
import { OverviewPage } from "@/features/overview/OverviewPage";
import { PlayersPage } from "@/features/players/PlayersPage";
import { ServerPage } from "@/features/server/ServerPage";
import { SettingsPage } from "@/features/settings/SettingsPage";
import { applyTheme } from "@/lib/theme";

const START_PATHS = {
  overview: "/",
  players: "/players",
  dimensions: "/dimensions",
  server: "/server",
} as const;

/** Applies the player's theme, and opens their start page once when Uplink is opened at "/". */
function PersonalPreferences() {
  const settings = useMySettings();
  const location = useLocation();
  const navigate = useNavigate();
  const startHandled = useRef(false);

  useEffect(() => {
    if (settings.data) applyTheme(settings.data.theme);
  }, [settings.data]);

  useEffect(() => {
    if (!settings.data || startHandled.current) return;
    startHandled.current = true;
    const start = START_PATHS[settings.data.startPage];
    if (location.pathname === "/" && start !== "/") navigate(start, { replace: true });
  }, [settings.data, location.pathname, navigate]);

  return null;
}

export function App() {
  const { t } = useTranslation();
  const session = useSession();

  if (session.isPending) {
    return (
      <main className="mx-auto max-w-6xl p-4" aria-busy="true">
        <span className="sr-only">{t("app.loading")}</span>
        <Skeleton className="h-10 w-full" />
      </main>
    );
  }
  if (session.isError) {
    return (
      <main className="flex min-h-dvh items-center justify-center p-4">
        <Alert variant="destructive" className="max-w-md">
          <AlertDescription className="flex items-center justify-between gap-3">
            {t("app.error")}
            <Button variant="outline" size="sm" onClick={() => void session.refetch()}>
              {t("app.retry")}
            </Button>
          </AlertDescription>
        </Alert>
      </main>
    );
  }
  if (!session.data) {
    return <LoginPage />;
  }
  return (
    <BrowserRouter>
      <LiveProvider>
        <AppShell session={session.data}>
          <PersonalPreferences />
          <Routes>
            <Route index element={<OverviewPage />} />
            <Route path="players" element={<PlayersPage />} />
            <Route path="dimensions" element={<DimensionsPage />} />
            <Route path="flux" element={<FluxPage />} />
            <Route path="server" element={<ServerPage session={session.data} />} />
            <Route path="settings" element={<SettingsPage />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </AppShell>
      </LiveProvider>
    </BrowserRouter>
  );
}
