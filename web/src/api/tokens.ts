import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, type Schemas } from "./client";

export type TokenInfo = Schemas["TokenInfo"];
export type CreatedToken = Schemas["CreatedToken"];

const tokensKey = ["tokens"] as const;

/** Admins only; the list never contains the tokens themselves. */
export function useTokens() {
  return useQuery({
    queryKey: tokensKey,
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/tokens");
      if (!data) throw new Error(error?.title ?? "tokens request failed");
      return data.tokens;
    },
  });
}

export function useCreateToken() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (request: Schemas["TokenRequest"]): Promise<CreatedToken> => {
      const { data, error } = await api.POST("/api/v1/tokens", { body: request });
      if (!data) throw new Error(error?.title ?? "create failed");
      return data;
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: tokensKey }),
  });
}

export function useRevokeToken() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      const { response } = await api.DELETE("/api/v1/tokens/{id}", { params: { path: { id } } });
      if (!response.ok && response.status !== 404) throw new Error(`revoke failed: ${response.status}`);
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: tokensKey }),
  });
}
