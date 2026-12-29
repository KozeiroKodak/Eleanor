import { handleUserConnectors } from "./handler.ts";

Deno.serve((req) => handleUserConnectors(req, { env: Deno.env.get, fetchFn: fetch }));
