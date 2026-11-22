package com.paperwallah.dao;
import com.paperwallah.config.DatabaseManager;
import java.sql.*;
import java.time.Instant;
import java.util.*;
public class DuplicateDecisionDAO {
    private final DatabaseManager db;
    public DuplicateDecisionDAO(DatabaseManager db) { this.db = db; }
    public Map<String, String> all() throws SQLException {
        Map<String, String> m = new HashMap<>();
        try (Statement s = db.conn().createStatement(); ResultSet r = s.executeQuery("SELECT question_a,question_b,decision FROM duplicate_pairs")) { while (r.next()) m.put(r.getInt(1) + "-" + r.getInt(2), r.getString(3)); }
        return m;
    }
    public void set(int a, int b, String decision) throws SQLException {
        try (PreparedStatement p = db.conn().prepareStatement("INSERT INTO duplicate_pairs(question_a,question_b,decision,created_at) VALUES(?,?,?,?) ON CONFLICT(question_a,question_b) DO UPDATE SET decision=excluded.decision,created_at=excluded.created_at")) {
            p.setInt(1, Math.min(a, b)); p.setInt(2, Math.max(a, b)); p.setString(3, decision); p.setString(4, Instant.now().toString()); p.executeUpdate();
        }
    }
}
