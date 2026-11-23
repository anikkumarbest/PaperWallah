package com.paperwallah.service;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.dao.*;
import com.paperwallah.model.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
public class PaperVersionService {
    private final DatabaseManager db; private final PaperVersionDAO vd; private final PaperDAO pd; private final QuestionDAO qd;
    public PaperVersionService(DatabaseManager db) { this.db = db; vd = new PaperVersionDAO(db); pd = new PaperDAO(db); qd = new QuestionDAO(db); }
    /** Creates a new snapshot only when something changed since the latest one. Returns a message for the teacher. */
    public String recordIfChanged(Paper p) throws SQLException {
        return db.tx(c -> {
            Integer last = vd.latestId(p.getPaperId());
            if (last == null) return "Version " + vd.insert(p, "Initial version") + " created (initial version).";
            String sum = VersionSummarizer.summarize(vd.load(last), p);
            return sum == null ? "No changes since the latest version, so no new version was created." : "Version " + vd.insert(p, sum) + " created: " + sum;
        });
    }
    public List<PaperVersionInfo> versions(int paperId) throws SQLException { return vd.list(paperId); }
    public Paper load(int versionId) throws SQLException { return vd.load(versionId); }
    public String changes(int olderVersionId, int newerVersionId) throws SQLException { String s = VersionSummarizer.summarize(vd.load(olderVersionId), vd.load(newerVersionId)); return s == null ? "No differences." : s; }
    /** Makes an old version the live paper again by creating a NEW version. Older snapshots are never changed. */
    public Paper restore(int paperId, int versionId) throws SQLException {
        return db.tx(c -> {
            Paper v = vd.load(versionId); PaperVersionInfo info = vd.info(versionId);
            try (PreparedStatement s = c.prepareStatement("SELECT created_at FROM papers WHERE id=?")) { s.setInt(1, paperId); try (ResultSet r = s.executeQuery()) { if (r.next()) v.setCreationDate(LocalDate.parse(r.getString(1))); } } catch (RuntimeException e) { /* keep */ }
            v.setPaperId(paperId); pd.save(v, qd.ids()); vd.insert(v, "Restored from version " + info.versionNo()); return v;
        });
    }
}
