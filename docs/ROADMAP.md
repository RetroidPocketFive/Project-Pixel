# Project Pixel roadmap

This is a proposed sequence, not a claim that the features are already implemented.

## Phase 0 — foundation
- [x] Create Android project scaffold.
- [x] Add basic monochrome Compose face with blink animation.
- [x] Add GitHub Actions debug APK workflow.
- [ ] Run first successful GitHub build and install APK on target phone.
- [ ] Confirm target device model, Android version, RAM and available storage.

## Phase 1 — usable companion
- [ ] Chat screen and conversation state.
- [ ] Local persistence for conversation history.
- [ ] Voice input and Android text-to-speech.
- [ ] Face states: neutral, listening, thinking, speaking, happy, curious, confused, sleepy.

## Phase 2 — local intelligence
- [ ] Benchmark small quantised models on the actual phone.
- [ ] Integrate a local inference runtime (investigate llama.cpp).
- [ ] Model download, integrity verification and storage management.
- [ ] Offline mode and clear model/runtime status.

## Phase 3 — memory and knowledge
- [ ] Pixel Memory with user review, correction and deletion.
- [ ] Pixel Knowledge import pipeline for PDF and text documents.
- [ ] OCR for scanned pages and image-based PDFs.
- [ ] Search and retrieval with source citations.
- [ ] Knowledge remains separate from device data.

## Phase 4 — Pixel Kitchen
- [ ] Recipe extraction and structured recipe records.
- [ ] Search by dish, ingredient, time and dietary filters.
- [ ] Guided cooking mode with step tracking and timers.
- [ ] Scale quantities and suggest substitutions.
- [ ] Cite cookbook title and page; flag uncertain OCR or measurements.

## Phase 5 — cloud and security
- [ ] Provider-neutral cloud connector interface.
- [ ] Google Drive first; then OneDrive and Dropbox; Nextcloud later.
- [ ] OAuth account connection and revocation.
- [ ] Client-side encryption before private backup upload.
- [ ] Recovery design, authenticator support and recovery codes.
- [ ] Backup/restore tests before storing real private data.

## Phase 6 — Pixel Connect
- [ ] Permission dashboard and access log.
- [ ] Launch apps through Android intents.
- [ ] User-selected file access through Storage Access Framework.
- [ ] Calendar and contacts through Android providers.
- [ ] Notification access only after explicit user grant.
- [ ] Carefully scoped accessibility integration if justified.
- [ ] Confirm before destructive or consequential actions.

## Phase 7 — agent orchestration and OpenClaw evaluation
- [ ] Evaluate whether OpenClaw is useful as an optional external agent service.
- [ ] Keep local Pixel operation independent of that service.
- [ ] Define a secure, authenticated connector and narrow tool permissions.
- [ ] Threat-model prompt injection from documents, websites and third-party skills.

## Phase 8 — optimisation and portability
- [ ] Test on more than one Android manufacturer.
- [ ] Battery, thermal and memory profiling.
- [ ] Backup migration between devices.
- [ ] Accessibility and privacy review.
