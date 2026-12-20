# User-selected Pixel Library database and backup

## Active database and selected storage

Pixel keeps its active SQLite working database in Android app-private storage. This is intentional: Android's Storage Access Framework exposes selected folders through document-provider URIs, not ordinary filesystem paths. SQLite cannot safely use an arbitrary SAF folder URI as its live database path.

The user selects a separate local folder for portable backups. Pixel creates a `Pixel Library` subfolder and writes a SQLite snapshot. The preferred filename is:

`Pixel Library/Pixel_Master.db`

Pixel streams the database to a uniquely named temporary/dated file first. It does not delete the previous good backup before the new snapshot has been written. Where the document provider supports safe rename, Pixel retains the previous master as a dated previous backup and promotes the new snapshot. If rename is not supported, Pixel leaves the new snapshot under a unique `Pixel_Master_<timestamp>.db` name and leaves the existing master untouched.

The snapshot includes the catalogue, extracted passages, priorities, access statistics and extraction metadata. A WAL checkpoint is performed before the active database is closed and copied.

## Restore

The user can choose a SQLite backup file and must confirm before restore. Pixel copies the selected file to a temporary file in private storage, then checks:

- SQLite integrity check returns `ok`.
- Database schema version matches the app's supported version.
- Required Pixel Library tables and columns exist.

Only after validation does Pixel close the working database and replace it. The current database is retained as a rollback file until the replacement is installed. If validation or replacement fails, Pixel reports the failure and attempts to preserve or restore the existing database.

Restore replaces only the document library database. It does not restore GGUF models, chat history, development logs, app settings or Android folder permissions. Re-select source folders after reinstall or on another device if Android has not retained their permissions.

## Document metadata and importance

Schema version 3 adds:

- `extracted_at`: extraction timestamp in Unix milliseconds.
- `source_format`: PDF, EPUB or unknown.
- `source_uri`: original SAF document URI, when available.
- `title` and `author`: EPUB metadata when supplied.
- `extraction_version`: extraction pipeline version.

Existing version 2 documents are migrated. Their extraction date is populated from their existing import timestamp. Priority remains stored per document:

- Level 1 — Essential.
- Level 2 — Regular.
- Level 3 — Archive.

At this stage, priority is metadata in one database. It does not automatically move data between folders, separate databases or cloud storage. That requires a later storage policy and cloud-provider integration.

## User workflow

1. Choose a source folder in Folder Access and grant read/write permission.
2. Choose a separate database backup folder in the Pixel Document Library section.
3. Index PDF or EPUB files as before.
4. Save a SQLite backup after indexing or changing priorities.
5. Use **Restore database backup** to select a previous `.db` backup. Confirm only when ready to replace the current library.

Markdown exports remain separate readable copies. Original PDF and EPUB files are not modified.

## Limits and handset tests

- Backup is user-triggered, not automatic after every database change.
- The active database remains app-private; the selected folder contains a portable snapshot.
- The destination must be writable and have enough free space.
- Android document providers differ. Some do not support file rename; Pixel keeps a uniquely named dated backup in that case.
- A backup made with a different schema version is rejected rather than silently migrated during restore.
- Cloud upload, multiple device sync, automatic Level 3 archiving and OCR are not included.
- Physical handset testing is required for SAF provider behaviour, large database files, low-storage failures and restore/rollback behaviour.
