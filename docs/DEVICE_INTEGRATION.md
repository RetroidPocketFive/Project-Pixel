# Pixel Connect — Android device integration

The goal is broad, useful integration with the user's explicit permission. Android does not offer a universal permission that grants unrestricted access to every app or system function.

## Integration methods

| Method | Intended use | Limits |
|---|---|---|
| Android Intents | Launch apps and request supported actions | Apps choose which actions they expose |
| Storage Access Framework | User-authorised documents and folders | Access is scoped to selected items/tree |
| Content Providers | Contacts, calendar and other exposed data | Permissions and provider availability apply |
| Notification Listener | Read notifications and supported notification actions | Special user-granted access; app-specific limits |
| App APIs / SDKs | Integrate with services | Provider authentication, terms and API limits |
| Accessibility Service | Assistive UI interaction where necessary | Sensitive special access; Play policy and user-consent requirements |
| Device/admin APIs | Specific management functions | Usually restricted; some require device-owner or system privileges |

## Permission model

Organise access into understandable categories:

- **Read:** inspect permitted information.
- **Create / change:** add or modify supported information.
- **Automate:** perform a sequence of supported actions.

For every integration, show:
- what Pixel can access;
- why it needs access;
- when access was last used;
- how to revoke it;
- what functions stop working after revocation.

## Consequential actions

Require a clear confirmation before:
- sending a message or email;
- deleting or overwriting files;
- making purchases or payments;
- changing security or account settings;
- sharing private data externally;
- performing actions with legal, financial or safety consequences.

Maintain an activity log that the user can inspect and clear.

## No root assumption

The initial design must not require root. Root-only or privileged functions should not be promised. Capability detection must be performed on the actual device and Android version.
