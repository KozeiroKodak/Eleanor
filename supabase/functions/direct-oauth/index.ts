import { handleDirectOAuth } from "./handler.ts";
Deno.serve((req) => handleDirectOAuth(req, { env: Deno.env.get, fetchFn: fetch }));
