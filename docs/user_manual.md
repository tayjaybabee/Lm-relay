# User manual

## Sessions and model selection

Conversations are stored locally and can be selected from the conversation
drawer/sidebar. Start a new session when you want an independent context.
The model picker lists discovered models, allows a custom model ID and can
refresh discovery. Choose the correct active server before starting a chat.

Send a prompt with the send button. Streaming shows incoming assistant text
incrementally. Stop generation with the stop control; partial output may be
retained. Regenerate replaces the latest assistant answer with a new request
based on the previous history, so export or copy a response first if needed.

The app sends the selected session's system prompt and non-error conversation
history on each request. Model context windows remain server-dependent.
Reasoning is displayed separately when the server returns supported reasoning
fields or inline think tags; not all models provide reasoning traces.

## Session parameters and reusable defaults

Open **Adjust session parameters** to change the system prompt, temperature,
top-P and max output tokens, then choose **Apply Parameters**. Lower temperature
usually makes sampling more predictable; top-P limits the probability mass
considered for token selection. These are server-dependent sampling controls.
The maximum output token slider is not the full context window.

Use **Named System Prompts** to create, edit, apply or delete prompts. Set a
global default if desired. Under a server's models, open **Edit Profile** to
save defaults for that specific server and model. A model profile can select a
saved prompt, supply a custom prompt, or inherit the global default. Session
edits can be saved as a model profile from the parameter sheet.

For new session defaults, the lookup order is a named per-model prompt, custom
per-model text, global prompt, then the built-in default. Existing session
parameters are stored with the conversation. See {doc}`configuration-reference`
for exact defaults and ranges.

## Images

Attach up to four images per message with the picker or, on supported ChromeOS
layouts, drop images into the chat. Imported images are copied into app-private
storage and converted to JPEG, normally scaled to a maximum dimension of 1600
pixels. Remove unwanted attachments before sending. The server receives image
data in the chat request, including images from eligible prior messages.
A text-only model may reject such a request.

## Desktop and Chromebook use

The app supports resizable windows and a persistent conversation sidebar in
appropriate desktop layouts. Touch is not required. Keyboard shortcuts:

| Shortcut | Action |
| --- | --- |
| Enter | Send from composer |
| Shift+Enter | Insert newline |
| Ctrl+N | New chat |
| Ctrl+K | Model picker |
| Ctrl+, | Session parameters |
| Ctrl+Shift+S | Servers |
| Ctrl+Shift+P | Named system prompts |
| Esc | Close active UI / escape action |

The mobile layout uses the conversation drawer. About and What's New provide
app version information and available release notes.

## Export and delete

Use **Export chat** in the chat header to save Markdown or JSON, optionally
including the system prompt and reasoning. These files are not encrypted;
they reference attachment counts but do not include the image bytes.
Delete unwanted sessions from the sidebar only after saving anything you need.
For cross-device settings and history transfer, use {doc}`backup-and-privacy`.
