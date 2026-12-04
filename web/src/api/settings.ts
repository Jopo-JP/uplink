import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, type Schemas } from "./client";

export type PersonalSettings = Schemas["PersonalSettings"];

const settingsKey = ["me", "settings"] as const;

export function useMySettings() {
  return useQuery({
    queryKey: settingsKey,
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/me/settings");
      if (!data) throw new Error(error?.title ?? "settings request failed");
      return data;
    },
    staleTime: Number.POSITIVE_INFINITY,
  });
}

export function useSaveSettings() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (settings: PersonalSettings) => {
      const { data, error } = await api.PUT("/api/v1/me/settings", { body: settings });
      if (!data) throw new Error(error?.title ?? "saving settings failed");
      return data;
    },
    onMutate: (settings) => queryClient.setQueryData(settingsKey, settings),
    onSettled: () => queryClient.invalidateQueries({ queryKey: settingsKey }),
  });
}
