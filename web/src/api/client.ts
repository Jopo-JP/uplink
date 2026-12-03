import createClient, { type Middleware } from "openapi-fetch";
import type { components, paths } from "./schema";

export type Schemas = components["schemas"];

const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

/** Uplink rejects writes without this header (CSRF protection, see docs/configuration.md). */
const csrfHeader: Middleware = {
  onRequest({ request }) {
    if (!SAFE_METHODS.has(request.method)) {
      request.headers.set("X-Uplink-CSRF", "1");
    }
    return request;
  },
};

/** Typed client for api/openapi.yaml. The page and the API share one origin. */
export const api = createClient<paths>({ baseUrl: "", credentials: "same-origin" });
api.use(csrfHeader);
