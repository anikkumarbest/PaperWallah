package com.paperwallah.service;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.dao.*;
import com.paperwallah.model.*;
import java.sql.SQLException;
import java.util.*;
/** Reads everything from the database on the calling thread; the heavy maths can then run on a worker thread with no database access. */
public class BankHealthService {
    private final DatabaseManager db; private final TopicDAO topics; private final QuestionTagDAO qtd; private final DuplicateDecisionDAO dups; private final PaperIntelligenceService intel;
    public BankHealthService(DatabaseManager db, PaperIntelligenceService intel) { this.db = db; this.intel = intel; topics = new TopicDAO(db); qtd = new QuestionTagDAO(db); dups = new DuplicateDecisionDAO(db); }
    public record Prepared(Set<String> syllabus, Map<Integer, Set<String>> tags, Map<String, String> decisions, AnalysisSettings targets, BankHealthCalculator.Settings settings) {}
    public Prepared prepare() throws SQLException { return new Prepared(topics.syllabus(), qtd.allNames(), dups.all(), intel.settings(), settings()); }
    public BankHealthCalculator.Report compute(List<Question> bankCopy, Prepared p) {
        return BankHealthCalculator.compute(bankCopy, p.syllabus(), p.tags(), BankHealthCalculator.duplicateIds(bankCopy, p.tags(), p.decisions()), p.targets(), p.settings());
    }
    public BankHealthCalculator.Settings settings() throws SQLException {
        try { String[] s = db.setting("health_settings", "").split(","); if (s.length == 7) { double[] w = new double[6]; for (int i = 0; i < 6; i++) w[i] = Double.parseDouble(s[i]); return new BankHealthCalculator.Settings(w, Integer.parseInt(s[6])); } } catch (NumberFormatException e) { /* defaults */ }
        return BankHealthCalculator.Settings.defaults();
    }
    public void setSettings(BankHealthCalculator.Settings s) throws SQLException {
        StringBuilder sb = new StringBuilder(); for (double w : s.weights()) sb.append(w).append(','); db.setSetting("health_settings", sb.append(s.targetPerTopic()).toString());
    }
}
