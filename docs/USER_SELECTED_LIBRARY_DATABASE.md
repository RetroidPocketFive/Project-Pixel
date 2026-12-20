# User-selected Pixel Library database backup

## Current implementation

Pixel keeps its active SQLite working database in Android app-private storage. This is intentional: Android's Storage Access Framework exposes user-selected folders through document-provider URIs, not ordinary filesystem paths. Android's SQLiteOpenHelper cannot safely use an arbitrary SAF URI as its live database path.

The user can choose a separate local folder for a portable database backup. Pixel writes a consistent SQLite snapshot to:

`Pixel Library/Pixel_Master.db`

The snapshot is streamed to the destination after a SQLite WAL checkpoint and helper close. The live app database is reopened automatically on the next database operation. The backup includes the catalogue, extracted chunks, priorities, access statistics and extraction metadata.

This is a backup/export copy, not a live database. It is not automatically restored on a new installation or device in this first implementation. A future restore/import workflow must validate the database schema and integrity before replacing the active database.

## Document metadata

Schema version 3 adds:

- `extracted_at`: extraction timestamp in Unix milliseconds.
- `source_format`: PDF, EPUB or unknown.
- `source_uri`: original SAF document URI, when available.
- `title` and `author`: EPUB metadata when supplied.
- `extraction_version`: extraction pipeline version.

Existing version 2 documents are migrated. Their extraction date is populated from their existing import timestamp. Older documents use the `unknown` source format if it cannot be inferred.

## User workflow

1. Choose a source folder in Folder Access and grant read/write permission.
2. Choose a separate database backup folder in the Pixel Document Library section.
3. Index PDF or EPUB files as before.
4. Select **Save SQLite backup** to write the current library database snapshot to the chosen folder.
5. The existing Markdown exports remain available and separate from the SQLite backup.

## Safety and limitations

- The original PDF or EPUB is not modified.
- The active database remains app-private; the selected folder contains a portable snapshot.
- The backup is user-triggered in this version. Save a new snapshot after indexing or changing document priorities.
- The backup folder must be writable and have enough free space.
- The selected backup folder permission is persisted independently from the source-folder permission.
- This is not yet a multi-database Level 1/2/3 storage engine. Priority remains metadata in the current database. Separate local/cloud stores and automatic movement are future work.
- No automatic cloud upload, database restore, or device-to-device synchronisation is included.
