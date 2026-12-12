# Project Pixel architecture

## High-level design

Pixel is an Android application with a modular core. Interfaces should depend on interfaces/contracts rather than hard-coding one AI model, cloud provider or device manufacturer.

```text
Pixel Android App
├── Pixel Face / Compose UI
├── Conversation Orchestrator
│   ├── Local AI provider
│   └── Optional remote AI provider (off by default)
├── Voice
│   ├── Speech-to-text
│   └── Text-to-speech
├── Personal data
│   ├── Pixel Memory
│   └── Pixel Knowledge
│       ├── Import / OCR / parsing
│       ├── Search index
│       └── Source references
├── Pixel Kitchen
├── Pixel Connect
├── Pixel Cloud
└── Pixel Security
```

## Data boundaries

1. **Pixel Memory:** curated personal facts, preferences and conversation memory.
2. **Pixel Knowledge:** files deliberately uploaded or selected for indexing.
3. **Pixel Connect:** data accessed from device apps and Android APIs under separately granted permissions.
4. **Conversation history:** stored separately and governed by retention controls.

The assistant should identify which source supports an answer. Knowledge answers should include document name and page/section when available.

## Model abstraction

Define a common model interface so the app can switch between:
- local on-device inference;
- a user-configured remote model;
- a future OpenClaw or other agent backend.

A remote backend must be optional and clearly indicated. Cloud file storage does not mean documents are automatically sent to a cloud AI.

## Suggested Android modules (future)

```text
app/
core/
  model/
  conversation/
  memory/
  security/
data/
  database/
  knowledge/
  cloud/
features/
  face/
  chat/
  voice/
  kitchen/
  connect/
```

Start as a single app module while learning; split modules when there is working code to separate.
