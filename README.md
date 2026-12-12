# Project Pixel

**A portable, local-first AI companion for Android.**

Project Pixel is designed to become a personal assistant with an expressive animated face, voice and text interaction, local AI, persistent memory, uploaded personal knowledge, cloud storage, and deep Android integration.

> **Important:** This repository is an early starter scaffold. The animated Android screen and GitHub Actions build workflow are starter components. Local AI inference, speech recognition, persistent memory, document indexing, cloud connectors, encryption, recovery, Pixel Kitchen, and Pixel Connect are planned architecture—not implemented features yet.

## Project principles

- **Local-first:** core functions should continue to work offline wherever practical.
- **Portable:** do not tie the app to Oppo or any one manufacturer.
- **User-controlled:** clear permissions, access visibility, revocation and confirmations.
- **Separate information sources:** Pixel Memory, Pixel Knowledge and Pixel Connect remain distinct.
- **Secure by design:** do not upload private content to cloud AI by default; encrypt private backups client-side before upload.
- **Honest capability reporting:** Pixel must explain when Android, an app, a provider or the device prevents an action.

## Project identity

| Item | Value |
|---|---|
| Project | Project Pixel |
| Android app name | Pixel |
| Application ID | `com.pixel.aicompanion` |
| Primary platform | Android |
| Language | Kotlin |
| UI | Jetpack Compose |
| Build | Gradle / GitHub Actions |

## Main subsystems

- **Pixel Face:** lightweight monochrome animated expression.
- **Pixel Core:** conversation orchestration and model interface.
- **Pixel Local AI:** offline model runtime, initially investigate `llama.cpp` and small quantised models.
- **Pixel Voice:** speech-to-text and text-to-speech.
- **Pixel Memory:** user-controlled persistent preferences and facts.
- **Pixel Knowledge:** uploaded documents, PDFs, images and reference material.
- **Pixel Kitchen:** recipe discovery and guided cooking based on the user's own cookbooks.
- **Pixel Connect:** permission-aware Android app/device integrations and automation.
- **Pixel Cloud:** provider-independent cloud file access and encrypted backup/synchronisation.
- **Pixel Security:** key management, encryption, recovery and audit history.

## Getting started on Android without a PC

1. Create a **private** GitHub repository named `project-pixel`.
2. Download and extract this ZIP on your Android device.
3. Upload the **contents** of the `ProjectPixel` folder to the root of your GitHub repository. Include hidden files and folders such as `.github`.
4. Open the repository's **Actions** tab.
5. Select the workflow named **Android CI** and run it, or push a commit to the `main` branch.
6. When the workflow succeeds, open its run and download the `pixel-debug-apk` artifact.
7. Install the APK on your Android device. You may need to allow installation from your browser or file manager.

GitHub's mobile interface may hide dot-folders. If `.github/workflows/android.yml` is missing from the repository, use GitHub's browser **Desktop site** view to add it.

## Build locally

Requires JDK 17, Android SDK 35 and Gradle 8.9.

```bash
gradle assembleDebug
```

The GitHub Actions workflow installs Gradle and uses GitHub's hosted runner; no PC is required for the intended workflow.

## Hardware reality

The target phone is not yet confirmed. A device with around 4 GB RAM may run a small quantised language model, but speed and usable context will be limited. We must benchmark on the actual device before selecting a model. Larger models, image generation and heavy OCR may need a separate device or optional server.

## Security warning

Do not commit passwords, API keys, OAuth tokens, refresh tokens, encryption keys, authenticator seeds, recovery codes, personal documents or private backups to GitHub. Keep the repository private while the project is experimental.

The starter app does **not** yet implement encryption or secure cloud storage. Do not put real private data into it.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Roadmap](docs/ROADMAP.md)
- [Pixel Connect and Android permissions](docs/DEVICE_INTEGRATION.md)
- [Knowledge and Pixel Kitchen](docs/KNOWLEDGE_AND_KITCHEN.md)
- [Cloud architecture](docs/CLOUD_ARCHITECTURE.md)
- [Security and recovery](docs/SECURITY_AND_RECOVERY.md)
- [OpenClaw assessment](docs/OPENCLAW_ASSESSMENT.md)
- [Contributing](docs/CONTRIBUTING.md)

## License

No license has been selected. The repository is private by default. Decide on a license before publishing or accepting contributions.
