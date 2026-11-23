package com.paperwallah.service;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.dao.*;
import com.paperwallah.model.*;
import java.sql.SQLException;
import java.util.*;
/** Database glue for the Paper Intelligence screen: syllabus, targets, duplicate decisions. The maths lives in PaperAnalyzer and PaperComparator. */
public class PaperIntelligenceService {
    private final DatabaseManager db; private final TopicDAO topics; private final QuestionTagDAO qtd; private final DuplicateDecisionDAO dups;
    public PaperIntelligenceService(DatabaseManager db) { this.db = db; topics = new TopicDAO(db); qtd = new QuestionTagDAO(db); dups = new DuplicateDecisionDAO(db); }
    public AnalysisSettings settings() throws SQLException {
        try { String[] p = db.setting("analysis_settings", "").split(","); if (p.length == 5) return new AnalysisSettings(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4])); }
        catch (NumberFormatException e) { /* defaults */ }
        return AnalysisSettings.defaults();
    }
    public void setSettings(AnalysisSettings s) throws SQLException { db.setSetting("analysis_settings", s.easy() + "," + s.medium() + "," + s.hard() + "," + s.tolerance() + "," + s.excessPercent()); }
    public Set<String> syllabus() throws SQLException { return topics.syllabus(); }
    public void setSyllabus(Set<String> names) throws SQLException { db.tx(c -> { topics.setSyllabus(names); return null; }); }
    public PaperAnalysis analyze(Paper p) throws SQLException { return PaperAnalyzer.analyze(p, settings(), syllabus(), qtd.allNames(), dups.all()); }
    public PaperComparator.Comparison compare(Paper a, Paper b) throws SQLException { return PaperComparator.compare(analyze(a), analyze(b), settings().tolerance()); }
    public record DupInputs(Map<Integer, Set<String>> tags, Map<String, String> decisions) {}
    /** Reads what the duplicate check needs; the check itself (detectBank) needs no database and can run on a worker thread. */
    public DupInputs dupInputs() throws SQLException { return new DupInputs(qtd.allNames(), dups.all()); }
    public static List<SimilarPair> detectBank(List<Question> bank, DupInputs in, int limit) {
        List<SimilarityDetector.Item> items = new ArrayList<>();
        for (Question q : bank) items.add(new SimilarityDetector.Item("#" + q.getQuestionId(), q.getQuestionId(), q.getQuestionContent(), q.getAnswerContent(), q.getTopic()));
        return SimilarityDetector.detect(items, in.tags(), in.decisions(), limit);
    }
    public List<SimilarPair> findBankDuplicates(List<Question> bank, int limit) throws SQLException {
        List<SimilarityDetector.Item> items = new ArrayList<>();
        for (Question q : bank) items.add(new SimilarityDetector.Item("#" + q.getQuestionId(), q.getQuestionId(), q.getQuestionContent(), q.getAnswerContent(), q.getTopic()));
        return SimilarityDetector.detect(items, qtd.allNames(), dups.all(), limit);
    }
    public void decide(int a, int b, String decision) throws SQLException { dups.set(a, b, decision); }
}
