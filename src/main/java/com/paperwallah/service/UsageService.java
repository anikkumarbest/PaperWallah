package com.paperwallah.service;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.dao.*;
import com.paperwallah.model.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
/** Usage is recorded ONLY when the teacher marks a paper as used. Previewing or saving a draft never counts. */
public class UsageService {
    private final DatabaseManager db; private final UsageDAO ud; private final QuestionDAO qd;
    public UsageService(DatabaseManager db) { this.db = db; ud = new UsageDAO(db); qd = new QuestionDAO(db); }
    /** Replaces any earlier record for this paper, so marking again after edits stays accurate. Returns how many questions were recorded. */
    public int markUsed(Paper p, LocalDate on) throws SQLException {
        return db.tx(c -> {
            Set<Integer> valid = qd.ids(), ids = new LinkedHashSet<>();
            for (PaperQuestion q : p.getQuestions()) if (q.getOriginalQuestionId() != null && valid.contains(q.getOriginalQuestionId())) ids.add(q.getOriginalQuestionId());
            ud.replaceForPaper(p.getPaperId(), p.getTitle(), on, ids); return ids.size();
        });
    }
    public void unmark(int paperId) throws SQLException { ud.deleteForPaper(paperId); }
    public boolean isMarked(int paperId) throws SQLException { return ud.paperMarked(paperId); }
    public List<UsageRecord> history(int qid) throws SQLException { return ud.forQuestion(qid); }
    public Map<Integer, UsageSummary> summaries() throws SQLException { return ud.summaries(); }
    /** Questions used in the last `days` days (the Never Repeat cooldown). */
    public Set<Integer> recentlyUsed(int days, LocalDate today) throws SQLException { return ud.usedSince(today.minusDays(days)); }
}
