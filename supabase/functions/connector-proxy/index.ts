import { handleConnectorProxy } from "./handler.ts";

Deno.serve((req: Request) =>
  handleConnectorProxy(req, {
    env: (name: string) => Deno.env.get(name),
    fetchFn: fetch,
  })
);
