import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, type Schemas } from "./client";

export type Session = Schemas["SessionInfo"];

export const sessionKey = ["session"] as const;

/** The logged-in player, or null when this browser is not logged in. */
export function useSession() {
  return useQuery({
    queryKey: sessionKey,
    queryFn: async (): Promise<Session | null> => {
      const { data, response } = await api.GET("/api/v1/session");
      if (response.status === 401) return null;
      if (!data) throw new Error(`session request failed: ${response.status}`);
      return data;
    },
    staleTime: 30_000,
  });
}

export function useLogout() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      await api.DELETE("/api/v1/session");
    },
    onSettled: () => queryClient.setQueryData(sessionKey, null),
  });
}
