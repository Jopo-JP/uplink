import { useQueryClient } from "@tanstack/react-query";
import { createContext, type ReactNode, useContext, useEffect, useState } from "react";
import type { Schemas } from "./client";
import { sessionKey } from "./session";

export type StreamStatus = "connecting" | "live" | "reconnecting";

export type Live = {
  status: StreamStatus;
  tick: Schemas["TickStatus"] | null;
  players: Schemas["PlayerList"] | null;
  dimensions: Schemas["DimensionList"] | null;
  jvm: Schemas["JvmStatus"] | null;
};

const EMPTY: Live = { status: "connecting", tick: null, players: null, dimensions: null, jvm: null };
const LiveContext = createContext<Live>(EMPTY);

const EVENTS = {
  "server.tick": "tick",
  "server.players": "players",
  "server.dimensions": "dimensions",
  "server.jvm": "jvm",
} as const;

/**
 * One `/api/v1/events` stream for the whole app (see api/sse.md). A new stream first receives the
 * latest value of every event, so no initial requests are needed. When the server refuses the
 * stream (logged out, expired), the session is re-checked, which shows the login page.
 */
export function LiveProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [live, setLive] = useState<Live>(EMPTY);

  useEffect(() => {
    const source = new EventSource("/api/v1/events");
    source.onopen = () => setLive((current) => ({ ...current, status: "live" }));
    for (const [event, field] of Object.entries(EVENTS)) {
      source.addEventListener(event, (message) => {
        const data = JSON.parse((message as MessageEvent<string>).data);
        setLive((current) => ({ ...current, status: "live", [field]: data }));
      });
    }
    source.onerror = () => {
      if (source.readyState === EventSource.CLOSED) {
        void queryClient.invalidateQueries({ queryKey: sessionKey });
      } else {
        setLive((current) => ({ ...current, status: "reconnecting" }));
      }
    };
    return () => source.close();
  }, [queryClient]);

  return <LiveContext.Provider value={live}>{children}</LiveContext.Provider>;
}

export function useLive(): Live {
  return useContext(LiveContext);
}
