import { CheckIcon, CopyIcon } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { copyText } from "@/lib/clipboard";
import { secondsLeft, useNow } from "@/lib/useNow";
import { useLoginChallenge } from "./useLoginChallenge";

export function LoginPage() {
  const { t } = useTranslation();
  const { state, restart } = useLoginChallenge();
  const now = useNow();
  const [copy, setCopy] = useState<"idle" | "copied" | "failed">("idle");

  async function copyCommand(command: string) {
    setCopy((await copyText(command)) ? "copied" : "failed");
    window.setTimeout(() => setCopy("idle"), 2000);
  }

  return (
    <main className="flex min-h-dvh items-center justify-center p-4">
      <Card className="w-full max-w-md">
        <CardHeader>
          <CardTitle className="text-xl">{t("login.title")}</CardTitle>
          <CardDescription>{t("login.instructions")}</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          {state.phase === "starting" && <Skeleton className="h-24 w-full" />}

          {state.phase === "waiting" && (
            <>
              <button
                type="button"
                onClick={() => void copyCommand(state.command)}
                className="group w-full rounded-lg border bg-muted/40 p-4 text-left transition-colors hover:bg-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
                aria-label={t("login.copy")}
              >
                <code className="block font-mono text-sm text-muted-foreground">/uplink link</code>
                <span className="mt-1 block font-mono text-4xl font-semibold tracking-[0.2em] tabular-nums">
                  {state.code}
                </span>
              </button>
              <div className="flex items-center justify-between gap-3 text-sm">
                <p className="text-muted-foreground" aria-live="polite">
                  {t("login.expiresIn", { count: secondsLeft(state.deadline, now) })}
                </p>
                <Button variant="outline" size="sm" onClick={() => void copyCommand(state.command)}>
                  {copy === "copied" ? <CheckIcon /> : <CopyIcon />}
                  {copy === "copied" ? t("login.copied") : t("login.copy")}
                </Button>
              </div>
              {copy === "failed" && (
                <Alert>
                  <AlertDescription>{t("login.copyFailed")}</AlertDescription>
                </Alert>
              )}
            </>
          )}

          {state.phase === "rateLimited" && (
            <Alert>
              <AlertDescription>
                {t("login.rateLimited", { count: secondsLeft(state.retryAt, now) })}
              </AlertDescription>
            </Alert>
          )}

          {state.phase === "unavailable" && (
            <Alert variant="destructive">
              <AlertDescription>{t("login.unavailable")}</AlertDescription>
            </Alert>
          )}

          {state.phase === "error" && (
            <Alert variant="destructive">
              <AlertDescription className="flex items-center justify-between gap-3">
                {t("login.failed")}
                <Button variant="outline" size="sm" onClick={restart}>
                  {t("app.retry")}
                </Button>
              </AlertDescription>
            </Alert>
          )}
        </CardContent>
        <CardFooter>
          <p className="text-xs text-muted-foreground">{t("login.hint")}</p>
        </CardFooter>
      </Card>
    </main>
  );
}
