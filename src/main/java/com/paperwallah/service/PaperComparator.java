package com.paperwallah.service;
import com.paperwallah.model.*;
import java.util.*;
/** Compares two analysed papers measure by measure. Matching totals never prove two papers are equivalent, and the report says so. */
public final class PaperComparator {
    private PaperComparator() {}
    public record Line(String measure, String a, String b, boolean within, String note) {}
    public record Comparison(List<Line> lines, int within, String summary) {
        public String toText() {
            StringBuilder sb = new StringBuilder("Paper comparison\n\n");
            for (Line l : lines) sb.append(l.within() ? "[ OK ]     " : "[DIFFERS]  ").append(l.measure()).append("\n    A: ").append(l.a()).append("\n    B: ").append(l.b()).append(l.note().isEmpty() ? "" : "\n    " + l.note()).append("\n\n");
            return sb.append(summary).toString();
        }
    }
    private static Map<String, Double> shares(PaperAnalysis p) { Map<String, Double> m = new LinkedHashMap<>(); p.topicMarks().forEach((t, v) -> m.put(t, p.totalMarks() == 0 ? 0 : v * 100.0 / p.totalMarks())); return m; }
    private static String sectionText(PaperAnalysis p) { List<String> s = new ArrayList<>(); p.sections().values().forEach(v -> s.add(v[1] + "q/" + v[0] + "m")); return s.isEmpty() ? "none" : String.join(" | ", s); }
    private static String diffText(PaperAnalysis p) { return "Easy " + Math.round(p.diffMarkPercent()[0]) + "% / Medium " + Math.round(p.diffMarkPercent()[1]) + "% / Hard " + Math.round(p.diffMarkPercent()[2]) + "% of marks"; }
    private static double unknownShare(PaperAnalysis p) { return p.totalMarks() == 0 ? 0 : p.bloom().get(Bloom.UNKNOWN)[0] * 100.0 / p.totalMarks(); }
    public static Comparison compare(PaperAnalysis a, PaperAnalysis b, double tol) {
        List<Line> L = new ArrayList<>();
        L.add(new Line("Total marks", "" + a.totalMarks(), "" + b.totalMarks(), a.totalMarks() == b.totalMarks(), ""));
        L.add(new Line("Number of questions", "" + a.questionCount(), "" + b.questionCount(), a.questionCount() == b.questionCount(), ""));
        String sa = sectionText(a), sb2 = sectionText(b); L.add(new Line("Section structure (questions/marks)", sa, sb2, sa.equals(sb2), ""));
        Map<String, Double> ta = shares(a), tb = shares(b); Set<String> all = new TreeSet<>(ta.keySet()); all.addAll(tb.keySet()); double moved = 0; for (String t : all) moved += Math.abs(ta.getOrDefault(t, 0.0) - tb.getOrDefault(t, 0.0)); moved /= 2;
        L.add(new Line("Topic-wise marks", ta.size() + " topics", tb.size() + " topics", moved <= tol, Math.round(moved) + "% of the marks would have to move between topics to match (allowed " + Math.round(tol) + "%)."));
        double dd = 0; for (int i = 0; i < 3; i++) dd = Math.max(dd, Math.abs(a.diffMarkPercent()[i] - b.diffMarkPercent()[i]));
        L.add(new Line("Difficulty distribution", diffText(a), diffText(b), dd <= tol, "Largest gap " + Math.round(dd) + " percentage points."));
        double bd = 0; for (Bloom x : Bloom.values()) { double pa = a.totalMarks() == 0 ? 0 : a.bloom().get(x)[0] * 100.0 / a.totalMarks(), pb = b.totalMarks() == 0 ? 0 : b.bloom().get(x)[0] * 100.0 / b.totalMarks(); bd = Math.max(bd, Math.abs(pa - pb)); }
        boolean weak = unknownShare(a) > 50 || unknownShare(b) > 50;
        L.add(new Line("Bloom distribution", Math.round(100 - unknownShare(a)) + "% of marks classified", Math.round(100 - unknownShare(b)) + "% of marks classified", bd <= tol, weak ? "Most questions are unclassified, so this comparison is weak." : "Largest gap " + Math.round(bd) + " percentage points."));
        double mx = Math.max(a.estimatedMinutes(), b.estimatedMinutes()), td = mx == 0 ? 0 : Math.abs(a.estimatedMinutes() - b.estimatedMinutes()) * 100 / mx;
        L.add(new Line("Estimated completion time", Math.round(a.estimatedMinutes()) + " min (estimate)", Math.round(b.estimatedMinutes()) + " min (estimate)", td <= tol, "Difference " + Math.round(td) + "%. Estimates are rule-of-thumb values."));
        Set<Integer> common = new TreeSet<>(a.questionIds()); common.retainAll(b.questionIds());
        L.add(new Line("Questions in common", common.size() + " bank question(s) appear in both", "", true, "Information only."));
        int within = 0, counted = 0; for (Line l : L) if (!l.measure().equals("Questions in common")) { counted++; if (l.within()) within++; }
        String summary = within + " of " + counted + " measures are within tolerance. This does not prove the papers are equally difficult or equivalent: the same totals can hide very different questions.";
        return new Comparison(L, within, summary);
    }
}
