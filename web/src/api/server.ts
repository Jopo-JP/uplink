import { useQuery } from "@tanstack/react-query";
import { api } from "./client";

export function useServerInfo() {
  return useQuery({
    queryKey: ["server"],
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/server");
      if (!data) throw new Error(error?.title ?? "server request failed");
      return data;
    },
    refetchInterval: 60_000,
  });
}

/** Admins only; the query stays disabled for players. */
export function useMods(enabled: boolean) {
  return useQuery({
    queryKey: ["server", "mods"],
    enabled,
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/server/mods");
      if (!data) throw new Error(error?.title ?? "mods request failed");
      return data.mods;
    },
    staleTime: Number.POSITIVE_INFINITY,
  });
}
