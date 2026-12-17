# Pixel Library export and local question answering

## Current behaviour

PDF extraction and keyword search use the private SQLite database `pixel_documents.db`. This is Pixel's fast working index. The original PDF is not changed.

## Selected-folder export

The folder picker now requests read and write access for the selected folder. After a PDF is indexed, Pixel writes a portable Markdown copy to:

`<selected folder>/Pixel Library/<document name>.md`

The Markdown copy contains extracted text grouped by original page number. Pixel can also export an existing library entry again with its Export action. If Android only grants read access, or the provider does not support creating files, the database copy remains available and Pixel reports that the folder export failed. Re-select the folder and grant editing access to enable export.

The original PDF remains untouched. The private SQLite database remains the searchable working index; the Markdown copy is a portable export, not a replacement database or cloud backup.

## Asking questions

Pixel must have a GGUF model loaded successfully through llama.cpp before it can answer questions. Keyword search does not require the model. If the model is not loaded, Pixel now explains that requirement instead of returning a Fake AI placeholder as if it were a real answer.

For a search result, enter a question and select **Ask Pixel about this passage**. Pixel sends the question and the selected passage, including its document name and page number, to the loaded on-device model. It is instructed to use only that passage and to say when the passage does not contain the answer.

## Permissions and limitations

- Android Storage Access Framework access is limited to the folder the user selects.
- Re-select the folder after this update so Android can grant both read and write access. Existing saved read-only grants do not automatically become writable.
- Some storage providers may not support creating a subfolder or Markdown file. Pixel reports this without deleting the internal index.
- This is a passage-based question-answering first step, not full multi-document retrieval or OCR.
- The model's answer quality depends on the loaded GGUF model and its context limit.
