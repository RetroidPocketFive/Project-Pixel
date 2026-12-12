# Contributing to Project Pixel

## Current stage

This repository is an early learning scaffold. Keep changes small, explain their purpose and avoid claiming planned functionality is complete.

## Development principles

- Kotlin and Jetpack Compose for the Android app.
- Manufacturer-independent Android APIs.
- Local-first processing wherever practical.
- Explicit permissions and visible user controls.
- No secrets or personal data in commits.
- Keep Pixel Memory, Pixel Knowledge and Pixel Connect logically separate.
- Add tests for data handling, permissions, sync and security-sensitive behaviour.

## Before submitting changes

- Build the debug app.
- Test on a real device when possible.
- Document Android version and permissions required.
- Explain any network or data-sharing behaviour.
- Update the roadmap and docs to reflect actual implementation status.

## Secrets

Never add API keys, OAuth client secrets, tokens, private keys, authenticator seeds or recovery codes to Git. Use GitHub Actions secrets only for CI values that genuinely need to be secret, and never print them in logs.
