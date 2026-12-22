# Contributing and development

## Android build prerequisites

Clone the repository and open it in Android Studio with support for the
repository's Android Gradle Plugin (9.1.1), Gradle wrapper (9.3.1), Kotlin
(2.4.21) and Android SDK 37. Use an appropriate Gradle JDK (JDK 17 or the
Android Studio bundled compatible JDK). The app's Java source and target
compatibility are set to 11; that is not the Gradle runtime requirement.

```bash
git clone https://github.com/tayjaybabee/Lm-relay.git
cd Lm-relay
```

Install the required Android SDK platform through the SDK manager and set
the SDK location via Android Studio or local.properties. Do not commit local
configuration or secrets.

The existing debug signing configuration expects a root debug.keystore with
the standard Android debug alias/passwords. Generate a local one if needed:

```bash
keytool -genkeypair -keystore debug.keystore -storepass android \
  -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
  -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

Do not replace a signing key used for existing installed builds without
understanding Android's update-signature requirements. The release build
expects KEYSTORE_PATH (otherwise my-upload-key.jks), STORE_PASSWORD and
KEY_PASSWORD with alias upload. Keep release secrets outside source control.
The .env.example is a placeholder for the AI Studio integration; local model
chat uses the configured server endpoint, not a required Gemini key.

## Build and tests

From the repository root, with the Android toolchain and signing configured:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

The last command requires a connected emulator or device. On Windows, use
Android Studio's Gradle tasks or a compatible Gradle installation; the current
checkout includes the POSIX gradlew script but not gradlew.bat. Install the
debug APK from app/build/outputs/apk/debug/ using Android Studio or adb.
Use a matching signing key if updating a previous installation.

Unit tests cover request serialization. Robolectric tests cover image import,
vault encryption and migration, model defaults, shortcuts, release notes,
encrypted backup and chat export. Instrumented tests exercise Android
components. Run real-device smoke tests for LAN permissions, authenticated
model discovery, streaming and JSON responses, image input, and backup/restore.
Do not use production credentials or private chats in test fixtures.

## Documentation

The Sphinx site follows the Inspyre-Softworks project conventions: Markdown
with MyST toctrees as in IS Matrix Forge, Read the Docs theme and project
metadata as in inSPy-Logger, separate documentation requirements and a
Read the Docs v2 configuration. No Android installation or signing key is
required to build documentation.

Use Python 3.12 for parity with Read the Docs:

```bash
python -m venv .venv-docs
source .venv-docs/bin/activate
python -m pip install -r docs/requirements.txt
python -m sphinx -W --keep-going -b html docs docs/_build/html
```

On Windows activate using .venv-docs/Scripts/Activate.ps1 or use that
environment's python.exe directly. Open docs/_build/html/index.html.
Treat warnings as errors; Sphinx is capped below 9 to retain Python 3.12
compatibility. Check version changes together with their Python requirements.

For Read the Docs, import the GitHub repository in your RTD account and use
the root .readthedocs.yaml on the desired branch. It installs docs dependencies
and builds docs/conf.py. The account must authorize the integration; the
repository configuration does not create or publish a hosted project itself.

The docs workflow builds the same strict HTML target on documentation changes,
including app version metadata changes. Update user manual, reference and
changelog when relevant. Prefer explicit UI labels, short examples, descriptive
headings, and warnings near destructive operations. Never promise an
untested capability or claim that field-level encryption encrypts all files.
