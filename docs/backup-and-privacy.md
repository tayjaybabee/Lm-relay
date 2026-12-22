# Backup, security and privacy

## Encrypted settings backup

Open **Encrypted Backup** to export server profiles, API keys, named system
prompts, model profiles and optionally conversations and their messages.
Choose a strong unique passphrase (minimum eight characters) or generate
a recovery key. Confirm the key, select whether to include chats and save
the .localnode file through the Android document picker. Keep the key apart
from the backup; the app cannot recover a lost key.

To restore, open the import tab, select the backup file and enter its original
key. Choose **Merge** to update matching settings and add new ones, or **Replace**
to replace all existing settings and conversation history.
Back up the destination first. Merge matches prompt names and server URLs
(and names when available). Conversations are imported separately: a chat with
the same title and creation time is skipped entirely, so its existing history
is not updated and newer messages in the backup are not restored. Merge is not
a read-only preview or guaranteed deduplication of chat history.

```{warning}
Only import backups from trusted sources. Verify imported server URLs and API
keys before sending chats: an imported server can become active and receive
your chat history and configured key.

Replace deletes all existing servers, prompts, model profiles and chats, even
when a backup has empty or invalid categories or was exported without chats.
Image files are not included in the current encrypted settings backup.
Do not treat it as a complete archive of multimodal chats. Replacement can
delete existing records. Verify the restored profiles and history before
discarding your previous backup.
```

## What is stored and sent

Room stores servers, prompts, conversation metadata, messages and model
profiles. The app encrypts API keys, named prompt content, custom model
prompt content and conversation system prompts with AES-GCM using an Android
Keystore key. The repository also migrates legacy plaintext values in these
fields. This is field-level encryption, not full-database encryption:
ordinary chat text, reasoning, profile metadata and attachments are not
protected by that same field encryption. Device access and screen security
matter. An unreadable encrypted field can return an empty value.

The backup format is versioned JSON with AES-256-GCM authenticated encryption,
a random salt and IV, and a passphrase-derived key (PBKDF2-HMAC-SHA256 by
default; a legacy SHA-1 fallback exists for platforms without SHA-256).
The envelope records the KDF and iteration count. Default iterations: 210,000.
A generated recovery key is preferred to a short memorized passphrase.
Import rejects files exceeding 5 MiB and applies record count limits.

The manifest disables Android automatic application backup. Manual Markdown
and JSON exports are plaintext. The server still receives prompts, selected
history and images; its own logs, retention and authentication are independent
of LocalNode. HTTP is allowed for local endpoints but is not encrypted.
Use HTTPS and a trusted restricted network for sensitive conversations.

## Recovery

Keep a tested encrypted backup and recovery key before reinstalling or replacing
a device. The local Keystore key is device-specific; copying the database
alone does not restore encrypted fields. If decryption fails, restore a known
good backup or re-enter the affected credentials, rather than assuming the
original value can be recovered. Never include actual tokens or private chat
content in diagnostic screenshots.
