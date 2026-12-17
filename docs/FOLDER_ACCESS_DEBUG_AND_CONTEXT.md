# Folder Access, Diagnostics and Context Handling

## Folder access
- Pixel uses Android's Storage Access Framework folder picker.
- The user selects one folder and grants read-only access.
- Pixel stores the persistable URI permission and can restore the folder after app restart.
- The first test lists up to 100 direct child files and reads TXT, Markdown and CSV files up to 100 KB.
- Pixel does not scan outside the selected folder and does not modify files.
- PDF, Word, image OCR, recursive folder traversal and indexing are not included in this first test.
- The user can revoke access from the Pixel screen or Android app settings.

## Debug mode
- Debug mode is off by default.
- Logs remain in app-private storage on the device.
- Logs include model load/generation events, durations, output character counts, folder permission and read events, and errors.
- Prompt contents, document contents, audio, secrets and hidden model reasoning are not logged.
- Logs are bounded to approximately 512 KB and can be viewed, exported by the user or cleared.
- Debug mode records app-visible processing events. It does not expose private chain-of-thought.

## Small model context handling
- The previous long system instruction consumed too much of the 512-token context window on a small model.
- The system instruction is now compact and keeps the core communication and truthfulness requirements.
- Native generation reserves context space for output tokens. It limits the requested output to the remaining context.
- If the prompt itself does not fit, Pixel returns a clearer error that explains what to change.
- The initial native model context remains 512 tokens to avoid increasing memory use on the 4 GB handset. Larger contexts require device testing before they become defaults.

## Known limitations
- Folder contents are not yet indexed or automatically inserted into every prompt.
- The user must read a supported text file and select the summarise action.
- Native generation still returns the complete answer after generation. Token streaming and cancellation are future work.
- Build success does not prove that the folder provider or local model runs correctly on the Oppo handset. Test both on the device.
