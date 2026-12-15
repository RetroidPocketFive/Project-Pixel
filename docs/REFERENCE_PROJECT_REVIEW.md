# Reference Project Review

Review date: 2026-12-15

This document records useful implementation references for Project Pixel. It is an engineering review, not a statement that these projects have been fully audited or that every feature works on Pixel's target hardware.

## Summary

The four projects are useful references. Pixel should not replace its Kotlin/Jetpack Compose architecture with an entire React Native or Flutter application. Instead, inspect and selectively port compatible algorithms, native C/C++ integration patterns, data models, tests, and UX ideas.

## Projects reviewed

| Project | Stack | Licence in repository | Most useful references |
|---|---|---|---|
| PocketPal AI | React Native / TypeScript; llama.rn, whisper.rn, ONNX Runtime | MIT | GGUF chat lifecycle, streaming, voice pipeline, tool loop, benchmarking, assistant personas |
| Maid | React Native | MIT | Simple llama.cpp chat app, model import/download, conversation management, generation settings, system prompts |
| Off Grid AI (OGAM) | React Native / TypeScript; llama.rn, whisper.rn, SQLite | MIT | RAG/document knowledge base, embeddings, model lifecycle service, memory-aware loading, diagnostics, streaming orchestration |
| OnDevice-LLM | Flutter / Dart; llama.cpp | MIT | Model catalogue and benchmarking, document collections, voice, local agents, phone-to-PC execution concepts |

Repository links:
- https://github.com/a-ghorbani/pocketpal-ai
- https://github.com/Mobile-Artificial-Intelligence/maid
- https://github.com/off-grid-ai/OGAM
- https://github.com/sebytzr16/OnDevice-LLM

## Fit with Pixel

### 1. Inference runtime and streaming

PocketPal and OGAM use llama.rn, which is a React Native bridge around llama.cpp. Their TypeScript application code is not directly reusable in Pixel's Kotlin/Compose UI. The underlying C/C++ concepts and llama.cpp lifecycle patterns are reusable.

Maid is a useful simpler reference for model selection, conversation setup, system prompts and generation settings.

Recommended Pixel direction:
- Keep the existing PixelAiEngine interface and separate :pixel-llama module.
- Compare Pixel's JNI model lifecycle, prompt formatting, sampling, token decoding and cancellation against llama.rn and the upstream llama.cpp Android example.
- Implement token callbacks/streaming, cancellation, safe unload and robust error reporting before adding more advanced features.
- Keep the llama.cpp dependency pinned and retain ARM64/offline CI checks.

### 2. Document knowledge base

OGAM is the strongest reference for Pixel's planned document knowledge base. Its architecture describes local PDF extraction, chunking, on-device MiniLM embeddings, SQLite storage and cosine-similarity retrieval.

Recommended Pixel direction:
- Build a native Kotlin implementation using Android document APIs and Room/SQLite.
- Keep imported knowledge separate from conversation history, long-term memory and device data.
- Store source filename, page number and chunk metadata so answers can cite document locations.
- Start with text PDFs; add OCR for scanned PDFs later.
- Use retrieved passages as context and clearly distinguish sourced facts from model inference.

### 3. Voice

PocketPal and OGAM use whisper.cpp through whisper.rn. Pixel already has Android's on-device SpeechRecognizer foundation. Compare accuracy, offline availability, language support, model size, latency and licensing before replacing it.

A future local Whisper implementation can live behind PixelVoice so the UI and Pixel Core do not depend on one speech engine. Text-to-speech should also be a replaceable service.

### 4. Memory and low-RAM operation

OGAM's model lifecycle service and its memory/performance loading policies are especially relevant to Pixel's 4 GB physical RAM handset. Its documented distinction between keeping a model resident and unloading it after generation is worth evaluating.

Pixel should measure actual available memory and model allocation rather than rely only on model-file size. Keep one model resident at a time initially. Do not promise that larger models will work until tested on the Oppo.

### 5. Agents and tools

OGAM and OnDevice-LLM are useful references for tool loops and multi-agent workflows. Pixel should not start with parallel agents on the Oppo. First make one local model reliable, then add a small, permission-aware tool system with confirmation for consequential actions.

## Recommended implementation order

1. Stabilise and test the current native llama.cpp model loading and generation on the Oppo.
2. Add token streaming, cancellation, timing and memory diagnostics, using the reference projects and upstream llama.cpp as design references.
3. Add a persistent conversation store.
4. Add local document ingestion and retrieval, initially for text PDFs.
5. Improve voice input and add local text-to-speech.
6. Add a small tool system with explicit permissions and confirmation rules.
7. Consider agents, vision and remote/home-server execution only after the basic companion is useful and stable.

## Licensing and attribution

The four repositories' LICENSE files identify their project code as MIT-licensed. MIT generally permits reuse, modification and distribution, provided the copyright and permission notice is retained in copies or substantial portions of the software.

Before copying any code:
- Keep the original copyright and MIT licence notice with copied or adapted files.
- Add the relevant third-party licence to Pixel's notices/third-party directory.
- Record the source repository, file path, commit SHA, date reviewed and modifications.
- Check licences of dependencies, bundled models, tokenizers, voice models, datasets and other assets separately. An app's MIT licence does not make every model or dependency MIT-licensed.
- Recheck the exact file and current licence at the commit used for any future port.

## Important compatibility cautions

- React Native TypeScript UI and state-management code is not a drop-in replacement for Kotlin/Jetpack Compose.
- Flutter/Dart code is not a drop-in replacement for Kotlin.
- Native C/C++ algorithms and Android-specific Kotlin/Java components are the most promising candidates for direct adaptation.
- Do not copy large frameworks or add React Native/Flutter to Pixel solely to reuse a feature.
- Treat upstream projects as engineering references, not proof that the same model, speed or hardware acceleration will work on the Oppo A60 5G.
- Keep Pixel offline by default. Do not add internet permission or remote inference as an implicit fallback.

## Source documents consulted

- PocketPal AI README and LICENSE: https://github.com/a-ghorbani/pocketpal-ai
- Maid README and LICENSE: https://github.com/Mobile-Artificial-Intelligence/maid
- OGAM README, LICENSE, ARCHITECTURE.md and CODEBASE_GUIDE.md: https://github.com/off-grid-ai/OGAM
- OnDevice-LLM README and LICENSE: https://github.com/sebytzr16/OnDevice-LLM
- llama.cpp Android example: https://github.com/ggml-org/llama.cpp/tree/master/examples/llama.android
