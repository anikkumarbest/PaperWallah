package com.paperwallah;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.model.*;
import com.paperwallah.service.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
class PaperIntelligenceTest {
    @TempDir Path tmp;
    static PaperQuestion pq(String text, int marks, String topic, Difficulty d) { return new PaperQuestion(text, "ans", marks, topic, d, "Section A"); }
    static Paper paper(PaperQuestion... qs) { return new Paper(1, "T", "S", "Marks-based", new ArrayList<>(List.of(qs))); }
    static PaperAnalysis an(Paper p, Collection<String> syl) { return PaperAnalyzer.analyze(p, AnalysisSettings.defaults(), syl, Map.of(), Map.of()); }

    @Test void coverageIsRepresentedOverSyllabusTopics() {
        PaperAnalysis a = an(paper(pq("q1 alpha", 2, "A", Difficulty.EASY), pq("q2 beta", 3, "B", Difficulty.EASY)), List.of("A", "B", "C", "D"));
        assertEquals(2, a.coveredCount()); assertEquals(50.0, a.coveragePercent(), 0.001); assertEquals(List.of("C", "D"), a.uncovered()); assertEquals(2, a.topicMarks().get("A")); assertEquals(3, a.topicMarks().get("B"));
    }
    @Test void topicsOutsideSyllabusAndExcessiveTopicsAreFlagged() {
        PaperAnalysis a = an(paper(pq("one", 8, "A", Difficulty.MEDIUM), pq("two", 2, "X", Difficulty.MEDIUM)), List.of("A", "B"));
        assertEquals(List.of("X"), a.outsideSyllabus()); assertTrue(a.excessTopics().contains("A")); assertFalse(a.excessTopics().contains("X"));
    }
    @Test void difficultyPercentagesUseMarksAndCountsSeparately() {
        PaperAnalysis a = an(paper(pq("e", 2, "A", Difficulty.EASY), pq("m", 3, "A", Difficulty.MEDIUM), pq("h", 5, "A", Difficulty.HARD)), List.of("A"));
        assertEquals(20.0, a.diffMarkPercent()[0], 0.001); assertEquals(30.0, a.diffMarkPercent()[1], 0.001); assertEquals(50.0, a.diffMarkPercent()[2], 0.001);
        assertEquals(33.33, a.diffCountPercent()[0], 0.01);
        assertTrue(a.warnings().stream().anyMatch(w -> w.startsWith("Hard"))); assertTrue(a.warnings().stream().anyMatch(w -> w.startsWith("Medium"))); assertFalse(a.warnings().stream().anyMatch(w -> w.startsWith("Easy")));
    }
    @Test void wideToleranceSilencesDifficultyWarnings() {
        Paper p = paper(pq("e", 2, "A", Difficulty.EASY), pq("h", 8, "A", Difficulty.HARD));
        PaperAnalysis a = PaperAnalyzer.analyze(p, new AnalysisSettings(30, 50, 20, 100, 100), List.of("A"), Map.of(), Map.of());
        assertTrue(a.warnings().stream().noneMatch(w -> w.contains("% of the marks; target")));
    }
    @Test void timeEstimateIsARuleOfThumbWithManualOverride() {
        assertEquals(3.0, TimeEstimator.suggest(2, Difficulty.MEDIUM)); assertEquals(1.0, TimeEstimator.suggest(1, Difficulty.EASY)); assertEquals(10.0, TimeEstimator.suggest(5, Difficulty.HARD));
        assertEquals(7.0, TimeEstimator.effective(2, Difficulty.MEDIUM, 7.0)); assertEquals(3.0, TimeEstimator.effective(2, Difficulty.MEDIUM, null)); assertEquals(3.0, TimeEstimator.effective(2, Difficulty.MEDIUM, 0.0));
        PaperQuestion manual = pq("a", 2, "A", Difficulty.MEDIUM); manual.setEstimatedMinutes(10.0);
        PaperAnalysis a = an(paper(manual, pq("b", 2, "A", Difficulty.MEDIUM)), List.of("A")); assertEquals(13.0, a.estimatedMinutes(), 0.001); assertEquals(1, a.manualMinutesCount());
    }
    @Test void timeIsComparedWithTheExamDuration() {
        Paper p = paper(pq("x", 10, "A", Difficulty.MEDIUM)); p.setDuration("10 minutes");
        assertTrue(an(p, List.of("A")).warnings().stream().anyMatch(w -> w.contains("more than the 10 min")));
        p.setDuration("1 hour"); assertTrue(an(p, List.of("A")).warnings().stream().noneMatch(w -> w.contains("more than")));
        p.setDuration(""); assertTrue(an(p, List.of("A")).warnings().stream().anyMatch(w -> w.contains("No readable exam duration")));
    }
    @Test void durationParserUnderstandsCommonForms() {
        assertEquals(180, DurationParser.minutes("3 Hours")); assertEquals(90, DurationParser.minutes("90 min")); assertEquals(90, DurationParser.minutes("1.5 hrs"));
        assertEquals(150, DurationParser.minutes("2h 30m")); assertEquals(45, DurationParser.minutes("45")); assertNull(DurationParser.minutes("abc")); assertNull(DurationParser.minutes(""));
    }
    @Test void duplicateDetectionFindsExactSimilarAndRepeatedQuestions() {
        PaperAnalysis a = an(paper(pq("What is a stack?", 2, "A", Difficulty.EASY), pq("what IS a  stack", 2, "A", Difficulty.EASY), pq("Describe queue enqueue dequeue operations with code", 3, "A", Difficulty.EASY), pq("Describe queue enqueue dequeue operation with code", 3, "A", Difficulty.EASY), pq("Unrelated topic about threads", 3, "A", Difficulty.EASY)), List.of("A"));
        assertEquals(2, a.similar().size()); assertEquals("EXACT", a.similar().get(0).level()); assertEquals("VERY_SIMILAR", a.similar().get(1).level());
        PaperQuestion x = pq("Same bank question", 2, "A", Difficulty.EASY), y = pq("Same bank question", 2, "A", Difficulty.EASY); x.setOriginalQuestionId(7); y.setOriginalQuestionId(7);
        assertTrue(an(paper(x, y), List.of("A")).similar().get(0).reason().contains("used twice"));
    }
    @Test void teacherDecisionsSilenceOrConfirmWarnings() {
        List<SimilarityDetector.Item> items = List.of(new SimilarityDetector.Item("#1", 1, "What is a stack?", "x", "A"), new SimilarityDetector.Item("#2", 2, "what is a stack", "x", "A"));
        assertEquals(1, SimilarityDetector.detect(items, Map.of(), Map.of(), 10).size());
        assertTrue(SimilarityDetector.detect(items, Map.of(), Map.of("1-2", "NOT_RELATED"), 10).isEmpty()); assertTrue(SimilarityDetector.detect(items, Map.of(), Map.of("1-2", "RELATED_DISTINCT"), 10).isEmpty());
        assertEquals("CONFIRMED", SimilarityDetector.detect(items, Map.of(), Map.of("1-2", "DUPLICATE"), 10).get(0).level());
    }
    @Test void equivalenceComparisonNeverClaimsPerfectEquivalence() {
        Paper p1 = paper(pq("a1", 5, "A", Difficulty.EASY), pq("b1", 5, "B", Difficulty.MEDIUM)), p2 = paper(pq("a2", 5, "A", Difficulty.EASY), pq("b2", 5, "B", Difficulty.MEDIUM));
        PaperComparator.Comparison same = PaperComparator.compare(an(p1, List.of("A", "B")), an(p2, List.of("A", "B")), 10);
        assertEquals(7, same.within()); assertTrue(same.summary().contains("does not prove"));
        Paper p3 = paper(pq("c", 10, "C", Difficulty.HARD)); PaperComparator.Comparison diff = PaperComparator.compare(an(p1, List.of("A", "B")), an(p3, List.of("A", "B")), 10);
        assertTrue(diff.within() < 7); assertTrue(diff.toText().contains("[DIFFERS]  Topic-wise marks"));
    }
    @Test void replacementConstraintsStrictAndFlexible() {
        PaperQuestion old = pq("old", 3, "T1", Difficulty.MEDIUM); old.setOriginalQuestionId(1);
        List<Question> bank = List.of(new Question(1, "q1", "a", 3, Difficulty.MEDIUM, "T1"), new Question(2, "q2", "a", 3, Difficulty.MEDIUM, "T2"), new Question(3, "q3", "a", 5, Difficulty.MEDIUM, "T1"), new Question(4, "q4", "a", 3, Difficulty.MEDIUM, "T1"), new Question(9, "q9", "a", 3, Difficulty.MEDIUM, "T1"));
        Set<Integer> inPaper = Set.of(1, 9);
        List<ReplacementService.Candidate> strictMarks = ReplacementService.candidates(old, bank, inPaper, new ReplacementService.Constraints(true, false, false, false, true));
        assertEquals(List.of(2, 4), strictMarks.stream().map(c -> c.question().getQuestionId()).toList());
        List<ReplacementService.Candidate> strictBoth = ReplacementService.candidates(old, bank, inPaper, new ReplacementService.Constraints(true, true, false, false, true));
        assertEquals(List.of(4), strictBoth.stream().map(c -> c.question().getQuestionId()).toList());
        List<ReplacementService.Candidate> flex = ReplacementService.candidates(old, bank, inPaper, new ReplacementService.Constraints(true, true, false, false, false));
        assertEquals(4, flex.get(0).question().getQuestionId()); assertTrue(flex.get(0).unmet().isEmpty()); assertTrue(flex.stream().noneMatch(c -> c.question().getQuestionId() == 9 || c.question().getQuestionId() == 1));
        assertTrue(flex.stream().filter(c -> c.question().getQuestionId() == 3).findFirst().get().unmet().get(0).contains("marks differ"));
    }
    @Test void bloomSuggesterIsOnlyAHint() {
        assertEquals(Bloom.UNDERSTAND, BloomSuggester.suggest("Explain polymorphism").level()); assertEquals(Bloom.APPLY, BloomSuggester.suggest("Write a program to sort an array").level());
        assertEquals(Bloom.REMEMBER, BloomSuggester.suggest("What is a stack?").level()); assertNull(BloomSuggester.suggest("Polymorphism and inheritance")); assertEquals(Bloom.UNKNOWN, Bloom.fromDb("nonsense"));
    }
    @Test void bloomMinutesSyllabusAndSettingsArePersisted() throws Exception {
        try (DatabaseManager db = new DatabaseManager(tmp.resolve("t.db"))) {
            db.open(); new TopicService(db).sync(new ArrayList<>(List.of("A", "B", "C")));
            Question q = new Question(1, "q", "a", 3, Difficulty.HARD, "A"); q.setBloom(Bloom.APPLY); q.setEstimatedMinutes(7.5); Question q2 = new Question(2, "q2", "a", 1, Difficulty.EASY, "B");
            QuestionService qs = new QuestionService(db); qs.sync(new ArrayList<>(List.of(q, q2)));
            List<Question> back = qs.loadAll(); assertEquals(Bloom.APPLY, back.get(0).getBloom()); assertEquals(7.5, back.get(0).getEstimatedMinutes()); assertNull(back.get(1).getEstimatedMinutes()); assertEquals(Bloom.UNKNOWN, back.get(1).getBloom());
            PaperService ps = new PaperService(db); Paper p = new Paper(1, "T", "S", "m", List.of(new PaperQuestion(q, "Sec"))); ps.sync(new ArrayList<>(List.of(p)));
            PaperQuestion pb = ps.loadAll().get(0).getQuestions().get(0); assertEquals(Bloom.APPLY, pb.getBloom()); assertEquals(7.5, pb.getEstimatedMinutes());
            PaperIntelligenceService svc = new PaperIntelligenceService(db); assertEquals(Set.of("A", "B", "C"), svc.syllabus()); svc.setSyllabus(Set.of("A")); assertEquals(Set.of("A"), svc.syllabus());
            svc.setSettings(new AnalysisSettings(40, 40, 20, 5, 25)); assertEquals(5.0, svc.settings().tolerance());
            svc.decide(2, 1, "NOT_RELATED"); assertEquals("NOT_RELATED", new com.paperwallah.dao.DuplicateDecisionDAO(db).all().get("1-2"));
            assertTrue(svc.analyze(p).coveragePercent() == 100.0);
        }
    }
}
