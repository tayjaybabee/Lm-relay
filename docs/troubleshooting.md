# Troubleshooting

Begin with the actual active profile, server address, model and error text.
Change one variable at a time; avoid resetting a working network.

| Result | Meaning and next check |
| --- | --- |
| Connection refused | Host reachable but no accepted connection on that port. Confirm server is started, port/interface, and firewall scope. |
| Timeout | Verify phone network, client isolation, permission, firewall and actual server listener. Check server logs at the attempt time. |
| Host not found | Check hostname or IP, private VPN DNS and whether the device can resolve it. |
| HTTP 401 or 403 | Check the Bearer key and server permissions; do not disable server authentication to hide the error. |
| HTTP 404 | Check the API prefix, reverse proxy routing and models path. Do not append /models to the saved base URL. |
| Reachable, no models | Confirm server exposes a nonempty data list of model IDs. A successful HTTP status is not proof of valid discovery JSON. |
| Empty or unexpected response | Verify model ID, API schema, response content type, and whether a proxy returned HTML. |
| Image request rejected | Test a text-only request, then select a model and backend supporting OpenAI-style image_url content. |
| Slow or buffered stream | Compare streaming and JSON modes; inspect server load and proxy buffering. Chat read timeout is configurable. |

## Browser works but the app times out

Test the *same* endpoint from the same phone. Capture one browser request and
one Ping & Fetch attempt against the server logs. If only the browser arrives,
check whether the app is allowed local-network access and whether per-app VPN
settings exclude it. If both arrive, inspect paths, codes and returned schema.

This app targets Android API 37 and declares ACCESS_LOCAL_NETWORK.
On Android 17 or newer, grant local network permission when requested; use the
app's permission banner or Android app settings if denied. Older Android
versions have different permission behavior. See
[Android local network permission](https://developer.android.com/privacy-and-security/local-network-permission).

Model discovery uses an 8-second connect timeout and 12-second read timeout,
independent of the chat read timeout. A successful browser request does not
prove the app uses the same route. Test one harmless completion after discovery.

## Interrupted generations

The client can preserve partial text on explicit stop or record partial text
and an error on transport failure. It does not guarantee resumption of the
same server generation after Android suspends or kills the process. Reopen the
conversation and inspect what was persisted before regenerating. Keep the
server awake during a long response.

## Backup and import errors

Confirm the file is the .localnode envelope rather than a raw chat JSON export.
Verify the passphrase, file size (maximum 5 MiB on import), and whether the
file was edited or corrupted. Test recovery on a separate device or test
profile if possible. Do not delete original data to troubleshoot an import.

## Reporting a problem

Include app version, Android version, device type, backend/version, sanitized
base URL, precise error, replication steps, and redacted server status/logs.
Note whether model discovery and a text-only completion work independently.
Never attach API keys, recovery keys, private chats, or secret settings backups.
