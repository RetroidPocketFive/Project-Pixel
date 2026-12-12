# Pixel Cloud architecture

The user wants both:
1. backup and synchronisation of Pixel memory/conversations; and
2. access to files in connected cloud storage accounts.

These are separate capabilities and must remain separate from cloud AI.

## Planned providers

1. Google Drive first.
2. OneDrive.
3. Dropbox.
4. Nextcloud later.

## Design

Define a provider-neutral interface for listing, reading, uploading, downloading and managing supported files. Implement each provider using its official API and OAuth flow.

The user wants broad access to all files in connected cloud accounts. The implementation must request the broadest access actually offered by each provider and clearly explain any provider/API restrictions. Never bypass OAuth, scopes or provider access controls.

## Backup and sync

- Local-first operation continues without internet.
- Track sync state and conflicts.
- Provide user-visible last-sync status.
- Handle deletion and conflict resolution carefully.
- Require confirmation for destructive cloud operations.
- Disconnecting an account revokes/removes stored credentials where possible.

## Privacy boundary

Cloud storage access does not imply sending file contents to a cloud AI model. Download and process locally where practical. Remote AI processing must be a separate, opt-in feature with clear disclosure.

## Not implemented yet

No OAuth provider, cloud file connector, backup synchronisation or encryption is implemented in this starter repository.
