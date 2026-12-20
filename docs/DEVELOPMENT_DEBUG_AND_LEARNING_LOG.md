# Development Debug and Learning Log

## Two separate logs

### Debug Mode
The existing diagnostic log records technical events such as model load, errors, voice state, folder access and PDF indexing. It does not record full prompts or answers.

### Development capture
This is a separate, opt-in mode. When enabled it records:
- Full question text and the answer returned by the local model.
- Model filename, load duration, success/failure, generation duration and output character count.
- Output characters per second (characters, not tokens).
- Configured context capacity, number of messages in the request and requested maximum output tokens (these are settings, not measured token usage).
- App Java heap usage at the end of a successful generation.
- Document indexing/search events, search text, matched passage count, document names and page numbers.
- Document source/page attached to passage-based questions.
- User feedback ratings.

Voice audio is never recorded. A recognised voice transcript is treated as a question and is stored only when Development capture is enabled.

## Storage and privacy
- Records are stored in the app-private file `pixel-development.jsonl`.
- The file is local to this Android installation and is not cloud-synced by this feature.
- Full questions and answers can contain personal or sensitive text. Keep capture off when using private material.
- The user can turn capture off, view recent records, export the JSON Lines file, or clear it.
- The file is bounded to approximately 2 MB / the latest 300 records.
- This is development telemetry, not Pixel's conversation memory or knowledge base.

## What the current performance values mean
The current native generation API returns answer text only. It does not expose prompt token count, generated token count, time-to-first-token, or per-token timings. Therefore the log records elapsed generation time and output characters/second. It does not invent tokens/second or exact context use.

The app heap value is the Java heap in use at the time of recording. It is not total process RAM and does not include all native llama.cpp allocations. A future native metrics API should expose:
- Prompt tokens and generated tokens.
- Time to first token and total generation time.
- Actual tokens/second.
- Context capacity and tokens consumed.
- Native memory use, model load duration, and cancellation state.

## Document intelligence
Index events record document name, page count, extracted character count, chunk count and pages without selectable text. Search events record the query, result count, distinct source documents and matched page numbers. Passage questions record the source document and page.

This is evidence of retrieval activity, not proof that the model used the source correctly. The current feature does not yet calculate answer grounding or factual correctness automatically. User ratings provide manual evaluation.

## Testing checklist
1. Keep Development capture off and send a prompt: no full prompt/answer should be written to the development file.
2. Enable capture and ask a normal question: verify the exact question, answer, model filename and duration are present.
3. Search a PDF: verify the query, number of matches, document names and page numbers.
4. Ask about a search passage: verify the answer record identifies its document and page.
5. Rate the answer and verify the feedback event.
6. Export the JSONL file and open it in a text editor.
7. Turn capture off and confirm later prompts do not add full question/answer records.
8. Clear records and verify the view reports no development records.

## Known limitations
- No automatic redaction of private question/answer content. The explicit opt-in and warning are important.
- No automatic answer-quality scoring.
- No native tokens/second, exact context-token counts, time-to-first-token or native memory metrics yet.
- Voice recognition service diagnostics remain in the technical log only.
- Feedback ratings are associated with the most recently submitted interaction timestamp in this first version.


## EPUB document support (offline)
- EPUB files are read locally from the user-selected folder. No network access or cloud conversion is used.
- Pixel reads the EPUB container, package metadata, manifest and reading-order spine. It extracts XHTML chapter text in book order.
- Book title and author are reported during import. Search passages retain the chapter number; exported Markdown uses chapter headings.
- The original EPUB remains unchanged. Extracted passages use the existing Pixel SQLite library, importance levels and `Pixel Library/*.md` export.
- Initial limits: EPUB file up to 30 MB, up to 500 readable chapters, and up to 15 million extracted characters. The reader skips non-XHTML spine items and empty chapters.
- DRM-protected books, encrypted content, image-only pages and complex embedded media are not converted. DRM removal is not attempted.
- Indexing requires the local model to be unloaded to reduce memory pressure on the current handset.
