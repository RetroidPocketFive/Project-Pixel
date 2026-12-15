# Project Pixel — Identity and Reuse Principles

## Product identity

Project Pixel is its own product. It is not a clone, fork, rebrand or wrapper around PocketPal AI, Maid, Off Grid AI or OnDevice-LLM.

Pixel's identity is defined by:
- Its simple, expressive pixel face and personality.
- Its local-first behaviour and clear privacy boundaries.
- Its persistent, user-controlled memory and personal knowledge.
- Its permission-aware Android integration.
- Its ASD-STE100-inspired communication approach, used naturally rather than mechanically.
- Its replaceable AI engine, so Pixel can improve without losing its identity or user data.

## How external projects should influence Pixel

Use other open-source projects as engineering references and sources of proven implementation ideas. Reuse code only when it provides a clear advantage and its licence and dependencies have been checked.

For each candidate feature:
1. Identify the user problem Pixel needs to solve.
2. Study at least one established implementation where practical.
3. Check source code, tests, maintenance state, licence and dependency licences.
4. Decide whether to adapt native code, port an algorithm, use a small library, or implement the idea in Pixel's architecture.
5. Keep Pixel's interfaces, data model, UI and permission rules consistent.
6. Add tests and document the source and any modifications.
7. Benchmark on the actual target device. A feature that works on a flagship phone is not automatically suitable for the Oppo A60 5G.

## Architecture rules

- Keep Kotlin and Jetpack Compose as Pixel's Android application architecture.
- Keep Pixel Core independent from any specific model or inference runtime.
- Keep the AI engine replaceable. llama.cpp is an implementation choice, not Pixel's identity.
- Keep memory, conversations, imported documents, device data and cloud backups as separate data domains.
- Keep local-first behaviour. Do not silently send prompts, documents or personal data to a remote service.
- Do not add network access or cloud inference as an automatic fallback.
- Require explicit permission and confirmation for consequential device actions.
- Prefer small, testable modules over copying a complete application or introducing a second app framework.

## Reference projects

The current initial reference set is recorded in [REFERENCE_PROJECT_REVIEW.md](REFERENCE_PROJECT_REVIEW.md):
- PocketPal AI
- Maid
- Off Grid AI (OGAM)
- OnDevice-LLM

This list can grow. No project is automatically preferred for every feature; select the best reference for the problem being solved.

## Development priorities

1. Make local inference reliable on the current Oppo before expanding scope.
2. Add streaming, cancellation, diagnostics and measured memory management.
3. Add persistent conversation history.
4. Build a source-aware local document knowledge base.
5. Improve voice input and add local speech output.
6. Add carefully permissioned Android tools and integrations.
7. Explore vision, agents, multi-device synchronisation and optional home-server execution only when the foundations are stable.

## Attribution and supply-chain records

For every copied or substantially adapted external code component, record:
- Original repository URL.
- Original file path or component.
- Exact upstream commit or release.
- Licence and required notices.
- Pixel file path.
- Summary of changes made.
- Relevant dependency and model licences.

Do not assume an application's licence also covers its dependencies, model weights, tokenizers, datasets, voices or other assets.
