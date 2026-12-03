import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import type { Schemas } from "@/api/client";
import { sessionKey } from "@/api/session";

export type TickStatus = Schemas["TickStatus"];
export type StreamStatus = "connecting" | "live" | "reconnecting";

/**
 * Live `server.tick` events from `/api/v1/events` (see api/sse.md). The browser reconnects on its
 * own; when the server refuses the stream (logged out, session expired) the session is re-checked,
 * which shows the login page.
 */
export function useServerTick(): { tick: TickStatus | null; status: StreamStatus } {
  const queryClient = useQueryClient();
  const [tick, setTick] = useState<TickStatus | null>(null);
  const [status, setStatus] = useState<StreamStatus>("connecting");

  useEffect(() => {
    const source = new EventSource("/api/v1/events");
    source.onopen = () => setStatus("live");
    source.addEventListener("server.tick", (event) => {
      setTick(JSON.parse((event as MessageEvent<string>).data) as TickStatus);
      setStatus("live");
    });
    source.onerror = () => {
      if (source.readyState === EventSource.CLOSED) {
        void queryClient.invalidateQueries({ queryKey: sessionKey });
      } else {
        setStatus("reconnecting");
      }
    };
    return () => source.close();
  }, [queryClient]);

  return { tick, status };
}
