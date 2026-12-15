# Replaceable AI engine

## Decision

Project Pixel uses a stable Kotlin contract between Pixel Core and the AI inference engine. The app must not be coupled to one model family, model file format, vendor, or inference runtime.

The first target is the Oppo A60 5G (MediaTek Dimensity 6300, 4 GB physical RAM, 128 GB storage, Android 16). The phone's advertised additional 4 GB is memory extension backed by storage; it is not equivalent to 4 GB of physical RAM.

## Initial hardware strategy

- Begin by benchmarking compact, quantised models in roughly the 1–2 billion parameter range.
- Treat models around 3 billion parameters as experiments, not guaranteed targets.
- Do not target 7B models on this handset.
- Keep context length and output length conservative on the 4 GB device.
- Measure actual memory use, time to first token, generation speed, heat and battery drain before selecting a default model.
- Do not bundle a model in the APK. Model files should be downloaded/imported separately, with storage and integrity checks.

These are starting targets, not performance guarantees. Android background services, the UI, speech recognition and other apps all compete for physical memory.

## Runtime strategy

Investigate llama.cpp as the first local inference backend because its GGUF ecosystem and quantised model support provide a practical path across Android phones and more powerful hardware. Keep it behind the PixelAiEngine interface so it can be replaced if another runtime performs better or offers better Android support.

Candidate model families can change independently of the runtime. Qwen is one family worth benchmarking, but no single model or quantisation is selected by this architecture document.

## Upgrade path

1. **Current phone:** compact quantised on-device model, with conservative context and generation limits.
2. **Better phone/tablet:** install a larger model and raise limits after benchmarking. Pixel Memory, Knowledge, conversations, voice and personality remain separate.
3. **Home AI computer:** optionally connect to a model hosted on a user's own home network. The phone remains the interface and can continue using its local model when disconnected.
4. **Other providers:** add adapters implementing the same contract. Remote services must be opt-in and clearly identified; local-first behaviour remains the default.

## Data that must not live inside model weights

- Pixel Memory and user preferences
- Conversation history
- Uploaded documents and their search index
- Pixel personality and interaction rules
- Device permissions and connection settings

This separation allows the model to be replaced without losing Pixel's identity or personal data. Fine-tuning may be explored later, but it is not required for memory or personalisation.

## Current implementation status

The Kotlin contract at app/src/main/java/com/pixel/aicompanion/ai/PixelAiEngine.kt defines the boundary only. It does not yet load a model, download model files, run inference, or connect voice transcripts to an AI. Those require a runtime adapter, model management and on-device benchmarks.
