package com.paperwallah.dao;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.model.*;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
/** Immutable snapshots of a paper. Rows are only ever inserted, never updated. */
public class PaperVersionDAO {
    private final DatabaseManager db;
    public PaperVersionDAO(DatabaseManager db) { this.db = db; }
    private static String nz(String s) { return s == null ? "" : s; }
    /** Call inside a transaction. Returns the new version number. */
    public int insert(Paper p, String summary) throws SQLException {
        Connection c = db.conn(); int no;
        try (PreparedStatement s = c.prepareStatement("SELECT COALESCE(MAX(version_no),0)+1 FROM paper_versions WHERE paper_id=?")) { s.setInt(1, p.getPaperId()); try (ResultSet r = s.executeQuery()) { no = r.getInt(1); } }
        int vid;
        try (PreparedStatement s = c.prepareStatement("INSERT INTO paper_versions(paper_id,version_no,created_at,summary,title,subject,college,instructions,generation_mode,duration_text,total_marks,section_list) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            s.setInt(1, p.getPaperId()); s.setInt(2, no); s.setString(3, java.time.LocalDateTime.now().withNano(0).toString()); s.setString(4, summary); s.setString(5, p.getTitle()); s.setString(6, p.getSubject()); s.setString(7, p.getCollege());
            s.setString(8, p.getInstructions()); s.setString(9, p.getGenerationMode()); s.setString(10, p.getDuration()); s.setDouble(11, p.getTotalMarks()); s.setString(12, String.join(PaperDAO.SEP, p.getSections())); s.executeUpdate();
            try (ResultSet k = s.getGeneratedKeys()) { k.next(); vid = k.getInt(1); }
        }
        try (PreparedStatement s = c.prepareStatement("INSERT INTO paper_version_questions(version_id,position,question_id,section_name,question_text,answer_text,marks,difficulty,topic,images,estimated_minutes,bloom) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)")) {
            int pos = 0;
            for (PaperQuestion q : p.getQuestions()) {
                s.setInt(1, vid); s.setInt(2, pos++); if (q.getOriginalQuestionId() == null) s.setNull(3, Types.INTEGER); else s.setInt(3, q.getOriginalQuestionId());
                s.setString(4, q.getSectionName()); s.setString(5, q.getQuestionContent()); s.setString(6, q.getAnswerContent()); s.setDouble(7, q.getMarks()); s.setString(8, q.getDifficulty().name()); s.setString(9, q.getTopic());
                s.setString(10, String.join("|", q.getImagePaths())); if (q.getEstimatedMinutes() == null) s.setNull(11, Types.REAL); else s.setDouble(11, q.getEstimatedMinutes()); s.setString(12, q.getBloom().name()); s.addBatch();
            }
            s.executeBatch();
        }
        return no;
    }
    public List<PaperVersionInfo> list(int paperId) throws SQLException {
        List<PaperVersionInfo> out = new ArrayList<>();
        try (PreparedStatement s = db.conn().prepareStatement("SELECT v.id,v.paper_id,v.version_no,v.created_at,v.summary,v.total_marks,(SELECT COUNT(*) FROM paper_version_questions q WHERE q.version_id=v.id) FROM paper_versions v WHERE v.paper_id=? ORDER BY v.version_no DESC")) {
            s.setInt(1, paperId); try (ResultSet r = s.executeQuery()) { while (r.next()) out.add(new PaperVersionInfo(r.getInt(1), r.getInt(2), r.getInt(3), r.getString(4), nz(r.getString(5)), r.getDouble(6), r.getInt(7))); }
        }
        return out;
    }
    public PaperVersionInfo info(int versionId) throws SQLException {
        try (PreparedStatement s = db.conn().prepareStatement("SELECT v.id,v.paper_id,v.version_no,v.created_at,v.summary,v.total_marks,0 FROM paper_versions v WHERE v.id=?")) {
            s.setInt(1, versionId); try (ResultSet r = s.executeQuery()) { return r.next() ? new PaperVersionInfo(r.getInt(1), r.getInt(2), r.getInt(3), r.getString(4), nz(r.getString(5)), r.getDouble(6), 0) : null; }
        }
    }
    public Integer latestId(int paperId) throws SQLException {
        try (PreparedStatement s = db.conn().prepareStatement("SELECT id FROM paper_versions WHERE paper_id=? ORDER BY version_no DESC LIMIT 1")) { s.setInt(1, paperId); try (ResultSet r = s.executeQuery()) { return r.next() ? r.getInt(1) : null; } }
    }
    public Paper load(int versionId) throws SQLException {
        Connection c = db.conn(); Paper p;
        try (PreparedStatement s = c.prepareStatement("SELECT paper_id,created_at,title,subject,college,instructions,generation_mode,duration_text,section_list FROM paper_versions WHERE id=?")) {
            s.setInt(1, versionId); try (ResultSet r = s.executeQuery()) {
                if (!r.next()) throw new SQLException("Version not found.");
                List<PaperQuestion> qs = new ArrayList<>();
                try (PreparedStatement q = c.prepareStatement("SELECT question_id,section_name,question_text,answer_text,marks,difficulty,topic,images,estimated_minutes,bloom FROM paper_version_questions WHERE version_id=? ORDER BY position")) {
                    q.setInt(1, versionId); try (ResultSet qr = q.executeQuery()) {
                        while (qr.next()) {
                            PaperQuestion pq = new PaperQuestion(qr.getString(3), nz(qr.getString(4)), (int) Math.round(qr.getDouble(5)), nz(qr.getString(7)), Difficulty.valueOf(qr.getString(6)), nz(qr.getString(2)));
                            int oid = qr.getInt(1); if (!qr.wasNull()) pq.setOriginalQuestionId(oid);
                            String im = qr.getString(8); if (!nz(im).isEmpty()) for (String x : im.split("\\|")) if (!x.isBlank()) pq.getImagePaths().add(x);
                            double em = qr.getDouble(9); if (!qr.wasNull()) pq.setEstimatedMinutes(em); pq.setBloom(Bloom.fromDb(qr.getString(10))); qs.add(pq);
                        }
                    }
                }
                p = new Paper(r.getInt(1), nz(r.getString(3)), nz(r.getString(4)), nz(r.getString(7)), qs); p.setCollege(nz(r.getString(5))); p.setInstructions(nz(r.getString(6))); p.setDuration(nz(r.getString(8)));
                String sl = r.getString(9); if (sl != null && !sl.isEmpty()) p.setSections(Arrays.asList(sl.split(java.util.regex.Pattern.quote(PaperDAO.SEP), -1)));
                try { p.setCreationDate(LocalDate.parse(r.getString(2).substring(0, 10))); } catch (RuntimeException e) { /* keep default */ }
            }
        }
        return p;
    }
}
