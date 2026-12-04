import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { api, type Schemas } from "./client";

export type FluxNetwork = Schemas["FluxNetwork"];
export type HistoryResponse = Schemas["HistoryResponse"];

/** Which integrations are active; the navigation shows their pages only then. */
export function useIntegrations() {
  return useQuery({
    queryKey: ["integrations"],
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/integrations");
      if (!data) throw new Error(error?.title ?? "integrations request failed");
      return data.integrations;
    },
    refetchInterval: 60_000,
  });
}

export function useIntegrationActive(id: string): boolean {
  return useIntegrations().data?.some((integration) => integration.id === id && integration.active) ?? false;
}

/** The Flux networks this player may see. Flux updates its statistics once per second. */
export function useFluxNetworks() {
  return useQuery({
    queryKey: ["flux", "networks"],
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/integrations/flux/networks");
      if (!data) throw new Error(error?.title ?? "Flux request failed");
      return data.networks;
    },
    refetchInterval: 2_000,
  });
}

/** Recorded runtime and series; the range presets count back from this runtime. */
export function useHistorySeries() {
  return useQuery({
    queryKey: ["history", "series"],
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/history/series");
      if (!data) throw new Error(error?.title ?? "history request failed");
      return data;
    },
    refetchInterval: 30_000,
  });
}

/** One series over the last {@code rangeSeconds} of active runtime; keeps the old frame while refetching. */
export function useHistory(
  series: string,
  labels: Record<string, string>,
  rangeSeconds: number,
  runtimeSeconds: number | undefined,
) {
  const from = runtimeSeconds === undefined ? undefined : Math.max(0, runtimeSeconds - rangeSeconds);
  return useQuery({
    queryKey: ["history", series, labels, rangeSeconds, from],
    enabled: from !== undefined,
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/history", {
        params: { query: { series, from, ...labels } },
      });
      if (!data) throw new Error(error?.title ?? "history request failed");
      return data;
    },
    refetchInterval: 30_000,
  });
}
