# Pixel security and recovery plan

Security is a prerequisite for real personal-data backups and deep device access. This document describes the intended design; it does not mean security features are implemented.

## Core requirements

- Use HTTPS/TLS for network traffic.
- Store OAuth tokens using Android Keystore-backed protection where practical.
- Do not log secrets or private document contents.
- Keep credentials and keys out of source control.
- Encrypt sensitive local databases and private backup payloads.
- Encrypt backup data on the device before upload (client-side encryption).
- Keep encryption keys separate from encrypted backup files.
- Provide account disconnect and permission revocation.
- Maintain a user-visible security and action history.

## Recovery design

Planned recovery options:
- authenticator app using TOTP for account verification;
- a high-entropy recovery code/secret generated at setup;
- optional recovery email for notifications and identity verification.

Important: a TOTP code verifies control of an authenticator; it is not an encryption key and cannot decrypt a backup. Email verification alone must never recover the master encryption key.

A future design can derive a key-encryption key from a recovery secret using a password-hardening KDF such as Argon2id or scrypt, then use it to wrap a data-encryption key. The encrypted wrapped key can be stored with the backup. Recovery should happen locally on the new device.

## Loss warning

If all devices and all recovery material are lost, encrypted data may be permanently unrecoverable. Explain this clearly before enabling encrypted backups.

## Before implementation

- Choose and review vetted cryptographic libraries and algorithms.
- Threat-model device theft, malicious apps, compromised accounts and social engineering.
- Rate-limit recovery attempts and protect against replay.
- Test backup restore, key rotation and account disconnection.
- Obtain a security review before treating the system as production-ready.

Never invent or implement custom cryptography.
