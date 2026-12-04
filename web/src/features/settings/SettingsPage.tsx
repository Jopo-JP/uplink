import { useTranslation } from "react-i18next";
import { type PersonalSettings, useMySettings, useSaveSettings } from "@/api/settings";
import { Section } from "@/components/data/Readouts";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

const THEMES = ["system", "light", "dark"] as const;
const START_PAGES = ["overview", "players", "dimensions", "server"] as const;

/** The player's own settings; each change is saved right away. */
export function SettingsPage() {
  const { t } = useTranslation();
  const settings = useMySettings();
  const save = useSaveSettings();

  if (!settings.data) {
    return <Skeleton className="h-40 w-full" />;
  }
  const current = settings.data;
  const change = (patch: Partial<PersonalSettings>) => save.mutate({ ...current, ...patch });

  return (
    <div className="max-w-2xl space-y-8">
      <div className="space-y-1">
        <h1 className="text-2xl font-semibold tracking-tight">{t("settings.title")}</h1>
        <p className="text-sm text-muted-foreground">{t("settings.explain")}</p>
      </div>

      <Section title={t("settings.theme")}>
        <Choice
          name="theme"
          value={current.theme}
          options={THEMES.map((theme) => ({ value: theme, label: t(`settings.themes.${theme}`) }))}
          onChange={(theme) => change({ theme })}
        />
      </Section>

      <Section title={t("settings.startPage")}>
        <Choice
          name="startPage"
          value={current.startPage}
          options={START_PAGES.map((page) => ({ value: page, label: t(`nav.${page}`) }))}
          onChange={(startPage) => change({ startPage })}
        />
      </Section>

      {save.isError && (
        <p role="alert" className="text-sm text-destructive">
          {t("settings.saveFailed")}
        </p>
      )}
    </div>
  );
}

/** A segmented radio group: native radios, so keyboard and screen readers work as usual. */
function Choice<T extends string>({
  name,
  value,
  options,
  onChange,
}: {
  name: string;
  value: T;
  options: { value: T; label: string }[];
  onChange: (value: T) => void;
}) {
  return (
    <div role="radiogroup" className="inline-flex flex-wrap gap-1 rounded-lg border p-1">
      {options.map((option) => (
        <label
          key={option.value}
          className={cn(
            "cursor-pointer rounded-md px-3 py-1.5 text-sm transition-colors has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-ring",
            option.value === value
              ? "bg-foreground text-background"
              : "text-muted-foreground hover:text-foreground",
          )}
        >
          <input
            type="radio"
            name={name}
            value={option.value}
            checked={option.value === value}
            onChange={() => onChange(option.value)}
            className="sr-only"
          />
          {option.label}
        </label>
      ))}
    </div>
  );
}
