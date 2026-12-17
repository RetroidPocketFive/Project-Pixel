# Local PDF Reading and Search

## First implementation

- Pixel can index PDF files that are direct children of the one folder selected by the user.
- PDF extraction runs on the Android device. The PDF is copied to a temporary app cache file, extracted, and deleted after processing.
- Extracted text is stored in Pixel's app-private SQLite database. The original PDF is not retained by this feature.
- Text is extracted one page at a time. Search results retain the source file name and page number.
- Page text is split into overlapping sections so a relevant passage can be retrieved without sending the whole document to the language model.
- Search is local SQLite substring search. Every search term must occur in the same section. Search is limited to six terms and returns at most 30 results.
- The model receives one short selected passage when the user asks a question. Previous conversation history is excluded for this request to reduce context use.

## Current limits

- Maximum PDF size: 40 MB.
- Maximum PDF length: 250 pages.
- The user must select a folder and choose **Index PDF** beside a PDF.
- The selected folder listing is limited to 100 direct child files. Subfolders are not scanned.
- The first version extracts selectable text only.
- Scanned PDFs and image-only pages need OCR. They are reported as having no selectable text and are not indexed.
- Tables and complex page layouts may extract in a different order from the visual PDF.
- Password-protected, damaged, unusually complex, or unsupported PDFs can fail extraction.
- The user must unload the local language model before indexing a PDF. This reduces memory pressure on the current 4 GB physical-RAM phone.
- The local model must be loaded before Pixel can answer questions about search results.

## Storage and privacy

- No network permission or cloud processing is added.
- The temporary PDF copy is deleted after extraction.
- Extracted text stays in app-private storage in `pixel_documents.db`.
- The current implementation does not yet include a document delete/manage screen. Clearing app data removes this index.
- Debug logs record event names and counts only. They do not record PDF text or search query contents.

## Library

PDF text extraction uses **PdfBox-Android 2.0.27.0**, an Android port of Apache PDFBox. The project README identifies the library as Apache License 2.0 and documents Android initialization with `PDFBoxResourceLoader.init(...)`.

Source: https://github.com/TomRoush/PdfBox-Android

## Next improvements

1. Add document management and remove/re-index actions.
2. Add OCR for scanned pages, with explicit offline model availability checks.
3. Improve ranking and phrase search, then add document-level filters.
4. Add DOCX, EPUB, XLSX and PPTX readers as separate format handlers.
5. Add a token-budgeted retrieval step based on the actual model tokenizer.


## Document library and priority metadata

The SQLite document catalogue now stores:
- Stable document ID, name, page count and import time.
- User-controlled priority: 1 (Essential), 2 (Regular), or 3 (Archive).
- Search access count and last-accessed time.

Priority is metadata only in this stage. Setting a document to Archive does not upload, move or delete its text. Search checks higher-priority documents first. The catalogue can be listed without loading all extracted passages into memory.

Schema version 2 adds these fields through a database migration. Existing version 1 document indexes retain their extracted text and receive the default priority 2.

The active SQLite database remains in Android app-private storage. Do not place the live database file in a cloud-synchronised folder. A future backup layer should create a consistent snapshot and write it to a user-selected destination. Cloud archiving should only evict local passages after the remote copy has been verified.

The first version still has no automatic priority changes, cloud upload, background indexing, or safe local eviction. Those require separate implementation and tests.
