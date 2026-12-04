import { CheckIcon, CopyIcon } from "lucide-react";
import { type FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { type CreatedToken, useCreateToken, useRevokeToken, useTokens } from "@/api/tokens";
import { Section } from "@/components/data/Readouts";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { copyText } from "@/lib/clipboard";

const EXPIRY = [null, 30, 90, 365] as const;
const NAME = /^[A-Za-z0-9 ._-]{1,40}$/;
const dateFormat = new Intl.DateTimeFormat("en", { dateStyle: "medium" });
const date = (value: string | null) => (value ? dateFormat.format(new Date(value)) : "–");

/** API tokens for admins: list, create (the token is shown once), revoke. */
export function TokensSection() {
  const { t } = useTranslation();
  const tokens = useTokens();
  const revoke = useRevokeToken();
  const [created, setCreated] = useState<CreatedToken | null>(null);
  const [confirming, setConfirming] = useState<string | null>(null);

  return (
    <Section title={t("tokens.title")}>
      <p className="max-w-prose text-sm text-muted-foreground">{t("tokens.explain")}</p>
      {created && <NewToken created={created} onDone={() => setCreated(null)} />}
      <CreateForm onCreated={setCreated} />
      {!tokens.data ? (
        <Skeleton className="h-24 w-full" />
      ) : tokens.data.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t("tokens.none")}</p>
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t("tokens.name")}</TableHead>
              <TableHead>{t("tokens.id")}</TableHead>
              <TableHead className="hidden md:table-cell">{t("tokens.createdBy")}</TableHead>
              <TableHead>{t("tokens.lastUsed")}</TableHead>
              <TableHead className="hidden md:table-cell">{t("tokens.expires")}</TableHead>
              <TableHead className="text-right">
                <span className="sr-only">{t("tokens.actions")}</span>
              </TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {tokens.data.map((token) => (
              <TableRow key={token.id}>
                <TableCell className="font-medium">{token.name}</TableCell>
                <TableCell className="font-mono text-xs text-muted-foreground">{token.id}</TableCell>
                <TableCell className="hidden md:table-cell">{token.createdBy}</TableCell>
                <TableCell>{token.lastUsedAt ? date(token.lastUsedAt) : t("tokens.never")}</TableCell>
                <TableCell className="hidden md:table-cell">
                  {token.expiresAt ? date(token.expiresAt) : t("tokens.noExpiry")}
                </TableCell>
                <TableCell className="text-right">
                  <Button
                    variant={confirming === token.id ? "destructive" : "ghost"}
                    size="sm"
                    disabled={revoke.isPending}
                    onClick={() => {
                      if (confirming === token.id) {
                        revoke.mutate(token.id);
                        setConfirming(null);
                      } else {
                        setConfirming(token.id);
                      }
                    }}
                    onBlur={() => setConfirming((current) => (current === token.id ? null : current))}
                  >
                    {confirming === token.id ? t("tokens.confirmRevoke") : t("tokens.revoke")}
                  </Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </Section>
  );
}

function CreateForm({ onCreated }: { onCreated: (created: CreatedToken) => void }) {
  const { t } = useTranslation();
  const create = useCreateToken();
  const [name, setName] = useState("");
  const [expiry, setExpiry] = useState<(typeof EXPIRY)[number]>(365);
  const valid = NAME.test(name.trim());

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!valid) return;
    create.mutate(
      { name: name.trim(), scopes: ["server:read"], expiresInDays: expiry },
      {
        onSuccess: (created) => {
          setName("");
          onCreated(created);
        },
      },
    );
  }

  return (
    <form onSubmit={submit} className="flex flex-wrap items-end gap-3">
      <label className="grid gap-1 text-sm">
        <span className="text-xs text-muted-foreground">{t("tokens.name")}</span>
        <input
          value={name}
          onChange={(event) => setName(event.target.value)}
          placeholder="grafana"
          maxLength={40}
          className="h-8 w-48 rounded-md border bg-background px-2.5 text-sm outline-none focus-visible:ring-2 focus-visible:ring-ring"
        />
      </label>
      <label className="grid gap-1 text-sm">
        <span className="text-xs text-muted-foreground">{t("tokens.expires")}</span>
        <select
          value={expiry ?? "never"}
          onChange={(event) =>
            setExpiry(event.target.value === "never" ? null : (Number(event.target.value) as 30))
          }
          className="h-8 rounded-md border bg-background px-2 text-sm outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {EXPIRY.map((days) => (
            <option key={days ?? "never"} value={days ?? "never"}>
              {days === null ? t("tokens.noExpiry") : t("tokens.days", { count: days })}
            </option>
          ))}
        </select>
      </label>
      <Button type="submit" size="sm" disabled={!valid || create.isPending}>
        {t("tokens.create")}
      </Button>
      <span className="text-xs text-muted-foreground">{t("tokens.scopeHint")}</span>
      {create.isError && (
        <p role="alert" className="w-full text-sm text-destructive">
          {t("tokens.createFailed")}
        </p>
      )}
    </form>
  );
}

function NewToken({ created, onDone }: { created: CreatedToken; onDone: () => void }) {
  const { t } = useTranslation();
  const [copied, setCopied] = useState(false);
  return (
    <Alert>
      <AlertDescription className="grid gap-3">
        <p className="font-medium text-foreground">{t("tokens.shownOnce", { name: created.info.name })}</p>
        <code className="block break-all rounded-md border bg-muted px-3 py-2 font-mono text-xs text-foreground">
          {created.token}
        </code>
        <div className="flex flex-wrap gap-2">
          <Button size="sm" variant="outline" onClick={async () => setCopied(await copyText(created.token))}>
            {copied ? <CheckIcon /> : <CopyIcon />}
            {copied ? t("login.copied") : t("tokens.copy")}
          </Button>
          <Button size="sm" variant="ghost" onClick={onDone}>
            {t("tokens.done")}
          </Button>
        </div>
        <p className="text-xs">{t("tokens.usage")}</p>
      </AlertDescription>
    </Alert>
  );
}
