package com.paperwallah;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.model.*;
import com.paperwallah.service.*;
import com.paperwallah.strategy.*;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
class Phase5Test {
    @TempDir Path tmp; DatabaseManager db; QuestionService qs; PaperService ps; List<Question> bank;
    @BeforeEach void open() throws Exception {
        db = new DatabaseManager(tmp.resolve("t.db")); db.open(); new TopicService(db).sync(new ArrayList<>(List.of("T", "U"))); qs = new QuestionService(db); ps = new PaperService(db); bank = new ArrayList<>();
        for (int i = 1; i <= 4; i++) bank.add(new Question(i, "question number " + i + " about topic " + (char) ('a' + i) , "answer " + i, 3, Difficulty.MEDIUM, "T")); qs.sync(bank);
    }
    @AfterEach void close() { db.close(); }
    private Paper paper(int id, Question... q) { List<PaperQuestion> l = new ArrayList<>(); for (Question x : q) l.add(new PaperQuestion(x, "A")); return new Paper(id, "Mid", "S", "m", l); }

    @Test void usageIsRecordedOnlyWhenMarkedAndReplacedOnRemark() throws Exception {
        UsageService us = new UsageService(db); Paper p = paper(1, bank.get(0), bank.get(1)); ps.sync(new ArrayList<>(List.of(p)));
        assertTrue(us.summaries().isEmpty()); // saving a paper records nothing
        assertEquals(2, us.markUsed(p, LocalDate.of(2026, 1, 10)));
        assertEquals(1, us.summaries().get(1).count()); assertEquals(LocalDate.of(2026, 1, 10), us.summaries().get(1).lastUsed());
        assertEquals(Set.of(1, 2), us.recentlyUsed(30, LocalDate.of(2026, 1, 20))); assertTrue(us.recentlyUsed(5, LocalDate.of(2026, 1, 20)).isEmpty());
        us.markUsed(p, LocalDate.of(2026, 2, 1)); assertEquals(1, us.summaries().get(1).count()); assertEquals(LocalDate.of(2026, 2, 1), us.summaries().get(1).lastUsed());
        Paper p2 = paper(2, bank.get(0)); ps.sync(new ArrayList<>(List.of(p, p2))); us.markUsed(p2, LocalDate.of(2026, 3, 1));
        assertEquals(2, us.history(1).size()); assertEquals(LocalDate.of(2026, 3, 1), us.history(1).get(0).usedOn());
        assertTrue(us.isMarked(1)); us.unmark(1); assertFalse(us.isMarked(1)); assertEquals(1, us.history(1).size());
    }
    @Test void neverRepeatPoolExcludesRecentlyUsedQuestions() throws Exception {
        List<Question> big = new ArrayList<>(); int id = 100; for (int m : new int[]{1, 3, 5}) for (int i = 0; i < 12; i++) big.add(new Question(id++, "q" + id, "a", m, Difficulty.EASY, "T")); qs.sync(big);
        UsageService us = new UsageService(db); Paper old = paper(1, big.get(0), big.get(1), big.get(12), big.get(24)); ps.sync(new ArrayList<>(List.of(old))); us.markUsed(old, LocalDate.now().minusDays(10));
        Set<Integer> recent = us.recentlyUsed(180, LocalDate.now()); List<Question> pool = new ArrayList<>(big); pool.removeIf(q -> recent.contains(q.getQuestionId()));
        for (PaperQuestion q : new MarksBasedStrategy(20, new int[]{1, 3, 5}, Set.of()).generate(pool)) assertFalse(recent.contains(q.getOriginalQuestionId()));
        assertTrue(us.recentlyUsed(5, LocalDate.now()).isEmpty());
    }
    @Test void versionsAreCreatedOnlyOnChangeAndNeverOverwritten() throws Exception {
        PaperVersionService vs = new PaperVersionService(db); Paper p = paper(1, bank.get(0), bank.get(1)); ps.sync(new ArrayList<>(List.of(p)));
        assertTrue(vs.recordIfChanged(p).contains("Version 1")); assertTrue(vs.recordIfChanged(p).contains("No changes"));
        p.getQuestions().add(new PaperQuestion(bank.get(2), "A")); p.setTitle("Mid v2"); ps.sync(new ArrayList<>(List.of(p)));
        String m = vs.recordIfChanged(p); assertTrue(m.contains("Version 2") && m.contains("+1 question") && m.contains("header changed"));
        List<PaperVersionInfo> vl = vs.versions(1); assertEquals(2, vl.size()); assertEquals(2, vl.get(0).versionNo());
        Paper v1 = vs.load(vl.get(1).id()); assertEquals(2, v1.getQuestions().size()); assertEquals("Mid", v1.getTitle());
        Paper restored = vs.restore(1, vl.get(1).id()); assertEquals(2, restored.getQuestions().size()); assertEquals("Mid", restored.getTitle());
        List<PaperVersionInfo> after = vs.versions(1); assertEquals(3, after.size()); assertTrue(after.get(0).summary().startsWith("Restored from version 1"));
        assertEquals(3, vs.load(after.get(1).id()).getQuestions().size()); assertEquals(2, ps.loadAll().get(0).getQuestions().size()); assertEquals("Mid", ps.loadAll().get(0).getTitle());
    }
    @Test void summarizerDescribesChanges() {
        Paper a = paper(1, bank.get(0), bank.get(1), bank.get(2)), same = paper(1, bank.get(0), bank.get(1), bank.get(2)); assertNull(VersionSummarizer.summarize(a, same));
        Paper swapped = paper(1, bank.get(1), bank.get(0), bank.get(2)); assertTrue(VersionSummarizer.summarize(a, swapped).contains("reordered"));
        Paper removed = paper(1, bank.get(0), bank.get(1)); assertTrue(VersionSummarizer.summarize(a, removed).contains("-1 question"));
        Paper edited = paper(1, bank.get(0), bank.get(1), bank.get(2)); edited.getQuestions().get(0).setQuestionContent("changed text"); assertTrue(VersionSummarizer.summarize(a, edited).contains("1 edited"));
        Paper moved = paper(1, bank.get(0), bank.get(1), bank.get(2)); moved.getQuestions().get(2).setSectionName("B"); assertTrue(VersionSummarizer.summarize(a, moved).contains("moved to another section"));
    }
    @Test void sectionsCanBeAddedRenamedMergedReorderedAndAreSaved() throws Exception {
        Paper p = paper(1, bank.get(0), bank.get(1), bank.get(2)); p.getQuestions().get(2).setSectionName("B");
        assertEquals(List.of("A", "B"), p.getSections()); p.getSections().add("C"); assertEquals(List.of("A", "B", "C"), p.getSections());
        ps.sync(new ArrayList<>(List.of(p))); assertEquals(List.of("A", "B", "C"), ps.loadAll().get(0).getSections()); // the empty section survives saving
        Collections.swap(p.getSections(), 0, 1); p.normalizeSections(); assertEquals("B", p.getQuestions().get(0).getSectionName());
        p.renameSection("A", "Part 1"); assertTrue(p.getSections().contains("Part 1")); assertFalse(p.getSections().contains("A"));
        p.renameSection("B", "Part 1"); assertEquals(List.of("Part 1", "C"), p.getSections()); assertTrue(p.getQuestions().stream().allMatch(q -> q.getSectionName().equals("Part 1")));
        Paper legacy = paper(2, bank.get(0)); legacy.getQuestions().get(0).setSectionName("X"); assertEquals(List.of("X"), legacy.getSections());
    }
    @Test void healthScoreIsTransparentAndConfigurable() {
        List<Question> b = new ArrayList<>(); Map<Integer, Set<String>> tags = new HashMap<>();
        for (int i = 1; i <= 6; i++) { Question q = new Question(i, "q" + i, "a" + i, 3, Difficulty.values()[i % 3], i <= 4 ? "T1" : "T2"); q.setBloom(Bloom.APPLY); b.add(q); tags.put(i, Set.of("Tag")); }
        BankHealthCalculator.Report r = BankHealthCalculator.compute(b, List.of("T1", "T2", "T3", "T4"), tags, Set.of(), AnalysisSettings.defaults(), BankHealthCalculator.Settings.defaults());
        assertEquals(6, r.components().size()); assertEquals(0.5, r.components().get(0).fraction(), 0.001);
        double pts = 0, w = 0; for (BankHealthCalculator.Component c : r.components()) { pts += c.points(); w += c.weight(); } assertEquals(pts / w * 100, r.score(), 0.001);
        assertTrue(r.recommendations().stream().anyMatch(x -> x.contains("no coverage") && x.contains("T3")));
        BankHealthCalculator.Report only = BankHealthCalculator.compute(b, List.of("T1", "T2", "T3", "T4"), tags, Set.of(), AnalysisSettings.defaults(), new BankHealthCalculator.Settings(new double[]{100, 0, 0, 0, 0, 0}, 5));
        assertEquals(50.0, only.score(), 0.001);
        BankHealthCalculator.Report dup = BankHealthCalculator.compute(b, List.of("T1", "T2"), tags, Set.of(1, 2), AnalysisSettings.defaults(), BankHealthCalculator.Settings.defaults());
        assertTrue(dup.components().get(3).fraction() < 1.0); assertTrue(dup.recommendations().stream().anyMatch(x -> x.contains("near-duplicate")));
        b.get(0).setAnswerContent(""); assertTrue(BankHealthCalculator.compute(b, List.of("T1"), tags, Set.of(), AnalysisSettings.defaults(), BankHealthCalculator.Settings.defaults()).recommendations().stream().anyMatch(x -> x.contains("missing answers")));
        BankHealthCalculator.Report empty = BankHealthCalculator.compute(List.of(), List.of("T1"), Map.of(), Set.of(), AnalysisSettings.defaults(), BankHealthCalculator.Settings.defaults());
        assertEquals(0.0, empty.score(), 0.001); assertTrue(empty.recommendations().get(0).contains("empty"));
    }
    @Test void equivalentVersionsShareStructureAndTotalsAndAvoidSharingQuestions() throws Exception {
        List<Question> pool = new ArrayList<>(); int id = 1; String[] tp = {"T1", "T2", "T3", "T4"};
        for (int m : new int[]{1, 3, 5}) for (int i = 0; i < 20; i++, id++) pool.add(new Question(id, "q" + id, "a", m, Difficulty.values()[i % 3], tp[i % 4]));
        EquivalentVersionGenerator.Result r = EquivalentVersionGenerator.generate(new MarksBasedStrategy(50, new int[]{1, 3, 5}, Set.of()), pool, 3, 40, "Exam", "S", "C", null);
        assertEquals(3, r.papers().size()); Set<Integer> seen = new HashSet<>(); Map<Integer, Long> shape = null;
        for (int i = 0; i < 3; i++) {
            Paper p = r.papers().get(i); assertEquals(50, p.getTotalMarks()); assertTrue(p.getTitle().endsWith("Paper " + (char) ('A' + i)));
            Map<Integer, Long> m = new TreeMap<>(); p.getQuestions().forEach(q -> m.merge(q.getMarks(), 1L, Long::sum)); if (shape == null) shape = m; else assertEquals(shape, m);
            for (PaperQuestion q : p.getQuestions()) assertTrue(seen.add(q.getOriginalQuestionId()), "question shared between versions");
        }
        assertEquals(2, r.notes().size()); assertTrue(r.notes().stream().noneMatch(n -> n.contains("too small")));
    }
    @Test void smallBankSharesQuestionsAndSaysSo() throws Exception {
        List<Question> pool = new ArrayList<>(); int id = 1; for (int m : new int[]{1, 3, 5}) for (int i = 0; i < 6; i++) pool.add(new Question(id++, "q" + id, "a", m, Difficulty.EASY, "T1"));
        EquivalentVersionGenerator.Result r = EquivalentVersionGenerator.generate(new MarksBasedStrategy(50, new int[]{1, 3, 5}, Set.of()), pool, 2, 5, "E", "S", "", null);
        assertEquals(2, r.papers().size()); assertEquals(50, r.papers().get(1).getTotalMarks()); assertTrue(r.notes().stream().anyMatch(n -> n.contains("too small")));
    }
    @Test void backupValidatesAndRestoreReplacesDataWithASafetyCopy() throws Exception {
        assertEquals("1", db.setting("auto_backup", "1"));
        Path b = BackupService.backupNow(db); assertTrue(b.getFileName().toString().startsWith("PaperWallah-backup-")); BackupService.Validation v = BackupService.validate(b); assertTrue(v.ok()); assertEquals(4, v.questions());
        bank.add(new Question(9, "extra question", "a", 3, Difficulty.EASY, "T")); qs.sync(bank); assertEquals(5, new QuestionService(db).loadAll().size());
        Path safety = BackupService.restore(db, b); assertTrue(Files.exists(safety)); assertEquals(4, new QuestionService(db).loadAll().size()); assertEquals(5, BackupService.validate(safety).questions());
        assertEquals(5, db.schemaVersion());
    }
    @Test void badBackupsAreRejectedAndLeaveDataUntouched() throws Exception {
        Path junk = tmp.resolve("junk.db"); Files.writeString(junk, "this is not a database"); assertFalse(BackupService.validate(junk).ok()); assertFalse(BackupService.validate(tmp.resolve("missing.db")).ok());
        assertThrows(SQLException.class, () -> BackupService.restore(db, junk)); assertEquals(4, new QuestionService(db).loadAll().size());
        Path src = BackupService.backupNow(db), newer = src.resolveSibling("newer.db"); Files.copy(src, newer);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + newer); Statement s = c.createStatement()) { s.executeUpdate("INSERT INTO schema_version(version) VALUES(99)"); }
        BackupService.Validation nv = BackupService.validate(newer); assertFalse(nv.ok()); assertTrue(nv.message().contains("newer"));
        assertThrows(SQLException.class, () -> BackupService.restore(db, db.file())); assertEquals(4, new QuestionService(db).loadAll().size());
    }
}
