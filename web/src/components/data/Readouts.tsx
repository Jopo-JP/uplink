import { cn } from "@/lib/utils";

export type Readout = { label: string; value: string; hint?: string };

/** Label/value pairs in a tight grid; values use tabular figures so they do not jump. */
export function Readouts({ items, className }: { items: Readout[]; className?: string }) {
  return (
    <dl className={cn("grid grid-cols-2 gap-x-6 gap-y-3", className)}>
      {items.map((item) => (
        <div key={item.label}>
          <dt className="text-xs text-muted-foreground">{item.label}</dt>
          <dd className="text-lg font-medium tabular-nums">
            {item.value}
            {item.hint && (
              <span className="ml-1.5 text-xs font-normal text-muted-foreground">{item.hint}</span>
            )}
          </dd>
        </div>
      ))}
    </dl>
  );
}

export function Section({
  title,
  action,
  children,
}: {
  title: string;
  action?: React.ReactNode;
  children: React.ReactNode;
}) {
  return (
    <section className="space-y-3">
      <div className="flex items-baseline justify-between gap-3">
        <h2 className="text-sm font-semibold">{title}</h2>
        {action}
      </div>
      {children}
    </section>
  );
}
