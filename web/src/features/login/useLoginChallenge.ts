import { useQueryClient } from "@tanstack/react-query";
import { useCallback, useEffect, useRef, useState } from "react";
import { api } from "@/api/client";
import { sessionKey } from "@/api/session";

const POLL_MS = 2000;

export type LoginState =
  | { phase: "starting" }
  | { phase: "waiting"; code: string; command: string; deadline: number }
  | { phase: "rateLimited"; retryAt: number }
  | { phase: "unavailable" }
  | { phase: "error" };

/**
 * Runs the login-by-code flow: create a challenge, show its code, poll until the player has typed
 * `/uplink link <code>`, and start over when the code expires. On success the session query is
 * filled, which switches the app to the logged-in view.
 */
export function useLoginChallenge(): { state: LoginState; restart: () => void } {
  const queryClient = useQueryClient();
  const [state, setState] = useState<LoginState>({ phase: "starting" });
  const generation = useRef(0);

  const start = useCallback(async () => {
    const current = ++generation.current;
    setState({ phase: "starting" });
    const { data, response } = await api.POST("/api/v1/login/challenges");
    if (current !== generation.current) return;
    if (data) {
      // The server's clock may differ from ours; count down from the relative lifetime.
      setState({
        phase: "waiting",
        code: data.code,
        command: data.command,
        deadline: Date.now() + data.expiresInSeconds * 1000,
      });
    } else if (response.status === 429) {
      const seconds = Number(response.headers.get("Retry-After") ?? "30");
      setState({ phase: "rateLimited", retryAt: Date.now() + seconds * 1000 });
    } else if (response.status === 503) {
      setState({ phase: "unavailable" });
    } else {
      setState({ phase: "error" });
    }
  }, []);

  // Start exactly one challenge per page. React's StrictMode runs effects twice in development;
  // two challenges would race for the login cookie and the page could show the other one's code.
  const started = useRef(false);
  useEffect(() => {
    if (started.current) return;
    started.current = true;
    void start();
  }, [start]);

  // Poll for the session while a code is shown; renew the code when it expires.
  useEffect(() => {
    if (state.phase !== "waiting") return;
    const current = generation.current;
    const timer = window.setInterval(async () => {
      if (Date.now() >= state.deadline) {
        window.clearInterval(timer);
        void start();
        return;
      }
      const { data, response } = await api.POST("/api/v1/login/session");
      if (current !== generation.current) return;
      if (response.status === 200 && data && "player" in data) {
        window.clearInterval(timer);
        queryClient.setQueryData(sessionKey, data);
      } else if (response.status === 410) {
        window.clearInterval(timer);
        void start();
      }
    }, POLL_MS);
    return () => window.clearInterval(timer);
  }, [state, start, queryClient]);

  // After a rate limit, try again once the server allows it.
  useEffect(() => {
    if (state.phase !== "rateLimited") return;
    const timer = window.setTimeout(() => void start(), Math.max(0, state.retryAt - Date.now()));
    return () => window.clearTimeout(timer);
  }, [state, start]);

  return { state, restart: () => void start() };
}
