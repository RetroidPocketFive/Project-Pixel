# Upgradeable AI Engine Architecture

## Goal

Project Pixel must be portable across phones and other hardware. Its identity, memory, knowledge base, conversation history, voice, face and Android integrations must not depend on a particular language model or inference runtime.

The AI engine is a replaceable service behind a stable application interface.

## Confirmed first target device

The initial target supplied by the project owner is:

- Device: OPPO CPH2683 / A60 5G
- SoC: MediaTek Dimensity 6300
- Physical RAM: 4 GB
- Virtual RAM expansion: up to 4 GB (storage-backed; do not count as physical RAM)
- Storage: 128 GB
- Android: 16

Model sizing and performance decisions must be based on 4 GB physical RAM. Virtual RAM is not a reliable substitute for working memory and may increase storage wear and latency.

## Separation of responsibilities

### Pixel Core owns
- Personality and system instructions
- Conversation orchestration and interaction state
- User memory and preferences
- Document knowledge base and retrieval
- Voice input/output coordination
- Permissions, confirmations and audit history
- Face animation and device integrations

### AI Engine owns
- Loading and unloading a model
- Token generation
- Streaming partial output
- Cancellation
- Reporting model capabilities and resource requirements
- Returning structured tool-call proposals where supported

The engine must not own the only copy of user memory, conversation history, personality or documents.

## Stable application contract

Introduce a Kotlin interface (proposed name: `PixelAiEngine`) with operations equivalent to:

- `load(model: ModelDescriptor)`
- `generate(request: GenerationRequest): Flow<GenerationEvent>`
- `cancel()`
- `unload()`
- `status(): EngineStatus`
- `capabilities(): EngineCapabilities`

The contract should support streaming tokens, completion, recoverable errors and cancellation. Keep runtime-specific types out of the app-facing interface.

A model descriptor should include a stable ID, display name, model family, file format, quantisation, expected memory class, context limit and licence/source metadata. Do not hard-code a single model into Pixel Core.

## Initial implementation direction

- Runtime candidate: llama.cpp, behind the engine interface.
- Model candidate for first handset experiments: Qwen2.5-0.5B-Instruct in GGUF Q4 quantisation.
- This is a starting benchmark candidate, not a permanent commitment or a promise of acceptable speed.
- Test a larger 1B–1.5B class model only as an optional experiment if measured free memory, thermal behaviour and token speed allow it.
- Measure cold-start time, peak memory, tokens/second, battery use, thermal throttling and stability during voice + UI activity before selecting a default.

The 0.5B model is intended for basic local conversation and integration testing. It will not provide high-end reasoning. Model quality and speed must be measured on the actual handset.

## Hardware profiles and model selection

Pixel should use capability profiles rather than device-name checks. A profile can include:
- Available memory budget
- CPU instruction/runtime support
- Optional accelerator availability
- Storage available for model files
- Thermal and battery constraints

Suggested profile tiers:
1. Entry phone: very small quantised models, short context, conservative thread count.
2. Mid-range phone/tablet: larger quantised models where benchmarks permit.
3. High-end phone/tablet: larger models and longer context where benchmarks permit.
4. Home AI host: optional remote inference endpoint on the user's own network.

Never assume that a newer phone can run a model solely from its advertised RAM; benchmark the actual device and leave memory headroom for Android and Pixel.

## Model portability and storage

- Store model files separately from the APK and application data database.
- Use Android's Storage Access Framework to let the user import a model file from local storage.
- Validate format, metadata, file size and available storage before loading.
- Allow the active model to be changed without migrating memory or conversations.
- Keep model provenance and licence information visible.
- Do not bundle large model weights into the application APK.
- Do not add network permission or automatic model downloading as part of the first offline implementation. Any future download/update feature must be an explicit, separately reviewed capability.

## Privacy and safety

- Initial local inference should work without an internet permission.
- No silent cloud fallback. If a selected local engine is unavailable, explain the problem rather than sending prompts elsewhere.
- Keep secrets and personal data out of model metadata and logs.
- Treat model-generated tool calls as proposals. Pixel Core must check permissions and request confirmation for consequential actions.
- Memory and knowledge retrieval remain controlled by Pixel Core, not by the model runtime.

## Future expansion

The same interface can later support:
- Different GGUF models and newer model families
- Alternative on-device runtimes
- A more powerful local home server over the LAN
- Optional cloud inference only if explicitly enabled by the user
- Fine-tuned or specialised models, without making them the owner of Pixel's persistent memory

## Implementation sequence

1. Add the engine interface, request/event types, model descriptor and fake engine for tests.
2. Add a model catalogue and hardware capability profile without selecting a model automatically.
3. Integrate llama.cpp as an isolated runtime module.
4. Import a GGUF model using the Storage Access Framework.
5. Benchmark the 0.5B Q4 candidate on the CPH2683.
6. Connect speech transcripts to Pixel Core and the engine; add local text-to-speech as a separate subsystem.
7. Add optional larger-model and home-server profiles after the first device is stable.
