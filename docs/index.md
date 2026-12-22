# LM Relay Documentation

Welcome to LM Relay's documentation! **LocalNode** is the Android app in
the LM Relay repository. It connects phones and Chromebooks to a separately
running local language-model server through an OpenAI-compatible HTTP API.

The app supports model discovery, streaming conversations, reasoning displays,
image attachments, reusable prompts and model profiles, encrypted settings
backups, and chat export. Models execute on the server, not the Android device.

## How to use this manual

- New users: begin with the getting-started guide, then configure a server.
- Existing users: consult the user manual, settings reference and troubleshooting.
- Contributors: see architecture, API reference and development instructions.

```{toctree}
:maxdepth: 2
:caption: User guide

getting-started
server-configuration
user_manual
backup-and-privacy
troubleshooting
```

```{toctree}
:maxdepth: 2
:caption: Technical reference

configuration-reference
api-reference
architecture
contributing
changelog
```

## Indices and tables

- {ref}`genindex`
- {ref}`search`
