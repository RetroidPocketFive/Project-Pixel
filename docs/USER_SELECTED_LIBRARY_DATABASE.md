# Project Pixel — one selected storage folder

## User permission model

The user grants Pixel access to one parent folder, called `Pixel Folder`, using Android's Storage Access Framework. Pixel stores one persisted read/write tree permission and creates its managed folders beneath that root. There is no separate import-folder or database-backup-folder permission.

When the parent folder is selected, Pixel checks and creates this structure:

```text
Pixel Folder/
├── Debug/
│   ├── Diagnostics/
│   ├── Development Logs/
│   └── Error Reports/
├── Import/
│   ├── PDF/
│   ├── EPUB/
│   ├── Documents/
│   └── Processed/
├── SQLite Backup/
│   ├── Current/
│   ├── Previous/
│   └── Archive/
├── Extracted Data/
│   ├── Level 1 - Essential/
│   ├── Level 2 - Regular/
│   └── Level 3 - Archive/
├── Export/
└── Pixel/
    ├── Settings/
    └── Metadata/
```

The folders are created only after the user grants access. Pixel does not scan outside the selected tree. The import scanner reads files placed directly in `Import` or in its PDF, EPUB and Documents subfolders. It does not scan the Processed folder.

## What each folder stores

- `Debug/Diagnostics`: exported technical diagnostic log.
- `Debug/Development Logs`: exported opt-in development log. This can contain full questions and answers, so the user must choose to export it.
- `Debug/Error Reports`: reserved for future standalone error reports.
- `Import`: original source documents. Pixel reads them and does not modify or delete them.
- `SQLite Backup/Current`: latest master database and provider-specific dated backups.
- `SQLite Backup/Previous` and `Archive`: created for future backup retention and rotation.
- `Extracted Data/Level 1 - Essential`, `Level 2 - Regular`, `Level 3 - Archive`: readable Markdown exports, selected by each document's priority when exported.
- `Export`: reserved for user-requested output files.
- `Pixel/Settings` and `Pixel/Metadata`: reserved for portable configuration and library manifests.

## SQLite database

The active working SQLite database remains in Android app-private storage. Android's Storage Access Framework provides a document-provider URI, not a normal filesystem path. SQLite cannot safely use an arbitrary SAF folder URI as its live database path.

The user-selected folder receives portable SQLite snapshots under `SQLite Backup/Current`. A checkpoint is performed before the snapshot is copied. The writer streams to a unique temporary file first and does not delete the previous good master before the new file is complete. If the provider cannot safely rename files, Pixel keeps a uniquely named dated backup and leaves the existing master untouched.

The database includes the searchable document catalogue, extracted passages, priority, access statistics and extraction metadata. Schema version 3 adds extraction time, source format, original source URI, EPUB title/author and extraction pipeline version. Existing version 2 documents are migrated.

## Importance levels

- Level 1 — Essential.
- Level 2 — Regular.
- Level 3 — Archive.

Priority is stored in SQLite. When a document is exported as Markdown, Pixel writes it to the matching priority folder. Priority is not yet a separate database, and changing a priority does not automatically move existing Markdown files, archive the record, or upload it to cloud storage. Those require a later storage lifecycle feature.

## Restore

The user selects a database backup file and confirms before restore. Pixel copies it into private temporary storage and checks SQLite integrity, schema version, required tables and columns before replacing the active library. The current database is retained as a rollback file until installation succeeds.

Restore replaces only the document library. It does not restore GGUF models, chat history, app settings, development logs or Android folder permissions.

## Current limitations and handset testing

- Database backups are user-triggered, not automatic after every library change.
- Debug and development logs remain app-private while being generated. The user can explicitly copy/export them into the managed Debug folders.
- Source documents must be placed in Import or its supported subfolders. Pixel does not move or delete originals.
- Priority changes update the SQLite record, but do not yet relocate an existing Markdown export.
- Previous and Archive backup folders are created but automatic rotation is not implemented.
- Cloud backup, cross-device sync, OCR and automatic Level 3 archiving are not included.
- Physical handset testing is required for SAF folder creation, nested scanning, large database snapshots, low-storage failures and restore/rollback behaviour.
