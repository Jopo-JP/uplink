import { useTranslation } from "react-i18next";
import { BrowserRouter, Navigate, Route, Routes } from "react-router";
import { LiveProvider } from "@/api/live";
import { useSession } from "@/api/session";
import { AppShell } from "@/components/layout/AppShell";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { DimensionsPage } from "@/features/dimensions/DimensionsPage";
import { LoginPage } from "@/features/login/LoginPage";
import { OverviewPage } from "@/features/overview/OverviewPage";
import { PlayersPage } from "@/features/players/PlayersPage";
import { ServerPage } from "@/features/server/ServerPage";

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
          <Routes>
            <Route index element={<OverviewPage />} />
            <Route path="players" element={<PlayersPage />} />
            <Route path="dimensions" element={<DimensionsPage />} />
            <Route path="server" element={<ServerPage session={session.data} />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </AppShell>
      </LiveProvider>
    </BrowserRouter>
  );
}
