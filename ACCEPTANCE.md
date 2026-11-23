# Acceptance checklist (from the upgrade plan, Part 12)

| Criterion | Where it is met | Checked by |
|---|---|---|
| Fresh install creates a working SQLite database | `DatabaseManager`, `DatabaseMigrator` (schema versions 1-5), starter data via `LegacyMigrator` | `DatabaseTest.freshInstallGetsStarterData`, `schemaCreatedAndForeignKeysOn` |
| Old CSV/TXT/DAT data migrates without loss; originals stay | `LegacyMigrator` (backup copy, one transaction, report, verification) | `DatabaseTest.legacyFilesAreMigratedAndLeftUntouched` |
| All normal create/read/update/delete uses SQLite | DAOs + services; `Main` contains no SQL | all DAO tests |
| CSV import/export still works | `ImportExportService`, Database tab (preview, validation, duplicate handling) | `DatabaseTest.csvImportParsesValidatesAndFindsDuplicates` |
| No MySQL server or internet needed | SQLite file + local code only | - |
| Tags: question and answer both trigger rules, case-insensitive, whole words, phrases, manual tags kept, editable rules, re-tag | `TagMatcher`, `TaggingService`, Tags tab | `TaggingTest` |
| Related questions work offline, explain why, duplicates distinct from similar, add/replace from suggestions | `RelatedQuestionService`, `TextIndex`, Related panel | `RelatedQuestionTest` |
| Coverage, difficulty, Bloom and time analytics visible | Analysis tab, `PaperAnalyzer` | `PaperIntelligenceTest` |
| Constraint violations are explained; replacement never silently breaks strict rules; equivalent versions comparable | `ReplacementService`, Replace dialog, `PaperComparator`, `EquivalentVersionGenerator`, label warning when dragging into a "(N marks each)" section | `PaperIntelligenceTest`, `Phase5Test`, `AuditFixesTest` |
| PreparedStatement for data values | all DAOs (the only concatenated SQL is `VACUUM INTO 'path'` with the quotes escaped, and a fixed table name in `BackupService`) | code review |
| Multi-step writes use transactions | `DatabaseManager.tx` in every multi-step service call | `DatabaseTest.transactionRollsBack` |
| UI stays responsive during long tasks | startup/migration, CSV import saving, re-tagging, bank health, duplicate check and equivalent versions run on background tasks with progress | manual |
| Tests use temporary databases | every DB test uses `@TempDir` | all tests |
| Backup and restore are tested | `BackupService` | `Phase5Test.backupValidatesAndRestore...`, `badBackupsAreRejected...` |

## Known gaps (not built)
- Difficulty-aware generation with a generation report (plan 6.1); the existing strategies still report impossible constraints with an error message.
- Optional question fields: learning outcome, source reference, teacher notes.
- Related-questions "Practice sequence" mode and an undo for Hide.
- Adding a question to the paper from the Related panel puts it in the last section without a marks check.
- Version history is deleted together with its paper.
