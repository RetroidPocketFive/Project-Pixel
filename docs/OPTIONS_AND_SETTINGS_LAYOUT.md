# Options & Settings layout

The Options & Settings screen is grouped into visually distinct panels. The existing controls and callbacks remain in place; this change is a presentation and navigation-clarity improvement, not a feature rewrite.

## Current panels

1. Voice & interaction — microphone start/stop, recognition status and transcript.
2. Local AI model — GGUF import, native model load/unload and model status.
3. Pixel Folder — choose/revoke the single managed folder and access supported files.
4. Pixel Library — document catalogue, priorities, extracted-text export, SQLite backup and restore.
5. Debug & development — diagnostic log, opt-in full question/answer capture, exports and feedback.
6. Developer state preview — existing expression-state controls used during testing.

Panels use a consistent dark surface, rounded corners, padding and short descriptions. The page remains vertically scrollable and retains the existing back-to-home action.

## Not included in this change

Personality configuration, cloud accounts, speech output, and expanded Android integrations are not presented as working settings because those features are not implemented yet. They can be added as their functionality is developed.

## Validation

- Automated Android CI builds the debug APK and runs unit tests.
- Handset review is still required for spacing, scrolling, touch targets and readability on different display sizes.
