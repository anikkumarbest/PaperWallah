package com.paperwallah.service;
import com.paperwallah.config.DatabaseManager;
import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
/** Safe backup and restore. A backup uses SQLite VACUUM INTO, which gives one consistent file even while WAL mode is on (the live -wal/-shm files are never copied by hand). */
public final class BackupService {
    private BackupService() {}
    public record Validation(boolean ok, String message, int schemaVersion, int topics, int questions, int papers) {}
    public static String timestamp() { return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")); }
    public static Path defaultBackupDir(DatabaseManager db) { return db.file().toAbsolutePath().getParent().resolve("backups"); }
    public static void backup(DatabaseManager db, Path target) throws SQLException {
        if (Files.exists(target)) throw new SQLException("Backup file already exists: " + target);
        try (Statement s = db.conn().createStatement()) { s.execute("VACUUM INTO '" + target.toAbsolutePath().toString().replace("'", "''") + "'"); }
    }
    /** Timestamped backup in the default backups folder. */
    public static Path backupNow(DatabaseManager db) throws SQLException, IOException {
        Path dir = defaultBackupDir(db); Files.createDirectories(dir); Path t = dir.resolve("PaperWallah-backup-" + timestamp() + ".db"); backup(db, t); return t;
    }
    private static int count(Connection c, String table) throws SQLException { try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT COUNT(*) FROM " + table)) { return r.getInt(1); } }
    /** Checks that a file is a healthy PaperWallah database that this version can open. Never modifies the file. */
    public static Validation validate(Path file) {
        if (!Files.isRegularFile(file)) return new Validation(false, "The file does not exist.", 0, 0, 0, 0);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath())) {
            try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("PRAGMA integrity_check")) { if (!r.next() || !"ok".equalsIgnoreCase(r.getString(1))) return new Validation(false, "The database failed its integrity check, so it is damaged.", 0, 0, 0, 0); }
            int tables; try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('schema_version','topics','questions','papers')")) { tables = r.getInt(1); }
            if (tables < 4) return new Validation(false, "This is not a PaperWallah database (required tables are missing).", 0, 0, 0, 0);
            int ver; try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT COALESCE(MAX(version),0) FROM schema_version")) { ver = r.getInt(1); }
            if (ver > DatabaseManager.latestSchemaVersion()) return new Validation(false, "This backup was made by a newer PaperWallah (schema " + ver + "). Update the application first.", ver, 0, 0, 0);
            return new Validation(true, "OK", ver, count(c, "topics"), count(c, "questions"), count(c, "papers"));
        } catch (SQLException e) { return new Validation(false, "This file is not a readable database: " + e.getMessage(), 0, 0, 0, 0); }
    }
    private static void clearLiveFiles(Path main) throws IOException { for (String suffix : new String[]{"-wal", "-shm"}) Files.deleteIfExists(Paths.get(main + suffix)); }
    /** Replaces ALL current data with the backup. A safety copy of the current database is made first; if anything fails the safety copy is put back. Returns the safety copy path. */
    public static Path restore(DatabaseManager db, Path backup) throws SQLException, IOException {
        Validation v = validate(backup); if (!v.ok()) throw new SQLException("This backup cannot be restored: " + v.message());
        Path main = db.file().toAbsolutePath(); if (Files.exists(main) && Files.isSameFile(main, backup.toAbsolutePath())) throw new SQLException("That file is the live database itself.");
        Path dir = defaultBackupDir(db); Files.createDirectories(dir); Path safety = dir.resolve("pre-restore-" + timestamp() + ".db"); backup(db, safety);
        db.close();
        try { clearLiveFiles(main); Files.copy(backup, main, StandardCopyOption.REPLACE_EXISTING); db.open(); }
        catch (IOException | SQLException e) {
            try { db.close(); clearLiveFiles(main); Files.copy(safety, main, StandardCopyOption.REPLACE_EXISTING); db.open(); } catch (Exception ex) { e.addSuppressed(ex); }
            throw e;
        }
        return safety;
    }
}
