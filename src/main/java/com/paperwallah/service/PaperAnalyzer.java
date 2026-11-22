package com.paperwallah.service;
import com.paperwallah.model.*;
import java.util.*;
/** Pure analysis of one paper: coverage, difficulty, Bloom, time, sections, similar questions and warnings. Needs no database. */
public final class PaperAnalyzer {
    private PaperAnalyzer() {}
    private static double pct(int part, int whole) { return whole == 0 ? 0 : part * 100.0 / whole; }
    public static PaperAnalysis analyze(Paper p, AnalysisSettings st, Collection<String> syllabus, Map<Integer, Set<String>> tags, Map<String, String> decisions) {
        List<PaperQuestion> qs = p.getQuestions(); int total = p.getTotalMarks(); Set<String> syl = new LinkedHashSet<>(syllabus);
        Map<String, Integer> tm = new LinkedHashMap<>(); int[] dm = new int[3], dc = new int[3]; Map<Bloom, int[]> bl = new EnumMap<>(Bloom.class); for (Bloom b : Bloom.values()) bl.put(b, new int[2]);
        double minutes = 0; int manual = 0; Map<String, int[]> secs = new LinkedHashMap<>(); Set<Integer> ids = new LinkedHashSet<>(); List<SimilarityDetector.Item> items = new ArrayList<>(); int n = 0;
        for (PaperQuestion q : qs) {
            n++; String t = q.getTopic() == null || q.getTopic().isBlank() ? "(no topic)" : q.getTopic(); tm.merge(t, q.getMarks(), Integer::sum);
            int d = q.getDifficulty().ordinal(); dm[d] += q.getMarks(); dc[d]++; int[] b = bl.get(q.getBloom()); b[0] += q.getMarks(); b[1]++;
            Double mm = q.getEstimatedMinutes(); if (mm != null && mm > 0) manual++; minutes += TimeEstimator.effective(q.getMarks(), q.getDifficulty(), mm);
            int[] s = secs.computeIfAbsent(q.getSectionName(), k -> new int[2]); s[0] += q.getMarks(); s[1]++;
            if (q.getOriginalQuestionId() != null) ids.add(q.getOriginalQuestionId());
            items.add(new SimilarityDetector.Item("Q" + n, q.getOriginalQuestionId(), q.getQuestionContent(), q.getAnswerContent(), q.getTopic() == null ? "" : q.getTopic()));
        }
        List<String> covered = new ArrayList<>(), uncovered = new ArrayList<>(), outside = new ArrayList<>(), excess = new ArrayList<>();
        for (String t : syl) (tm.containsKey(t) ? covered : uncovered).add(t);
        for (String t : tm.keySet()) if (!syl.contains(t)) outside.add(t);
        for (Map.Entry<String, Integer> e : tm.entrySet()) if (total > 0 && pct(e.getValue(), total) > st.excessPercent()) excess.add(e.getKey());
        double coverage = syl.isEmpty() ? 0 : covered.size() * 100.0 / syl.size();
        double[] dmp = new double[3], dcp = new double[3]; for (int i = 0; i < 3; i++) { dmp[i] = pct(dm[i], total); dcp[i] = pct(dc[i], qs.size()); }
        Integer avail = DurationParser.minutes(p.getDuration());
        List<SimilarPair> similar = SimilarityDetector.detect(items, tags, decisions, 50);
        List<String> w = new ArrayList<>();
        if (qs.isEmpty()) w.add("The paper has no questions.");
        for (Difficulty d : Difficulty.values()) if (total > 0 && Math.abs(dmp[d.ordinal()] - st.target(d)) > st.tolerance())
            w.add(d.name().charAt(0) + d.name().substring(1).toLowerCase() + " questions are " + Math.round(dmp[d.ordinal()]) + "% of the marks; target " + Math.round(st.target(d)) + "% (allowed +/- " + Math.round(st.tolerance()) + ").");
        for (String t : excess) w.add("Topic \"" + t + "\" takes " + Math.round(pct(tm.get(t), total)) + "% of the marks (limit " + Math.round(st.excessPercent()) + "%).");
        if (!outside.isEmpty()) w.add("Questions from topics outside the active syllabus: " + String.join(", ", outside) + ".");
        if (avail != null && minutes > avail) w.add("Estimated time " + Math.round(minutes) + " min is more than the " + avail + " min available.");
        if (avail == null && !qs.isEmpty()) w.add("No readable exam duration is set (for example \"3 Hours\"), so the time estimate cannot be compared.");
        if (!similar.isEmpty()) w.add(similar.size() + " pair(s) of questions look duplicated or very similar. Check them below.");
        return new PaperAnalysis(total, qs.size(), syl.size(), covered.size(), coverage, tm, uncovered, excess, outside, dm, dc, dmp, dcp, bl, minutes, manual, avail, secs, similar, w, st, ids);
    }
}
