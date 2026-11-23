package com.paperwallah.dao;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.model.*;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
/** question_usage: one row per question per paper marked as used. The paper id has no foreign key, so history survives deleting the paper. */
public class UsageDAO {
    private final DatabaseManager db;
    public UsageDAO(DatabaseManager db) { this.db = db; }
    public void replaceForPaper(int paperId, String title, LocalDate on, Collection<Integer> questionIds) throws SQLException {
        deleteForPaper(paperId);
        try (PreparedStatement p = db.conn().prepareStatement("INSERT INTO question_usage(question_id,paper_id,paper_title,used_on,created_at) VALUES(?,?,?,?,?)")) {
            for (int q : questionIds) { p.setInt(1, q); p.setInt(2, paperId); p.setString(3, title); p.setString(4, on.toString()); p.setString(5, Instant.now().toString()); p.addBatch(); } p.executeBatch();
        }
    }
    public void deleteForPaper(int paperId) throws SQLException { try (PreparedStatement p = db.conn().prepareStatement("DELETE FROM question_usage WHERE paper_id=?")) { p.setInt(1, paperId); p.executeUpdate(); } }
    public boolean paperMarked(int paperId) throws SQLException { try (PreparedStatement p = db.conn().prepareStatement("SELECT 1 FROM question_usage WHERE paper_id=? LIMIT 1")) { p.setInt(1, paperId); try (ResultSet r = p.executeQuery()) { return r.next(); } } }
    public List<UsageRecord> forQuestion(int qid) throws SQLException {
        List<UsageRecord> out = new ArrayList<>();
        try (PreparedStatement p = db.conn().prepareStatement("SELECT used_on,paper_id,paper_title FROM question_usage WHERE question_id=? ORDER BY used_on DESC, id DESC")) {
            p.setInt(1, qid); try (ResultSet r = p.executeQuery()) { while (r.next()) { int pid = r.getInt(2); out.add(new UsageRecord(LocalDate.parse(r.getString(1)), r.wasNull() ? null : pid, r.getString(3))); } }
        }
        return out;
    }
    public Map<Integer, UsageSummary> summaries() throws SQLException {
        Map<Integer, UsageSummary> m = new HashMap<>();
        try (Statement s = db.conn().createStatement(); ResultSet r = s.executeQuery("SELECT question_id,COUNT(*),MAX(used_on) FROM question_usage GROUP BY question_id")) { while (r.next()) m.put(r.getInt(1), new UsageSummary(r.getInt(2), LocalDate.parse(r.getString(3)))); }
        return m;
    }
    public Set<Integer> usedSince(LocalDate from) throws SQLException {
        Set<Integer> out = new HashSet<>();
        try (PreparedStatement p = db.conn().prepareStatement("SELECT DISTINCT question_id FROM question_usage WHERE used_on>=?")) { p.setString(1, from.toString()); try (ResultSet r = p.executeQuery()) { while (r.next()) out.add(r.getInt(1)); } }
        return out;
    }
}
