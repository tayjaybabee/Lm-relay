# Server configuration

## Backend presets

The preset selects defaults and connection hints, not a separate transport.

| Preset | Example port | Default API prefix |
| --- | ---: | --- |
| LM Studio | 1234 | /v1 |
| BionicGPT | 7903 | /v1 |
| Custom OpenAI | 8080 | /v1 |

Ports and paths are configurable. Use the actual endpoint exposed by the server.
The custom preset can target compatible endpoints such as llama.cpp, Ollama's
OpenAI-compatible API, vLLM or LocalAI. Compatibility is determined by supported
routes and payloads, not by the preset label.

## Local Wi-Fi

On your host, start the server and permit listening on the appropriate private
network interface. In LM Studio see [Serve on local network](https://lmstudio.ai/docs/developer/core/server/serve-on-network).
Confirm the server's real port in its settings; the default is not mandatory.

Connect the phone to a network that can reach the host. Use its LAN IPv4 address
or a resolvable local hostname in the profile. On Windows, prefer a narrowly
scoped private-network inbound rule for the intended port and clients rather
than turning the firewall off. Enable server-side access control where supported.
Do not forward the port from the public internet.

## Private remote access

A private VPN or authenticated HTTPS reverse proxy can make the same endpoints
reachable off the LAN. For instance, a private Tailscale Serve mapping can proxy
a loopback-only inference API. Configure the phone with the proxy's HTTPS
hostname, any non-default port, and the API prefix. Do not use Tailscale Funnel
or expose an unauthenticated model server publicly.

A web chat frontend is not automatically an OpenAI API. The URL must route to
the actual model endpoints, not an HTML page. HTTPS and a restricted network
scope protect traffic; a Bearer key alone does not encrypt HTTP.

## URL normalization and authentication

LocalNode trims whitespace, adds `http://` to a URL lacking a scheme, removes
trailing slashes, and appends `/v1` if no explicit path is supplied. It preserves
an explicit path. Enter the base prefix, not a full models or completions URL.
For IPv6 use bracket notation and verify reachability.

A nonempty API key becomes an `Authorization: Bearer <key>` header on discovery
and completion requests. Do not put the key in the URL or public bug reports.

## Connection check

Use **Ping & Fetch** to refresh models and latency. A browser check of
`http://192.168.1.25:1234/v1/models` from the actual phone distinguishes a
reachable endpoint from a network failure, though authentication may require
a proper HTTP client rather than a browser.

A successful check can still report no models; confirm the model is available.
If a proxy buffers SSE, try disabling **SSE Token Streaming** and test a normal
JSON completion. See {doc}`troubleshooting` for other errors.
