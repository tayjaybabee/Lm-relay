# Getting started

## Requirements

- An Android 7.0 (API 24) or later device, or a Chromebook supporting Android apps.
- A separately running server implementing OpenAI-compatible model discovery and
  chat completions (LM Studio, BionicGPT or another compatible implementation).
- A network route from the Android device to that server, including any required
  authentication. The app is not an inference engine.
- A model available through that server; image input requires a vision-capable model.

Install a trusted APK built from this repository; see {doc}`contributing` to build
one locally. The repository does not supply a desktop inference server.

## Your first conversation

1. Start the model server, load or make a model available and confirm its listening port.
2. Open LocalNode. Select **Configure local servers** from the chat header.
3. Edit an existing profile or choose **Add Server**. Select the backend preset
   and enter a descriptive name.
4. Enter the server's API base URL, for example
   `http://192.168.1.25:1234/v1` (replace the IP and port with your own).
5. Enter the server's Bearer API key if one is required. Select **Save & Ping**.
6. Check the result and discovered models. Select **Use Server** on the intended
   profile if it is not active.
7. Return to chat. Open **Choose model**, select a discovered model and send a
   short prompt such as "Reply with the word ready."
8. Verify the assistant response; a successful discovery request alone does not
   prove inference works.

```{note}
The first-launch LM Studio and BionicGPT examples use 10.0.2.2, the Android
emulator's host alias. On a real phone or Chromebook, replace this with a
reachable address. localhost refers to the device running LocalNode.
```

For LAN or private remote access, see {doc}`server-configuration`.
