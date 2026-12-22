# API reference

LM Relay is an HTTP **client**, not an API server or Python library. The
following describes the wire contract implemented in LocalNode.

## Model discovery

```http
GET /v1/models HTTP/1.1
Host: 192.168.1.25:1234
Accept: application/json
Authorization: Bearer EXAMPLE_TOKEN
```

The authorization header is omitted when no key is configured. The path
prefix is configurable. Expected response:

```json
{
  "data": [
    {"id": "example-model", "owned_by": "local", "object": "model"}
  ]
}
```

IDs are trimmed, filtered and deduplicated. Optional model metadata is not
needed to use an ID. Empty or unparseable model lists are displayed as
reachable but without available models when HTTP succeeds.

## Chat completions

POST to `/v1/chat/completions` with Content-Type application/json and
the same optional Bearer header.

```json
{
  "model": "example-model",
  "messages": [
    {"role": "system", "content": "You are a concise assistant."},
    {"role": "user", "content": "Reply with the word ready."}
  ],
  "temperature": 0.7,
  "top_p": 0.95,
  "max_tokens": 2048,
  "stream": true
}
```

Text messages use a string content field. For supported vision models a
message instead contains typed text and image_url parts, with an image
data URI containing JPEG base64 data. This illustrative JSON omits the actual
image bytes:

```json
{
  "role": "user",
  "content": [
    {"type": "text", "text": "Describe the image."},
    {"type": "image_url", "image_url": {
      "url": "data:image/jpeg;base64,BASE64_IMAGE",
      "detail": "auto"
    }}
  ]
}
```

The client forwards eligible history (excluding error messages) and the
session system prompt. It does not send saved assistant reasoning as
separate input fields. No tool-calling, agent control or desktop session
synchronization contract is documented by this implementation.

## Streaming responses

With streaming enabled, the client requests text/event-stream. A minimal
response stream is:

```text
data: {"model":"example-model","choices":[{"delta":{"content":"ready"}}]}

data: [DONE]
```

The parser handles single-line data events and raw JSON lines as fallback,
skips comments and malformed chunks, and uses the first choice. It extracts
reasoning_content or reasoning as well as visible content, and separates
inline think tags, even if a tag spans chunks. A JSON response content type
takes the non-streaming path. The client treats `[DONE]` or end of stream
as completion without validating semantic completeness.

For non-streaming, return JSON with choices[0].message.content and optional
model and usage fields; delta is also accepted. Usage may include
completion_tokens and total_tokens. When completion token counts are
unavailable in streaming mode, throughput is estimated from emitted
chunks, not measured model tokens.

HTTP failures use the error envelope's error.message or message where
available. The client emits delta, completed or failure events.

## Test a backend

With a local test server, run the following from a terminal on the host or
another authorized client. Replace the example address, port and model to match
the server. The address must be reachable from the client; `127.0.0.1` works
only when running the commands on the server host.
Use an environment variable containing your token if required; do not
paste a real token into saved scripts. These examples assume an authenticated API.

```bash
curl -fsS -H "Authorization: Bearer $LOCAL_LLM_TOKEN" \
  http://192.168.1.25:1234/v1/models

curl -fsS -H "Authorization: Bearer $LOCAL_LLM_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"model":"example-model","messages":[{"role":"user","content":"Say ready"}],"stream":false}' \
  http://192.168.1.25:1234/v1/chat/completions
```

For servers configured without authentication, omit the Authorization header.
On Windows PowerShell use curl.exe and the corresponding environment-variable
syntax. Run the actual Android test separately to establish phone connectivity.

See the [LM Studio OpenAI-compatible documentation](https://lmstudio.ai/docs/developer/openai-compat/models)
for server-specific behavior.
