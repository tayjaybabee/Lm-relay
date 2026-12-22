# Configuration reference

## Server profile

| Setting | Default or behavior |
| --- | --- |
| Profile Name | User-provided label; falls back to preset display name |
| Backend Preset | LM Studio; BionicGPT and Custom OpenAI available |
| Server Base URL | First-launch LM Studio: http://10.0.2.2:1234/v1 |
| Bearer API Key | Empty unless provided |
| Default Model ID | Empty; discovery can set the default |
| SSE Token Streaming | Enabled |
| Read Timeout | 120 seconds; UI 30–300 seconds in 15-second increments, request clamps to 15–600 |
| Active profile | One server selected for chat |

The first-launch BionicGPT example uses http://10.0.2.2:7903/v1.
Discovery caches model identities and diagnostics per server. The model ID
must exactly match one accepted by the backend.

## Session and model profile

| Parameter | Default | UI range |
| --- | --- | --- |
| Temperature | 0.7 | 0–2 in 0.05 steps |
| Top-P | 0.95 | 0.05–1 in 0.05 steps |
| Max Output Tokens | 2048 | 256–8192 in 256-token steps |
| System Prompt | Built-in helpful local assistant instruction | Free text or named prompt |

Model profiles are keyed by server ID and model ID. The session stores its
own model, prompt and parameters separately. The server may enforce narrower
ranges or ignore unsupported parameters.

## Limits and diagnostics

| Item | Value |
| --- | --- |
| Images per message | 4 |
| Normal image maximum dimension | 1600 px (1024 px decode fallback) |
| JPEG compression quality | 85 |
| Discovery connect / read timeout | 8 s / 12 s |
| Chat connect / write timeout | 15 s / 60 s |
| Import file size | 5 MiB |
| Import servers / prompts / model profiles | 200 / 500 / 1000 |
| Import conversations / messages per chat | 500 / 2000 |

Limits describe current client implementation, not server capacity. For details
on encrypted fields and archive contents see {doc}`backup-and-privacy`.
