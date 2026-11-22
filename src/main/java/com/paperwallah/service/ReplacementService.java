package com.paperwallah.service;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.model.*;
import java.sql.SQLException;
import java.util.*;
/** Rules for replacing a paper question. A question already in the paper is never offered. Strict = every ticked rule must hold; flexible = rule breaks are shown and ranked. */
public final class ReplacementService {
    private ReplacementService() {}
    public record Constraints(boolean keepMarks, boolean keepTopic, boolean keepDifficulty, boolean keepBloom, boolean strict) {
        public static Constraints defaults() { return new Constraints(true, false, false, false, false); }
    }
    public record Candidate(Question question, List<String> unmet) {}
    public static List<String> unmet(PaperQuestion old, Question c, Constraints k) {
        List<String> u = new ArrayList<>();
        if (k.keepMarks() && c.getMarks() != old.getMarks()) u.add("marks differ (" + old.getMarks() + " to " + c.getMarks() + ")");
        if (k.keepTopic() && !Objects.equals(c.getTopic(), old.getTopic())) u.add("topic differs");
        if (k.keepDifficulty() && c.getDifficulty() != old.getDifficulty()) u.add("difficulty differs (" + old.getDifficulty() + " to " + c.getDifficulty() + ")");
        if (k.keepBloom() && old.getBloom() != Bloom.UNKNOWN && c.getBloom() != old.getBloom()) u.add("Bloom level differs");
        return u;
    }
    public static List<Candidate> candidates(PaperQuestion old, Collection<Question> bank, Set<Integer> inPaper, Constraints k) {
        List<Candidate> out = new ArrayList<>();
        for (Question q : bank) {
            if (inPaper.contains(q.getQuestionId()) || (old.getOriginalQuestionId() != null && old.getOriginalQuestionId() == q.getQuestionId())) continue;
            List<String> u = unmet(old, q, k); if (k.strict() && !u.isEmpty()) continue; out.add(new Candidate(q, u));
        }
        out.sort((x, y) -> { int c = Integer.compare(x.unmet().size(), y.unmet().size()); return c != 0 ? c : Integer.compare(x.question().getQuestionId(), y.question().getQuestionId()); });
        return out;
    }
    public static Constraints load(DatabaseManager db) {
        try { String[] p = db.setting("replace_constraints", "").split(","); if (p.length == 5) return new Constraints(p[0].equals("1"), p[1].equals("1"), p[2].equals("1"), p[3].equals("1"), p[4].equals("1")); } catch (SQLException e) { /* defaults */ }
        return Constraints.defaults();
    }
    public static void save(DatabaseManager db, Constraints k) throws SQLException {
        db.setSetting("replace_constraints", (k.keepMarks() ? "1" : "0") + "," + (k.keepTopic() ? "1" : "0") + "," + (k.keepDifficulty() ? "1" : "0") + "," + (k.keepBloom() ? "1" : "0") + "," + (k.strict() ? "1" : "0"));
    }
}
