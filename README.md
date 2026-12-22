# LM Relay / LocalNode

LocalNode is the Android client for LM Relay, an OpenAI-compatible mobile
interface for local AI backends including LM Studio and BionicGPT. It does
not run the models on the phone.

## Features

- Server profiles, model discovery and streaming or JSON chat.
- Saved conversations, reasoning display and vision attachments.
- Named system prompts and per-server/model settings.
- Android Keystore encryption of sensitive fields, portable encrypted
  backups and Markdown/JSON chat export.
- Responsive phone, tablet and Chromebook layouts with keyboard shortcuts.

## Documentation

- [Getting started](docs/getting-started.md)
- [Server configuration](docs/server-configuration.md)
- [User manual](docs/user_manual.md)
- [Backups and privacy](docs/backup-and-privacy.md)
- [Troubleshooting](docs/troubleshooting.md)
- [Configuration reference](docs/configuration-reference.md)
- [HTTP API reference](docs/api-reference.md)
- [Architecture](docs/architecture.md)
- [Build, test and contribute](docs/contributing.md)
- [Release history](docs/changelog.md)

The documentation uses Sphinx and MyST and includes a Read the Docs v2
configuration. Build locally with Python 3.12:

```bash
python -m pip install -r docs/requirements.txt
python -m sphinx -W --keep-going -b html docs docs/_build/html
```

## Quick start

Install a build of LocalNode on Android, start your OpenAI-compatible server,
then configure its reachable URL in Local Servers. Use **Save & Ping**, pick a
model and send a message. For example, on a private LAN the URL might be
http://192.168.1.25:1234/v1 (substitute your actual address and port).
Use authentication and a trusted network; avoid exposing an inference
server publicly.

See the [contributor guide](docs/contributing.md) for Android build prerequisites.
