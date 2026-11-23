package com.paperwallah.service;
import com.paperwallah.model.*;
import com.paperwallah.strategy.*;
import java.util.*;
import java.util.function.DoubleConsumer;
/**
 * Builds several papers from ONE blueprint (the same strategy). Every version has the same total marks and section structure because the same strategy builds it.
 * Versions 2..n are chosen as the best of many random attempts: the attempt whose topic-wise marks, difficulty, Bloom mix and estimated time are closest to Paper A.
 * Questions are not shared between versions while the bank is large enough. Question order inside a section is random. Answer-option shuffling is not done (options are plain text).
 */
public final class EquivalentVersionGenerator {
    private EquivalentVersionGenerator() {}
    public record Result(List<Paper> papers, List<String> notes) {}
    private record Profile(Map<String, Double> topic, double[] diff, double[] bloom, double minutes) {}
    private static Profile profile(List<PaperQuestion> qs) {
        int total = qs.stream().mapToInt(PaperQuestion::getMarks).sum(); Map<String, Double> t = new HashMap<>(); double[] d = new double[3], b = new double[Bloom.values().length]; double min = 0;
        for (PaperQuestion q : qs) { double sh = total == 0 ? 0 : q.getMarks() * 100.0 / total; t.merge(q.getTopic(), sh, Double::sum); d[q.getDifficulty().ordinal()] += sh; b[q.getBloom().ordinal()] += sh; min += TimeEstimator.effective(q.getMarks(), q.getDifficulty(), q.getEstimatedMinutes()); }
        return new Profile(t, d, b, min);
    }
    /** 0 means identical profiles; larger means less alike. */
    static double distance(Profile a, Profile b) {
        Set<String> keys = new HashSet<>(a.topic().keySet()); keys.addAll(b.topic().keySet()); double t = 0; for (String k : keys) t += Math.abs(a.topic().getOrDefault(k, 0.0) - b.topic().getOrDefault(k, 0.0));
        double d = 0; for (int i = 0; i < 3; i++) d += Math.abs(a.diff()[i] - b.diff()[i]); double bl = 0; for (int i = 0; i < a.bloom().length; i++) bl += Math.abs(a.bloom()[i] - b.bloom()[i]);
        double mx = Math.max(a.minutes(), b.minutes()), tm = mx == 0 ? 0 : Math.abs(a.minutes() - b.minutes()) * 100 / mx;
        return t / 2 + d / 2 + bl / 2 + tm / 2;
    }
    public static double distance(List<PaperQuestion> a, List<PaperQuestion> b) { return distance(profile(a), profile(b)); }
    public static Result generate(PaperGenerationStrategy strategy, List<Question> pool, int versions, int attempts, String title, String subject, String college, DoubleConsumer progress) throws GenerationException {
        List<Paper> out = new ArrayList<>(); List<String> notes = new ArrayList<>(); Set<Integer> used = new HashSet<>();
        List<PaperQuestion> first = strategy.generate(new ArrayList<>(pool)); out.add(make(strategy, first, title, subject, college, 0)); for (PaperQuestion q : first) used.add(q.getOriginalQuestionId());
        Profile target = profile(first); int done = 0, total = Math.max(1, (versions - 1) * attempts); boolean shared = false;
        for (int v = 1; v < versions; v++) {
            List<Question> fresh = new ArrayList<>(); for (Question q : pool) if (!used.contains(q.getQuestionId())) fresh.add(q);
            boolean exclusive = true; try { strategy.generate(new ArrayList<>(fresh)); } catch (GenerationException e) { exclusive = false; shared = true; }
            List<Question> usePool = exclusive ? fresh : pool; List<PaperQuestion> best = null; double bestD = Double.MAX_VALUE;
            for (int k = 0; k < attempts; k++) {
                List<PaperQuestion> cand = strategy.generate(new ArrayList<>(usePool)); double dd = distance(profile(cand), target); if (dd < bestD) { bestD = dd; best = cand; }
                if (progress != null) progress.accept((double) ++done / total);
            }
            out.add(make(strategy, best, title, subject, college, v)); for (PaperQuestion q : best) used.add(q.getOriginalQuestionId());
            notes.add("Paper " + (char) ('A' + v) + " differs from Paper A by a profile distance of " + Math.round(bestD * 10) / 10.0 + " (0 = identical topic, difficulty, Bloom and time mix).");
        }
        if (shared) notes.add("The bank is too small to keep every version completely separate, so some questions appear in more than one version.");
        return new Result(out, notes);
    }
    private static Paper make(PaperGenerationStrategy s, List<PaperQuestion> qs, String title, String subject, String college, int v) {
        Paper p = new Paper(0, title + " - Paper " + (char) ('A' + v), subject, s.modeName() + " (version " + (char) ('A' + v) + ")", qs); p.setCollege(college); return p;
    }
}
