# Architecture and internal reference

The Android app uses Kotlin, Jetpack Compose and Material 3, coroutines/Flow
for asynchronous state, Room for persistence, and OkHttp/Moshi for networking
and serialization. The repository is the boundary between screen state,
persistence and network operations.

```text
Compose screens / components
           |
   LocalNodeViewModel (StateFlow)
           |
    LocalNodeRepository
       /       |        \
  Room DAOs  Vault   LocalLlmApiClient
       |                  |
  local data       OpenAI-compatible server
```

## Major source modules

Paths below are relative to app/src/main/java/com/example/ in the repository.

| Package / type | Responsibility |
| --- | --- |
| MainActivity | Compose entry point, adaptive layout and shortcut routing |
| ui.LocalNodeViewModel | Screen/session state, generation jobs, profile management, backup/export orchestration |
| ui.screens | Chat and local server screens |
| ui.components | Message rendering, model/parameter editors, permission, export and backup dialogs |
| ui.desktop.ChromeOsSupport | Desktop layout detection, keyboard routing |
| ui.permissions.LocalNetworkPermissionHelper | Local network permission checks |
| data.repository.LocalNodeRepository | Store/read entities, effective defaults, backup conversion and request composition |
| data.local.LocalNodeDatabase | Room schema version 3, DAOs, migrations 1→2 and 2→3 |
| data.remote.LocalLlmApiClient | Base URL normalization, discovery, response parsing and diagnostics |
| data.remote.OpenAiModels | Request, response and multimodal JSON models |
| data.media.ImageAttachmentManager | Image import, rescaling, encoding and cleanup |
| data.security.LocalCryptoVault | Field encryption using Android Keystore |
| data.security.SettingsBackupCrypto | Portable encrypted backup envelopes |
| data.export.ChatExporter | Markdown/JSON conversation serialization |
| data.app.ReleaseNotes | Built-in release highlights and version tracking |

## Request lifecycle

The view model saves the user message and starts a generation coroutine.
The repository obtains the session and history, turns images into data URIs,
and delegates to the API client. Streaming deltas update view state; a
completed result persists assistant text, reasoning and available timing
metadata. A failure persists an error entry and any accumulated content.
Stopping cancels the job and saves available partial text.

## Persistence and relationships

Room tables: server_profiles (endpoint and discovery state), conversations
(server ID, model and session settings), messages (conversation ID with
cascade delete), system_prompts (named defaults) and model_profiles
(unique server ID/model ID, optional named prompt link). The model-profile
foreign keys cascade on server deletion and null out deleted named prompts.
Images are stored as app-private files with paths referenced by messages.
The database schema is migrated rather than rebuilt on version 1 or 2 upgrades.

Field-level encryption lives in the repository, not the Room database engine.
The portable backup serializes data independently of its database IDs and
maps references on import. Do not rely on copying the database for migration.

## Source traceability

This reference describes app version 13.0, at the source revision
[69d7525](https://github.com/tayjaybabee/Lm-relay/tree/69d7525e86241257315b794b3be65369f0c23442/app/src/main/java/com/example).
Update documentation alongside changes to UI labels, schema, limits, API
serialization or security behavior. Kotlin API reference here is handwritten
rather than Python autodoc, which cannot import Android types.
